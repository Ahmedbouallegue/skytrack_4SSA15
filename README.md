# SkyTrack

## 🎯 Objectif du projet

**SkyTrack** est une plateforme moderne de gestion, de surveillance et d'analyse météorologique. Elle repose sur une **architecture microservices** : le système est découpé en **7 services indépendants** : les 6 services initiaux (un par membre de l'équipe), auxquels s'ajoute l'**Event Service**. Chaque service possède sa propre base de données (PostgreSQL, MongoDB ou InfluxDB) et communique avec les autres via des appels REST (OpenFeign) en échangeant uniquement des identifiants logiques.

## 🛠️ Stack technique

| Couche | Technologie |
|---|---|
| **Frontend** | Angular 21 |
| **Backend – User Service** | .NET (ASP.NET Core Web API) |
| **Backend – 6 autres microservices** | Spring Boot (Java) + Spring Cloud OpenFeign |
| **Bases de données** | PostgreSQL, MongoDB, InfluxDB |
| **Communication** | REST (JSON) ; OpenFeign côté Spring Boot, `HttpClient` côté .NET |

> Le User Service est le seul microservice développé en **.NET**. Comme tous les services communiquent en **REST/JSON**, les services Spring Boot l'appellent via OpenFeign exactement comme n'importe quel autre service : le langage d'implémentation reste transparent pour les autres.

## 🔌 Ports des microservices et des bases de données

| # | Microservice | Technologie | Port du service (API) | Base de données | Port de la BD |
|---|---|---|---|---|---|
| 1 | User Service | .NET | `8080` | PostgreSQL | `5432` |
| 2 | Location Service | Spring Boot | `8081` | PostgreSQL | `5433` |
| 3 | Forecast Service | Spring Boot | `8082` | MongoDB | `27017` |
| 4 | Alert & Notification Service | Spring Boot | `8083` | MongoDB | `27018` |
| 5 | IoT Sensor Service | Spring Boot | `8084` | InfluxDB | `8086` |
| 6 | Analytics & Preferences Service | Spring Boot | `8085` | InfluxDB (`HistoricalLog`) + MongoDB (`UserPreference`) | `8087` / `27019` |
| 7 | Event Service | Spring Boot | `8088` | PostgreSQL | `5434` |
| – | Frontend (Angular 21) | Angular | `4200` | – | – |

> ℹ️ Chaque service a **sa propre instance** de base. On garde les ports par défaut de chaque SGBD (PostgreSQL `5432`, MongoDB `27017`, InfluxDB `8086`) et on les incrémente quand deux services utilisent le même type de base. En Docker, les conteneurs écoutent tous sur le port par défaut et seul le port hôte change (ex. `5433:5432`).
>
> ⚠️ L'Event Service utilise le port API `8088` et non `8086` / `8087`, car ces deux ports sont déjà pris par l'InfluxDB de l'IoT Sensor Service (`8086`) et celui de l'Analytics & Preferences Service (`8087`).

### 🧩 Pourquoi cette répartition ?

