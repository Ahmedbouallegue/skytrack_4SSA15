# API Gateway

Point d'entrée unique de SkyTrack, port `8090` (le `8085` de l'atelier est pris par Analytics).

Routes par défaut (Partie 3) :

| Chemin | Cible | Type |
|---|---|---|
| `/api/stations/**` | `lb://iot-sensor-service` | dynamique (Eureka) |
| `/api/events/**` | `lb://event` | dynamique (Eureka) |
| `/api/alerts/**`, `/api/notifications/**` | `http://localhost:8083` | statique, classe Java (Alert n'est pas enregistré dans Eureka) |

## Démarrage (PowerShell)

Depuis la racine du dépôt. Les guillemets autour de `-D…` sont obligatoires sous PowerShell. Si `mvn` n'est pas reconnu, utiliser le Maven 3.9.9 d'IntelliJ :

```powershell
$env:Path += ";C:\Program Files\JetBrains\IntelliJ IDEA 2025.2.1\plugins\maven\lib\maven3\bin"
```

Prérequis, chacun dans son terminal (Eureka est inutile pour les profils statiques) :

```powershell
docker start skytrack-iot-influx
cd Backend\eureka-server; mvn spring-boot:run
cd Backend\iot; mvn spring-boot:run
```

Puis la gateway, **un seul profil à la fois** (depuis `Backend\api-gateway`) :

```powershell
mvn clean install

mvn spring-boot:run "-Dspring-boot.run.profiles=static-java"    # Partie 2, méthode 1 : classe Java
mvn spring-boot:run "-Dspring-boot.run.profiles=static-props"   # Partie 2, méthode 2 : properties
mvn spring-boot:run                                             # Partie 3 : dynamique, Round Robin
mvn spring-boot:run "-Dspring-boot.run.profiles=random"         # dynamique, Random pour IoT seulement
mvn spring-boot:run "-Dspring-boot.run.profiles=static"         # ancien profil statique, client Eureka désactivé
```

Tester, dans un autre terminal (une station déjà créée donne 409) :

```powershell
Invoke-RestMethod http://localhost:8090/api/stations -Method Post -ContentType application/json -Body '{"id":"tunis-1","name":"Tunis"}'
Invoke-RestMethod http://localhost:8090/api/stations
Invoke-RestMethod http://localhost:8090/api/stations/tunis-1/measurements -Method Post -ContentType application/json -Body '{"temperature":21.5,"humidity":60,"rainfall":0}'
Invoke-RestMethod http://localhost:8090/api/stations/tunis-1/measurements
```

Deuxième instance IoT, depuis `Backend\iot` : `mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8094"`.

## Routage statique (Parties 1 et 2)

| Route | Chemins | Cible |
|---|---|---|
| `IOT` | `/api/stations/**`, `/api/measurements/**` | `http://localhost:8084` |
| `ALERT` | `/api/alerts/**` | `http://localhost:8083` |

- **Méthode 1** (`static-java`) : [`StaticRoutesConfig.java`](src/main/java/com/skytrack/gateway/StaticRoutesConfig.java).
- **Méthode 2** (`static-props`) : [`application-static-props.properties`](src/main/resources/application-static-props.properties).
- **Point de vigilance** : mêmes chemins et mêmes ports dans les deux. Chaque méthode a son profil, sinon les routes seraient en double.
- IoT n'a pas d'endpoint `/api/measurements` : la route est bien prise, mais IoT répond 404. Les mesures sont sous `/api/stations/{id}/measurements`.
- Ces deux profils n'ont pas les routes `/iot/v3/api-docs` et `/alert/v3/api-docs` : le portail Swagger ne charge donc pas les documentations.

Ligne de log (`DEBUG`) montrant l'URI choisie, Eureka arrêté :

```
Mapping [Exchange: GET http://localhost:8090/api/stations] to Route{id='IOT', uri=http://localhost:8084
```

### Statique ou dynamique ?

En **statique**, l'adresse du service est écrite en dur (`http://localhost:8084`). En **dynamique**, on écrit son nom (`lb://iot-sensor-service`) : la gateway demande ses instances à Eureka, puis le load balancer en choisit une.

| | Statique (`http://`) | Dynamique (`lb://`) |
|---|---|---|
| Adresse | Fixe, dans le code ou les properties | Trouvée dans Eureka par le nom du service |
| Changement de port ou d'hôte | Modifier la configuration et redémarrer | Automatique |
| Plusieurs instances | Une seule cible par route | Répartition de charge (Round Robin, Random) |
| Dépendance à Eureka | Aucune | Nécessaire pour trouver les instances |
| Instance `DOWN` | Toujours appelée, donc erreur | Retirée après la mise à jour du registre |
| Avantages | Simple, rapide à mettre en place, facile à déboguer | Souple, scalable, tolérante aux pannes |
| Inconvénients | Rigide, difficile à maintenir | Plus complexe, délai de mise à jour du registre |
| Usage | Développement, service externe ou non enregistré (Alert) | Production, plusieurs instances |

**Constat** : gateway démarrée avec Eureka arrêté, `static-java` et `static-props` répondent 201/200 ; le profil dynamique répond **503**, car aucune instance n'est trouvée.

## Rendus

- **Question 2.b** : l'algorithme par défaut est **Round Robin**. Les instances alternent strictement (8084, 8094, 8084, 8094…) : [log](docs/captures/q2b-round-robin.log).
- **Question 3** : Spring Cloud LoadBalancer fournit `RoundRobinLoadBalancer` et `RandomLoadBalancer`, plus des filtrages d'instances (zone, poids, health-check, sticky session, same-instance). Avec le profil `random`, l'ordre devient aléatoire pour IoT et reste alterné pour `event` : [log](docs/captures/q3-random-iot.log). Dans ces essais, `event` était simulé par deux instances IoT enregistrées sous ce nom (ports 8095 et 8096).
- **Partie 4** : [portail Swagger](docs/captures/swagger-portail.png) (`http://localhost:8090/swagger-ui.html`) et [collection Postman](<docs/Atelier API Gateway>).
