# API Gateway

Point d'entrée unique de SkyTrack, port `8090` (le `8085` de l'atelier est pris par Analytics).

| Chemin | Cible | Type |
|---|---|---|
| `/api/stations/**` | `lb://iot-sensor-service` | dynamique (Eureka) |
| `/api/events/**` | `lb://event` | dynamique (Eureka) |
| `/api/alerts/**`, `/api/notifications/**` | `http://localhost:8083` | statique, classe Java (Alert n'est pas enregistré dans Eureka) |

## Démarrage

Démarrer Eureka, les microservices, puis :

```bash
mvn spring-boot:run                                          # dynamique, Round Robin
mvn spring-boot:run -Dspring-boot.run.profiles=random        # Random pour IoT seulement
mvn spring-boot:run -Dspring-boot.run.profiles=static        # sans Eureka
```

Deuxième instance IoT : `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8094` depuis `Backend/iot`.

## Rendus

- **Question 2.b** : l'algorithme par défaut est **Round Robin**. Les instances alternent strictement (8084, 8094, 8084, 8094…) : [log](docs/captures/q2b-round-robin.log).
- **Question 3** : Spring Cloud LoadBalancer fournit `RoundRobinLoadBalancer` et `RandomLoadBalancer`, plus des filtrages d'instances (zone, poids, health-check, sticky session, same-instance). Avec le profil `random`, l'ordre devient aléatoire pour IoT et reste alterné pour `event` : [log](docs/captures/q3-random-iot.log). Dans ces essais, `event` était simulé par deux instances IoT enregistrées sous ce nom (ports 8095 et 8096).
- **Partie 4** : [portail Swagger](docs/captures/swagger-portail.png) (`http://localhost:8090/swagger-ui.html`) et [collection Postman](docs/Atelier-API-Gateway.postman_collection.json).
