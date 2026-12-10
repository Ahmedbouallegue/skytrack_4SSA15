# Forecast Service

Microservice **3** de SkyTrack : gestion des **prévisions météorologiques** par ville.

| | |
|---|---|
| Responsable | Med Dhia Allagui |
| Technologie | Spring Boot 3.3 (Java 17) |
| Base de données | MongoDB (`forecast_db`, port `27017`) |
| Port de l'API | `8082` |

## 1. Responsabilités (contexte borné)

Le Forecast Service est le **seul propriétaire des prévisions météo**. Il :

- crée, modifie, supprime et consulte les bulletins de prévision d'une ville pour une date donnée ;
- stocke, pour chaque prévision, les détails atmosphériques (température, humidité, vent, pression) ;
- enrichit une prévision avec le nom de la ville en interrogeant le Location Service.

Il **ne gère pas** : les villes et régions (Location Service), les alertes (Alert & Notification Service), les mesures réelles des capteurs (IoT Sensor Service), ni les moyennes historiques (Analytics Service). Une prévision est une **estimation du futur**, alors qu'une mesure IoT ou un historique décrivent le **passé** : ce sont deux capacités métier distinctes.

## 2. Modèle de données

### Entités

```
Forecast  (document de la collection "forecasts")
├── id            : String     (ObjectId MongoDB)
├── cityId        : Long       (indexé, lien logique → Location Service)
├── date          : LocalDate
├── summary       : String     (ex. "Ensoleillé", "Pluie modérée")
└── weatherDetail : WeatherDetail   ← sous-document embarqué (composition 1..1)
        ├── temperature : Double  (°C)
        ├── humidity    : Double  (%)
        ├── windSpeed   : Double  (km/h)
        └── pressure    : Double  (hPa)
```

Code : [`Forecast.java`](src/main/java/com/skytrack/forecast/entity/Forecast.java), [`WeatherDetail.java`](src/main/java/com/skytrack/forecast/entity/WeatherDetail.java).

### Exemple de document MongoDB

```json
{
  "_id": "6730f1c2a4b5c6d7e8f90123",
  "cityId": 5,
  "date": "2026-11-10",
  "summary": "Ensoleillé",
  "weatherDetail": {
    "temperature": 21.5,
    "humidity": 60.0,
    "windSpeed": 12.0,
    "pressure": 1015.0
  }
}
```

### Choix de MongoDB