- **Autonomie** : chaque membre développe sa propre brique sans perturber le code des autres.
- **Diversité des technologies** : le projet met en pratique trois paradigmes de bases de données très recherchés en entreprise, chacun choisi selon la nature des données :
  - **PostgreSQL** (SQL relationnel) pour les données transactionnelles et structurées, avec relations : utilisateurs et rôles, villes et régions, événements et inscriptions.
  - **MongoDB** (NoSQL orienté documents) pour les données flexibles, semi-structurées et **modifiables** : prévisions, alertes et notifications (le statut lu / non lu d'une notification change dans le temps), préférences utilisateur.
  - **InfluxDB** (Time-Series) pour les données **horodatées écrites en continu et rarement modifiées** : mesures des capteurs IoT, historiques climatiques agrégés.

> **Pourquoi pas InfluxDB pour les alertes ou les préférences ?** InfluxDB est optimisé pour l'ajout massif de points horodatés, mais gère mal la modification des données et ne connaît pas les relations. Une notification dont le statut change, ou une préférence (°C / °F) qu'on lit et modifie, n'est pas une série temporelle : MongoDB est le bon choix.

## 🔗 Analyse détaillée des relations entre les entités

Dans une architecture microservices pure, il n'y a **pas de clés étrangères physiques** (`@ManyToOne`, `@OneToMany` avec contrainte SQL) entre des entités qui appartiennent à des microservices différents. Les relations se font de deux manières :

- **Relations intra-services (physiques)** : à l'intérieur d'un même microservice, les entités sont directement reliées par des objets ou des identifiants.
- **Relations inter-services (logiques)** : les microservices se parlent en échangeant uniquement des IDs (ex. `cityId`, `userId`) via des appels API.

### 🔹 Microservice 1 : User Service (.NET · PostgreSQL · port 8080)

**Entités :** `User` ↔ `Role`

- **Relation physique (intra-service)** : un `User` possède un rôle principal (`Role`). C'est une relation **Many-to-One (N..1)**.
- **Exemple** : l'utilisateur Ahmed a le rôle `ADMIN`. Techniquement, la table `user` contient une colonne `role_id` qui pointe vers la table `role`.

### 🔹 Microservice 2 : Location Service (Spring Boot · PostgreSQL · port 8081)

**Entités :** `City` ↔ `Region`

- **Relation physique (intra-service)** : une `City` (ville) est rattachée à une `Region` (région ou gouvernorat). C'est une relation **Many-to-One (N..1)**.
- **Exemple** : la ville de Tunis appartient à la région de Tunis / Grand Tunis. La table `city` possède une colonne `region_id`.

### 🔹 Microservice 3 : Forecast Service (Spring Boot · MongoDB · port 8082)

**Entités :** `Forecast` ↔ `WeatherDetail`

- **Relation physique / composition (intra-service)** : un bulletin de prévision (`Forecast`) est étroitement lié à ses détails techniques atmosphériques (`WeatherDetail`). C'est une relation **One-to-One / composition (1..1)** : le `WeatherDetail` est un sous-document embarqué dans le document `Forecast`.
- **Lien logique avec les autres services** : le `Forecast` possède un champ `cityId`. Il ne contient pas l'objet `City` en entier, mais seulement son ID (provenant du Location Service). Pour afficher la météo de Paris, le service récupère le `Forecast` grâce au `cityId = 5` puis va chercher le nom de la ville via une requête HTTP vers le Location Service.

### 🔹 Microservice 4 : Alert & Notification Service (Spring Boot · MongoDB · port 8083)

**Entités :** `Alert` ↔ `Notification`

- **Relation physique (intra-service)** : une alerte climatique (`Alert`) déclenche l'envoi de plusieurs notifications aux utilisateurs concernés (`Notification`). C'est une relation **One-to-Many (1..\*)** : chaque document `Notification` contient l'`alertId` de son alerte.
- **Statut modifiable** : une `Notification` possède un champ `read` (lu / non lu) mis à jour quand l'utilisateur la consulte, d'où le choix de MongoDB.
- **Liens logiques inter-services** :
  - L'`Alert` contient un `cityId` (pour savoir quelle ville est touchée, en lien avec le Location Service).
  - La `Notification` contient un `userId` (pour savoir à quel utilisateur l'envoyer, en lien logique avec le User Service).

### 🔹 Microservice 5 : IoT Sensor Service (Spring Boot · InfluxDB · port 8084)

**Entités :** `Station` ↔ `SensorMeasurement`

- **Relation temporelle (intra-service)** : une station météo physique (`Station`) envoie en continu des mesures de capteurs (`SensorMeasurement`). C'est une relation **One-to-Many (1..\*)** orientée flux temporel.
- **Fonctionnement** : chaque mesure est un point InfluxDB composé d'un `timestamp`, d'un tag `stationId` et de champs (température, humidité, pluie). C'est le cas d'usage typique d'une base Time-Series : écriture massive, lecture par intervalle de temps, pas de modification.

### 🔹 Microservice 6 : Analytics & Preferences Service (Spring Boot · InfluxDB + MongoDB · port 8085)

**Entités :** `HistoricalLog` (analyses) et `UserPreference` (préférences)

- **`HistoricalLog` → InfluxDB** : moyennes climatiques d'une ville calculées par période (jour, mois). Ce sont des données horodatées, ajoutées au fil du temps et jamais modifiées : c'est ce qui justifie InfluxDB pour ce service.
- **`UserPreference` → MongoDB** : préférences d'affichage d'un utilisateur (ex. Celsius ou Fahrenheit, alertes activées). Elles ne sont pas horodatées et doivent pouvoir être lues et modifiées, elles sont donc stockées dans une collection MongoDB propre au service.
- **Relations logiques (inter-services)** :
  - `HistoricalLog` utilise un `cityId` (lien avec le Location Service).
  - `UserPreference` utilise un `userId` (lien avec le User Service).

### 🔹 Microservice 7 : Event Service (Spring Boot · PostgreSQL · port 8088)

**Entités :** `Event` ↔ `Registration`

- **Relation physique (intra-service)** : un `Event` (marathon, match, festival en plein air…) reçoit plusieurs inscriptions (`Registration`). C'est une relation **One-to-Many (1..\*)**. La table `registration` contient une colonne `event_id` qui pointe vers la table `event` (vraie clé étrangère SQL, car les deux tables sont dans la même base).
- **Exemple** : l'événement « Marathon de Sousse » compte 120 inscriptions.
- **Attributs proposés** :
  - `Event` : `Long id`, `String name`, `String description`, `Long cityId`, `Long organizerId`, `LocalDateTime startDate`, `Integer capacity`
  - `Registration` : `Long id`, `Event event` (`@ManyToOne`, colonne `event_id`), `Long userId`, `LocalDateTime registeredAt`
- **Liens logiques (inter-services)** :
  - `Event.cityId` indique dans quelle ville se déroule l'événement (lien avec le Location Service).
  - `Event.organizerId` et `Registration.userId` désignent l'organisateur et les participants (lien avec le User Service).
  - L'événement utilise son `cityId` et sa date pour demander la prévision du jour J et afficher un avertissement si la météo est défavorable (lien avec le Forecast Service).
- **Pourquoi PostgreSQL ?** Les données sont structurées et relationnelles. Il faut aussi :
  - une **contrainte d'unicité** sur le couple (`event_id`, `user_id`), car un utilisateur ne peut pas s'inscrire deux fois au même événement ;
  - des **transactions**, car le nombre de places est limité (`capacity`) : le comptage des inscrits et l'ajout de la nouvelle inscription doivent se faire dans la même transaction pour ne jamais dépasser la capacité.
- **Mise en œuvre Spring Boot (JPA)** : `@OneToMany(mappedBy = "event")` côté `Event` et `@ManyToOne` + `@JoinColumn(name = "event_id")` côté `Registration` ; unicité via `@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "user_id"}))` ; méthode d'inscription annotée `@Transactional`. Les appels vers Location, User et Forecast passent par des clients OpenFeign (`@FeignClient`), comme dans les autres services Spring Boot.

## 🗺️ Schéma récapitulatif des flux

Les flèches indiquent le **sens des appels REST** : le service à l'origine de la flèche appelle celui qui est pointé, jamais l'inverse.

```
[ Frontend Angular 21 :4200 ] ──REST──▶ chacun des 7 services (pas d'API Gateway)


[ Forecast :8082 ]                 ──cityId──┐
[ Alert & Notification :8083 ]     ──cityId──┤
[ Analytics & Preferences :8085 ]  ──cityId──┼──▶ [ Location Service :8081 ]
[ Event :8088 ]                    ──cityId──┘

[ Alert & Notification :8083 ]     ──userId──┐
[ Analytics & Preferences :8085 ]  ──userId──┼──▶ [ User Service :8080 (.NET) ]
[ Event :8088 ]                    ──userId──┘

[ Event :8088 ]  ──cityId + date──▶  [ Forecast :8082 ]

[ Stations météo ]  ──mesures──▶  [ IoT Sensor :8084 ]   (aucun appel vers les autres services)
```

| Service appelant | Service appelé | Identifiant échangé | Objectif |
|---|---|---|---|
| Forecast | Location | `cityId` | Afficher le nom de la ville d'une prévision |
| Alert & Notification | Location | `cityId` | Connaître la ville touchée par une alerte |
| Alert & Notification | User | `userId` | Retrouver l'utilisateur destinataire d'une notification |
| Analytics & Preferences | Location | `cityId` | Associer un historique climatique à une ville |
| Analytics & Preferences | User | `userId` | Vérifier l'utilisateur propriétaire des préférences |
| Event | Location | `cityId` | Vérifier la ville et afficher son nom |
| Event | User | `userId` | Vérifier l'organisateur et les participants |
| Event | Forecast | `cityId` + `date` | Afficher la météo prévue le jour de l'événement |
| IoT Sensor | – | – | Service autonome : reçoit et stocke les mesures des stations |

> Forecast et Analytics ne s'appellent pas entre eux : ils utilisent simplement tous les deux un `cityId` qui renvoie au Location Service.
>
> L'Event Service est le seul service qui appelle le Forecast Service. Le Forecast Service doit donc exposer un endpoint de recherche par ville et par date (ex. `GET /api/forecasts?cityId=5&date=2026-12-14`). Si aucune prévision n'existe encore pour cette date, l'Event Service affiche simplement l'événement sans avertissement météo.

## ⚙️ Points techniques à respecter

- **Type de `userId` commun** : le User Service est en .NET et les autres services en Java. L'identifiant `User.Id` est déclaré en `long` côté C#, ce qui correspond au `Long` utilisé côté Java (`userId`). Ne pas utiliser `int` ni `Guid` côté .NET, sinon les types ne correspondent plus. Côté Event Service, `cityId`, `organizerId` et `userId` sont donc des `Long`.
- **CORS** : il n'y a pas d'API Gateway, le frontend Angular (`http://localhost:4200`) appelle directement les 7 services. Chaque service doit donc autoriser l'origine `http://localhost:4200` :
  - Spring Boot : `@CrossOrigin(origins = "http://localhost:4200")` ou une configuration `WebMvcConfigurer` globale.
  - .NET : `builder.Services.AddCors(...)` puis `app.UseCors(...)` avec la même origine.

## 💡 En résumé pour la soutenance / présentation

> **Question :** « Comment le service de prévision sait-il à quelle ville il appartient s'il n'y a pas de clé étrangère SQL ? »
>
> **Réponse type :** « Nos microservices sont totalement découplés pour garantir l'indépendance des bases de données. Le document MongoDB `Forecast` stocke uniquement l'attribut `cityId`. Pour afficher le nom complet de la ville, notre microservice effectue un appel REST synchrone (via Spring Cloud OpenFeign) vers le Location Service en utilisant cet ID. »

> **Question :** « Pourquoi avoir choisi InfluxDB pour certains services seulement ? »
>
> **Réponse type :** « Nous avons choisi chaque base selon la nature des données. InfluxDB sert aux données horodatées écrites en continu et jamais modifiées : les mesures des capteurs IoT et les historiques climatiques. Les notifications, dont le statut change, et les préférences, qu'on lit et modifie, sont dans MongoDB. Les données structurées avec relations (utilisateurs, villes) sont dans PostgreSQL. »

## Structure du projet

```
skytrack/
├── Backend/              # Microservices (User Service en .NET, les 6 autres en Spring Boot) + eureka, api-gateway, meeting-service (Node.js), notification-service (Python)
├── Frontend/             # Interface utilisateur (Angular 21)
├── Documentation/
│   ├── Presentation/     # Supports de présentation
│   └── Diagrams/         # Diagrammes (UML, architecture, etc.)
└── README.md
```

## Installation

_À compléter._

## Utilisation

_À compléter._

## 👥 Membres de l'équipe

| Membre | Module / Rôle | Entités gérées | Type de base |
|---|---|---|---|
| Personne 1 | Sécurité & Accès | `User`, `Role` | PostgreSQL |
| Personne 2 | Localisation | `City`, `Region` | PostgreSQL |
| Personne 3 | Prévisions Météo | `Forecast`, `WeatherDetail` | MongoDB |
| Personne 4 | Alertes & Canaux | `Alert`, `Notification` | MongoDB |
| Personne 5 | Capteurs IoT | `Station`, `SensorMeasurement` | InfluxDB |
| Personne 6 | Statistiques Climat | `HistoricalLog`, `ClimateStatistic` | MongoDB |
| Personne 7 | Recommandations & Préférences | `WeatherAdvice`, `UserPreference` | MongoDB / PostgreSQL |

## 🧭 Atelier : Implémentation « Eureka server »

Tous les services s'enregistrent auprès du même serveur Eureka et se retrouvent par leur nom.

| Service | Technologie | Port | Nom dans Eureka | Dossier |
|---|---|---|---|---|
| Eureka Server | Spring Boot + Spring Cloud Netflix Eureka | `8761` | – | [Backend/eureka](Backend/eureka) |
| Alert & Notification | Spring Boot | `8083` | `ALERT-NOTIFICATION-SERVICE` | [Backend/alert-notification-service](Backend/alert-notification-service) |
| Meeting | Node.js / Express + `eureka-js-client` | `8083` (variable `PORT`) | `MEETING` | [Backend/meeting-service](Backend/meeting-service) |
| Notification | Python / FastAPI + `py-eureka-client` | `8084` (variable `PORT`) | `NOTIFICATION` | [Backend/notification-service](Backend/notification-service) |

> Meeting (port de l'atelier) et Alert & Notification (port SkyTrack) utilisent tous les deux `8083` par défaut. Pour les lancer ensemble, démarrer Meeting sur un autre port, par exemple `PORT=8093`.

### Lancement

```bash
# 1. Serveur Eureka (à démarrer en premier)
cd Backend/eureka && mvn spring-boot:run

# 2. Meeting : deux instances sur deux ports
cd Backend/meeting-service && npm install
PORT=8083 npm start
PORT=8093 npm start

# 3. Notification
cd Backend/notification-service
python -m venv .venv && .venv/Scripts/pip install -r requirements.txt   # Linux/macOS : .venv/bin/pip
PORT=8084 .venv/Scripts/python main.py
```

Vérification :

- Dashboard : http://localhost:8761
- `GET http://localhost:8083/api/meetings/hello`
- `GET http://localhost:8084/api/notifications/hello`

### Capture du dashboard Eureka

Deux instances de **MEETING** (ports 8083 et 8093) et une instance de **NOTIFICATION**, toutes `UP` :

![Dashboard Eureka](Documentation/screenshots/eureka-dashboard.png)

## 🩺 Atelier : Observabilité avec Spring Boot Actuator

### Alert & Notification Service (Spring Boot)

- Dépendance `spring-boot-starter-actuator`, endpoints exposés : `health`, `info`, `metrics`, `loggers`.
- `management.endpoint.health.show-details=always` : détail des composants (`mongo`, `diskSpace`, `ping`, `discoveryComposite`, `alertStore`).
- `eureka.client.healthcheck.enabled=true` : le statut de `/actuator/health` est transmis à Eureka. Si MongoDB tombe, l'instance passe **DOWN** dans le dashboard.
- `/actuator/info` publie `info.app.*` (nom, version, description, équipe).
- HealthIndicator personnalisé [`AlertStoreHealthIndicator`](Backend/alert-notification-service/src/main/java/com/skytrack/alertnotification/health/AlertStoreHealthIndicator.java) : composant `alertStore`, `UP` avec le nombre d'alertes et de notifications, `DOWN` si les collections MongoDB ne sont pas lisibles.

| Endpoint | URL |
|---|---|
| Santé | http://localhost:8083/actuator/health |
| Informations | http://localhost:8083/actuator/info |
| Métriques | http://localhost:8083/actuator/metrics · `/actuator/metrics/http.server.requests` · `?tag=status:200` |
| Niveau des logs | `POST http://localhost:8083/actuator/loggers/com.skytrack` avec `{"configuredLevel": "DEBUG"}` |

### Partie 5 : Meeting (Node.js) et Notification (Python)

Les deux services exposent `GET /health` (`{"status": "UP"}`, code 200) et `GET /info` (nom et version), et déclarent ces URL dans Eureka lors de l'enregistrement :

- Meeting : `healthCheckUrl` et `statusPageUrl` dans la configuration de `eureka-js-client`.
- Notification : `health_check_url` et `status_page_url` dans `eureka_client.init_async(...)`.

Le lien de chaque instance dans le dashboard ouvre `/info` :

| Meeting `/info` | Notification `/info` |
|---|---|
| ![Meeting info](Documentation/screenshots/meeting-info.png) | ![Notification info](Documentation/screenshots/notification-info.png) |

| Meeting `/health` | Notification `/health` |
|---|---|
| ![Meeting health](Documentation/screenshots/meeting-health.png) | ![Notification health](Documentation/screenshots/notification-health.png) |

Les deux URL apparaissent dans le registre (`GET http://localhost:8761/eureka/apps/NOTIFICATION`) :

![Registre NOTIFICATION](Documentation/screenshots/eureka-apps-notification.png)

## 🚪 Atelier n°6 : Implémentation « API Gateway »

La Gateway partagée de l'équipe ([Backend/api-gateway](Backend/api-gateway), Spring Cloud Gateway WebFlux, port `8080`) est le point d'entrée unique vers les microservices. Elle est enregistrée dans Eureka sous le nom `API-GATEWAY`.

> ⚠️ Sur une machine où le port `8080` est déjà pris (Oracle Database, User Service .NET…), lancer la Gateway sur un autre port : `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8090`. Les tests et captures ci-dessous ont été faits sur le port `8090`.

### Parties 1 et 2 : projet Gateway et routage statique

- Dépendances `spring-cloud-starter-gateway-server-webflux` et `spring-cloud-starter-netflix-eureka-client`, annotation `@EnableDiscoveryClient`.
- Route **statique** (URL directe, sans Eureka) : `/api/preferences/**` → `http://localhost:8085` (Analytics & Preferences).

### Partie 3 : routage dynamique avec Eureka

Les routes de l'Alert & Notification Service utilisent `lb://alert-notification-service` : la Gateway demande à Eureka la liste des instances et répartit la charge entre elles.

| Route | Predicate | Destination |
|---|---|---|
| `ALERT-NOTIFICATION` | `Path=/api/alerts/**,/api/notifications/**` | `lb://alert-notification-service` |
| `ALERT-NOTIFICATION-DOCS` | `Path=/alert-notification-service/**` + `StripPrefix=1` | `lb://alert-notification-service` |

Les logs `logging.level.org.springframework.cloud.gateway=DEBUG` et `logging.level.reactor.netty.http.client=DEBUG` affichent pour chaque requête l'instance choisie (ligne `Handler is being applied: {uri=http://…:8083/api/alerts}`).

![Eureka : Gateway et deux instances d'Alert & Notification](Documentation/screenshots/gateway-eureka.png)

**Question 2.b : algorithme de load balancing par défaut.** Deux instances de l'Alert & Notification Service (ports `8083` et `8183`), 10 requêtes `GET /api/alerts` via la Gateway. Instances choisies :

```
8183 8083 8183 8083 8183 8083 8183 8083 8183 8083
```

Les instances sont choisies **à tour de rôle**, toujours dans le même ordre : l'algorithme par défaut de Spring Cloud LoadBalancer est le **Round Robin** (`RoundRobinLoadBalancer`). Logs : [q2b-round-robin.log](Documentation/api-gateway/q2b-round-robin.log).

**Question 3 : autres algorithmes et Random pour un seul service.**

| Algorithme | Principe |
|---|---|
| Round Robin (défaut) | chaque instance à tour de rôle |
| Random | instance tirée au hasard à chaque requête |
| Weighted | instances pondérées par un poids (métadonnée `weight`) |
| Same instance preference | réutilise l'instance choisie précédemment tant qu'elle est disponible |
| Request-based sticky session | même instance pour un client (cookie `sc-lb-instance-id`) |
| Health-check | n'envoie qu'aux instances qui répondent à leur health check |
| Zone preference | préfère les instances de la même zone |
| Weighted Response Time, Zone Avoidance | stratégies historiques de Netflix Ribbon |

La stratégie Random est appliquée **uniquement** à `alert-notification-service` grâce à `@LoadBalancerClient` ([loadbalancer/](Backend/api-gateway/src/main/java/com/skytrack/apigateway/loadbalancer)) :

```java
@Configuration
@LoadBalancerClient(name = "alert-notification-service",
        configuration = AlertNotificationLoadBalancerConfig.class)
public class LoadBalancerConfiguration { }

// Pas de @Configuration ici : sinon le scan des composants appliquerait Random à TOUS les services
public class AlertNotificationLoadBalancerConfig {
    @Bean
    public ReactorLoadBalancer<ServiceInstance> randomLoadBalancer(Environment environment,
                                                                   LoadBalancerClientFactory factory) {
        String name = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        return new RandomLoadBalancer(
                factory.getLazyProvider(name, ServiceInstanceListSupplier.class), name);
    }
}
```

Résultat sur 20 requêtes : l'ordre n'est plus régulier et la même instance peut être choisie plusieurs fois de suite :

```
8183 8083 8083 8183 8083 8183 8083 8183 8183 8083 8183 8083 8183 8183 8183 8083 8083 8183 8083 8183
```

Logs : [q3-random.log](Documentation/api-gateway/q3-random.log). Pour revenir au Round Robin sans toucher au code : `skytrack.loadbalancer.random.enabled=false`.

### Partie 4 : documentation (Swagger) et tests (Postman)

- Alert & Notification Service : `springdoc-openapi-starter-webmvc-ui`, contrôleurs annotés avec `@Tag`, `@Operation` et `@ApiResponse`, et `server.forward-headers-strategy=framework` pour que Swagger affiche l'URL de la Gateway.
- Gateway : `springdoc-openapi-starter-webflux-ui` et portail unifié `springdoc.swagger-ui.urls[0]` → `/alert-notification-service/v3/api-docs`.
- Portail Swagger unifié : http://localhost:8080/swagger-ui.html

![Portail Swagger unifié via la Gateway](Documentation/screenshots/gateway-swagger.png)

Collection Postman exportée : [SkyTrack-API-Gateway.postman_collection.json](Documentation/postman/SkyTrack-API-Gateway.postman_collection.json). Toutes les requêtes passent par la Gateway (variable `gatewayUrl`), avec au moins une requête par microservice : 8 requêtes et 14 assertions, toutes réussies.

| Requête | Microservice | Statut |
|---|---|---|
| `POST /api/alerts` | Alert & Notification | 201 |
| `GET /api/alerts` | Alert & Notification | 200 |
| `GET /api/alerts/{id}` | Alert & Notification | 200 |
| `GET /api/alerts/{id}/notifications` | Alert & Notification | 200 |
| `GET /api/notifications/unread-count?userId=1` | Alert & Notification | 200 |
| `GET /alert-notification-service/v3/api-docs` | Alert & Notification | 200 |
| `POST /api/preferences` | Analytics & Preferences | 201 |
| `GET /api/preferences/1` | Analytics & Preferences | 200 |