- **Composition naturelle** : un `WeatherDetail` n'existe jamais sans son `Forecast`. En document, il est embarqué : une prévision se lit et s'écrit en **une seule opération**, sans jointure.
- **Données modifiables** : une prévision est corrigée quand de nouveaux modèles météo arrivent, ce que MongoDB gère simplement (contrairement à InfluxDB, fait pour l'ajout de points jamais modifiés).
- **Schéma flexible** : on pourra ajouter des champs (indice UV, probabilité de pluie…) sans migration de schéma.
- **Pas de relations entre services** : la ville n'est référencée que par `cityId`, donc une base relationnelle n'apporterait rien ici.

## 3. API REST

Base : `http://localhost:8082/api/forecasts` · format JSON.

| Méthode | URI | Description | Codes de statut |
|---|---|---|---|
| `GET` | `/api/forecasts` | Liste des prévisions. Filtres optionnels : `?cityId=5`, `?date=2026-11-10` | `200` |
| `GET` | `/api/forecasts/{id}` | Une prévision | `200`, `404` |
| `GET` | `/api/forecasts/{id}/details` | Prévision enrichie du nom de la ville (appel au Location Service) | `200`, `404` |
| `POST` | `/api/forecasts` | Créer une prévision | `201` (+ en-tête `Location`), `400`, `404` (ville inconnue), `409` (déjà une prévision pour cette ville et cette date), `503` (Location Service indisponible) |
| `PUT` | `/api/forecasts/{id}` | Modifier une prévision | `200`, `400`, `404` |
| `DELETE` | `/api/forecasts/{id}` | Supprimer une prévision | `204`, `404` |

Règles de validation (`400 Bad Request`) : `cityId`, `date` et `weatherDetail` obligatoires ; `humidity` entre 0 et 100 ; `windSpeed` ≥ 0.

Exemple de réponse de `GET /api/forecasts/{id}/details` :

```json
{
  "id": "6730f1c2a4b5c6d7e8f90123",
  "cityId": 5,
  "cityName": "Paris",
  "date": "2026-11-10",
  "summary": "Ensoleillé",
  "weatherDetail": { "temperature": 21.5, "humidity": 60.0, "windSpeed": 12.0, "pressure": 1015.0 }
}
```

## 4. Interactions avec les autres microservices

| Sens | Service | Données échangées | Mode |
|---|---|---|---|
| **Appelé par** | Frontend Angular (via l'API Gateway) | Prévisions (JSON) | Synchrone, REST |
| **Appelle** | Location Service (`GET /api/cities/{id}`) | Envoie `cityId`, reçoit `{ id, name, … }` | Synchrone, OpenFeign |
| **Appelle** | IoT Sensor Service (`GET /api/stations/{id}`, `GET /api/stations/{id}/measurements`) | Envoie `stationId`, reçoit la station et ses mesures des 24 dernières heures | Synchrone, OpenFeign |

Le Forecast Service n'est appelé par aucun autre microservice et n'appelle ni le User Service, ni l'Alert, ni l'Analytics Service.

### Pourquoi synchrone (OpenFeign) ?

- À la **création** d'une prévision, il faut savoir **immédiatement** si le `cityId` existe pour accepter ou refuser la requête.
- À l'**affichage**, l'utilisateur attend le nom de la ville dans la même réponse.

Dans les deux cas, la réponse est nécessaire pour répondre au client : un échange asynchrone (message broker) ne conviendrait pas. Le client Feign appelle le service par son nom Eureka (`location-service`), sans adresse codée en dur.

### Comportement si le Location Service est indisponible

Protection par **timeout** (2 s) et **circuit breaker** (Resilience4j) sur le client Feign :

| Opération | Comportement |
|---|---|
| Lecture simple (`GET /api/forecasts`, `/{id}`) | **Aucun impact** : n'appelle pas le Location Service. |
| Lecture enrichie (`GET /{id}/details`) | **Mode dégradé** : la prévision est renvoyée avec `cityName: null` (`200`). La météo reste consultable. |
| Création (`POST`) | **Refus** avec `503 Service Unavailable` : on n'enregistre pas une prévision dont la ville n'a pas pu être vérifiée. |
| Modification / suppression | Pas d'appel au Location Service (le `cityId` n'est pas modifiable). |

Implémentation : `client/LocationClient` (interface `@FeignClient(name = "location-service")`) et `client/LocationGateway`, qui entoure l'appel du circuit breaker `location` (Resilience4j). Un `404` du Location Service n'est pas compté comme un échec : il signifie simplement que la ville n'existe pas.

Tests réalisés avec le vrai Location Service (enregistré dans Eureka) :

| Scénario | Résultat |
|---|---|
| `POST` avec une ville existante | `201 Created` |
| `POST` avec `cityId` inexistant (999) | `404` — « Ville introuvable dans le Location Service : 999 » |
| `GET /{id}/details` | `200`, `"cityName": "Tunis"` |
| Location Service arrêté → `POST` | `503` en ~2 s (timeout) |
| Location Service arrêté → `GET /{id}/details` | `200`, `"cityName": null` (mode dégradé) |

Au démarrage, le Forecast Service peut répondre `503` pendant ~30 s si le Location Service vient d'être lancé : le temps que le registre Eureka local soit rafraîchi.

### Atelier « Communication synchrone » : second client OpenFeign (IoT Sensor Service)

Une prévision peut indiquer la **station IoT** qui a servi de source (`stationId`, facultatif).
Le Forecast Service joue alors le rôle de **consommateur** de deux fournisseurs, retrouvés **par leur nom Eureka** :

| Client Feign | Nom Eureka | Méthodes | DTO |
|---|---|---|---|
| `LocationClient` | `location-service` | `GET /api/cities/{id}` | `CityDto(id, name, country)` |
| `IotClient` | `iot-sensor-service` | `GET /api/stations/{id}`, `GET /api/stations/{id}/measurements` | `StationDto(id, name)`, `MeasurementDto(timestamp, stationId, temperature, humidity, rainfall)` |

Règles à la création (et à la modification si `stationId` change) :

| N° | Règle | Erreur |
|---|---|---|
| 1 | Une seule prévision par ville et par date | `409 Conflict` |
| 2 | La ville doit exister (Location) | `404 Not Found` |
| 3 | La station, si indiquée, doit exister (IoT) | `404 Not Found` |
| 4 | La station doit avoir envoyé au moins une mesure depuis 24 h (station « active ») | `409 Conflict` |
| 5 | Validation des données (`summary`, `weatherDetail`, format de `stationId`) | `400 Bad Request` |

Erreurs distantes :

| Situation | Exception | Réponse |
|---|---|---|
| Ville ou station introuvable | `FeignException.NotFound` | `404` |
| Service arrêté, absent d'Eureka ou trop lent | `RetryableException` / `FeignException` / timeout (circuit breaker) | `503` |
| Réponse JSON illisible pour le DTO | `DecodeException` | `502 Bad Gateway` |

`GET /api/forecasts/{id}/details` est enrichi par **deux appels Feign** : `cityName` (Location) + `station` et
`latestMeasurement` (IoT). Chaque partie vaut `null` si le service correspondant ne répond pas (mode dégradé).

Les appels Feign apparaissent dans la console (`logger-level=basic`) :
```
[LocationClient#getCity] ---> GET http://location-service/api/cities/2 HTTP/1.1
[LocationClient#getCity] <--- HTTP/1.1 200 (6ms)
[IotClient#getStation] ---> GET http://iot-sensor-service/api/stations/1 HTTP/1.1
[IotClient#getStation] <--- HTTP/1.1 200 (12ms)
[IotClient#getMeasurements] ---> GET http://iot-sensor-service/api/stations/1/measurements HTTP/1.1
[IotClient#getMeasurements] <--- HTTP/1.1 200 (20ms)
```

Tests réalisés (Eureka, Location, IoT, API Gateway et Keycloak démarrés) :

| N° | Scénario | Résultat |
|---|---|---|
| 1 | Ville 2 + station `1` (une mesure récente) | `201 Created` |
| 2 | Même ville, même date | `409` — « Une prévision existe déjà pour la ville 2 à la date 2026-12-28 » |
| 3 | Station `st-vide` (aucune mesure) | `409` — « La station st-vide n'a envoyé aucune mesure depuis 24 h » |
| 4 | Station `inconnue` / ville 999 | `404` |
| 5 | IoT arrêté → `POST` avec station | `503` ; sans station : `201` (IoT non appelé) ; `/details` : `station: null` |
| 6 | Console du Forecast Service | lignes `---> GET http://iot-sensor-service/...` visibles |
| – | `/details` | `"cityName": "Ariana"`, `"station": {"id":"1","name":"lpp"}`, `"latestMeasurement": {...}` |

Tests automatisés : `IotGatewayTest` (404 → vide, service arrêté → 503, JSON illisible → 502, dernière mesure)
et `ForecastServiceTest` (règles 3 et 4, IoT indisponible, détails enrichis et mode dégradé). 30 tests, tous verts.

Remarque : l'IoT Sensor Service renvoie actuellement `"timestamp": null` dans les mesures lues ; la dernière mesure
est alors la dernière de la liste (triée par date côté IoT).

## 5. Lancement

Prérequis : Java 17, Maven 3.9+, MongoDB sur `localhost:27017`.

Ordre de démarrage :

1. **MongoDB** sur `localhost:27017`.
2. **Eureka Server** ([`Backend/eureka-server`](../eureka-server/README.md)) :
   ```bash
   cd Backend/eureka-server
   mvn spring-boot:run
   ```
3. **Forecast Service** :
   ```bash
   cd Backend/forecast-service
   mvn spring-boot:run
   ```

Le service démarre sur `http://localhost:8082` et s'enregistre dans Eureka sous le nom `FORECAST-SERVICE` (visible sur http://localhost:8761).

> État actuel (validation 1) : projet créé, entités et configuration en place, le service compile et démarre. La logique métier (repository, service, contrôleur, client Feign) sera développée après la validation de la conception.

## 6. Observabilité (Spring Boot Actuator)

Sans Actuator, Eureka ne connaît que le *heartbeat* envoyé toutes les 30 s : si MongoDB tombe, le processus tourne toujours et l'instance reste **UP**. Avec `eureka.client.healthcheck.enabled=true`, le statut de `/actuator/health` est transmis à Eureka : une instance malade passe **DOWN** et n'est plus proposée aux autres services.

### Endpoints exposés

| Endpoint | Contenu |
|---|---|
| `GET /actuator/health` | Statut global et composants : `mongo`, `forecastStore`, `diskSpace`, `discoveryComposite`, `ping` |
| `GET /actuator/info` | Nom, version, description, base de données et équipe (propriétés `info.app.*`) |
| `GET /actuator/metrics` | Liste des métriques (mémoire JVM, threads, requêtes HTTP…) ; `/actuator/metrics/{nom}` pour une métrique précise |
| `GET/POST /actuator/loggers/{package}` | Lire ou changer le niveau des logs **sans redémarrer** |

Configuration (`application.properties`) :

```properties
management.endpoints.web.exposure.include=health,info,metrics,loggers
management.endpoint.health.show-details=always
management.info.env.enabled=true
eureka.client.healthcheck.enabled=true
spring.data.mongodb.uri=mongodb://localhost:27017/forecast_db?serverSelectionTimeoutMS=2000
```

Le `serverSelectionTimeoutMS=2000` fait répondre `/actuator/health` en environ 2 s quand MongoDB est arrêté, au lieu des 30 s par défaut du driver.

> Les accents des propriétés `info.*` sont écrits en `\u00e9` : Spring Boot lit `application.properties` en ISO-8859-1.

### Indicateur de santé personnalisé : `forecastStore`

[`ForecastStoreHealthIndicator`](src/main/java/com/skytrack/forecast/health/ForecastStoreHealthIndicator.java) vérifie que la collection `forecasts` est lisible et indique le nombre de prévisions :

```json
"forecastStore": { "status": "UP", "details": { "collection": "forecasts", "forecasts": 0 } }
```

Si la lecture échoue, il passe **DOWN** avec le message d'erreur. Il **ne dépend volontairement pas du Location Service** : si Location tombe, le Forecast Service reste disponible en mode dégradé (`cityName: null`, voir section 4). Le faire passer DOWN propagerait la panne d'un service à un autre, ce que l'architecture cherche à éviter.

### Test de panne de la base de données

| Étape | Résultat observé |
|---|---|
| Tout démarré | `/actuator/health` → **UP** (HTTP 200) ; Eureka → `FORECAST-SERVICE` **UP** |
| Arrêt de MongoDB | `/actuator/health` → **DOWN** (HTTP **503**, réponse en 4 s) : `mongo` et `forecastStore` DOWN |
| | Eureka → `FORECAST-SERVICE` **DOWN** après environ 12 s |
| Redémarrage de MongoDB | `/actuator/health` → **UP** (HTTP 200) ; Eureka → **UP** après environ 40 s |

### Métriques et niveau des logs

Le service n'a pas encore d'API métier : les requêtes mesurées sont des appels répétés à `/actuator/health`.

- `/actuator/metrics` expose **55** métriques ; `jvm.memory.used` ≈ **146 Mo**.
- `/actuator/metrics/http.server.requests` après une dizaine d'appels : **COUNT = 14** requêtes traitées, **MAX = 0,099 s** pour la plus lente.
- `/actuator/metrics/http.server.requests?tag=status:200` : ne garde que les réponses **200** ; même ordre de grandeur (**COUNT = 15**, la requête précédente vers `/actuator/metrics` ayant elle aussi été comptée).
- `GET /actuator/loggers/com.skytrack.forecast` → `{"effectiveLevel":"INFO"}` ;
  `POST` avec `{"configuredLevel":"DEBUG"}` → **204**, puis le niveau effectif devient **DEBUG**, sans redémarrage ;
  `POST` avec `{"configuredLevel":null}` remet le niveau par défaut.

### Captures

| | |
|---|---|
| Eureka, service UP | ![Eureka UP](docs/captures/eureka-up.png) |
| `/actuator/health` UP | ![health UP](docs/captures/health-up.png) |
| `/actuator/health` DOWN (MongoDB arrêté) | ![health DOWN](docs/captures/health-down.png) |
| Eureka, service DOWN | ![Eureka DOWN](docs/captures/eureka-down.png) |
| `/actuator/info` | ![info](docs/captures/info.png) |
| `/actuator/metrics/http.server.requests` | ![metrics](docs/captures/metrics.png) |

## 7. Sécurité (Keycloak, OAuth2 Resource Server)

Le service valide les **JWT émis par Keycloak** (realm `SkyTrack`, client `forecast-service`).
Les rôles du client (`resource_access.forecast-service.roles`) sont convertis en `ROLE_admin` / `ROLE_user`
par `KeycloakRolesConverter`.

| Requête | Accès |
|---|---|
| `/actuator/**`, `/swagger-ui.html`, `/v3/api-docs/**` | public (tableau de bord, Eureka, documentation) |
| `GET /api/forecasts`, `GET /api/forecasts/{id}`, `GET /api/forecasts/{id}/details` | tout token valide (rôle `user` ou `admin`) |
| `POST`, `PUT`, `DELETE /api/forecasts/**` | rôle **`admin`** (`@PreAuthorize`) |

Réponses d'erreur au format `ApiError` : **401** (token absent, invalide ou expiré), **403** (rôle admin requis).
Le token est transmis tel quel par l'API Gateway (en-tête `Authorization`).

### Mise en place

1. Keycloak 26 en local (port 8089, le 8080 étant celui de l'API Gateway) :
   ```bash
   docker run -d --name keycloak -p 8089:8080 \
     -e KC_BOOTSTRAP_ADMIN_USERNAME=admin -e KC_BOOTSTRAP_ADMIN_PASSWORD=admin \
     quay.io/keycloak/keycloak:26.0 start-dev
   ```
2. Realm, client, rôles et comptes de test : `bash Backend/forecast-service/keycloak/setup-keycloak.sh`
   (affiche le secret du client à la fin).

| Compte de test | Mot de passe | Rôle |
|---|---|---|
| `admin` | `admin` | `admin` |
| `user` | `user` | `user` |

Configuration (`application.properties`, surchargeable par variables d'environnement) :

| Propriété | Variable | Défaut |
|---|---|---|
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `KEYCLOAK_ISSUER_URI` | `http://localhost:8089/realms/SkyTrack` |
| `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` | `KEYCLOAK_JWK_SET_URI` | `http://localhost:8089/realms/SkyTrack/protocol/openid-connect/certs` |

Dans Docker, garder `KEYCLOAK_ISSUER_URI` égal à l'adresse utilisée pour **obtenir** le token
(claim `iss`, ex. `http://localhost:8089/...`) et pointer `KEYCLOAK_JWK_SET_URI` vers `http://keycloak:8080/realms/SkyTrack/protocol/openid-connect/certs`.

### Obtenir un token (Postman ou curl)

Postman : Authorization > OAuth 2.0 > Grant type **Password Credentials**,
Access Token URL `http://localhost:8089/realms/SkyTrack/protocol/openid-connect/token`,
Client ID `forecast-service`, Client Secret (onglet Credentials du client), Username / Password `admin` / `admin`.
Swagger : bouton **Authorize**, coller l'access token.

```bash
TOKEN=$(curl -s -u "forecast-service:<client-secret>" -d grant_type=password -d username=admin -d password=admin \
  http://localhost:8089/realms/SkyTrack/protocol/openid-connect/token | python -c "import sys,json;print(json.load(sys.stdin)['access_token'])")
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/forecasts
```

### Résultats des tests

- Tests automatisés (`ForecastSecurityTest`, MockMvc + JWT simulés) : sans token 401, lecture avec `user` 200,
  création avec `user` 403, création avec `admin` 201, suppression sans rôle 403. 17 tests au total, tous verts.
- Test réel (Keycloak + Eureka + Location + API Gateway) : sans token **401** ; `user` lit **200** mais `POST`/`DELETE` **403** ;
  `admin` crée **201** via la gateway, `/details` renvoie toujours `cityName` (Feign vers Location), supprime **204** ;
  `/actuator/health` et `/v3/api-docs` restent publics (**200**).

### Équipe SkyTrack

Med Dhia Allagui (Forecast) · Yasmine Fehri (Alert & Notification) · Ahmed Bouallegue (User) · Abdallah Grissa (Analytics & Preferences) · Yassine Wesslati (IoT Sensor) · Salim Khaldi (Location)
