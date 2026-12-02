# IoT Sensor Service

Microservice **5** de SkyTrack : collecte des mesures envoyées par les stations météo.

| | |
|---|---|
| Technologie | Spring Boot 3.3 + Java 17 |
| Base de données | InfluxDB |
| Port de l'API | `8084` |

## Entités

### `Station`

Représente l'identité et le nom d'une station. Les mesures conservent uniquement son identifiant ; il n'y a pas de relation physique entre les stations et les mesures.

### `SensorMeasurement`

Chaque objet représente un point de la mesure InfluxDB `sensor_measurements` :

| Champ | Rôle |
|---|---|
| `timestamp` (`Instant`) | Horodatage du relevé |
| `stationId` (`String`) | Tag identifiant la station |
| `temperature` (`Double`) | Température |
| `humidity` (`Double`) | Humidité |
| `rainfall` (`Double`) | Précipitations |

Les mesures sont enregistrées comme points horodatés. `stationId` est un tag InfluxDB, pas une clé étrangère ; le service IoT reste autonome vis-à-vis des autres microservices.

Code : [`Station.java`](src/main/java/com/skytrack/iot/entity/Station.java), [`SensorMeasurement.java`](src/main/java/com/skytrack/iot/entity/SensorMeasurement.java).

Les stations sont aussi dans InfluxDB (mesure `stations`, un point par station à la date epoch) : le bucket doit donc avoir une **rétention infinie**.

## API

| Méthode | Chemin | Rôle |
|---|---|---|
| `GET` | `/api/stations` | Lister les stations |
| `GET` | `/api/stations/{id}` | Lire une station |
| `POST` | `/api/stations` | Enregistrer une station |
| `POST` | `/api/stations/{id}/measurements` | Recevoir une mesure (`timestamp` facultatif) |
| `GET` | `/api/stations/{id}/measurements?from=&to=` | Lire un intervalle (24 dernières heures par défaut) |

Une mesure n'est ni modifiée ni supprimée. Swagger : `http://localhost:8084/swagger-ui.html`. CORS : `http://localhost:4200`.

## Démarrage

Prérequis : Java 17, Maven 3.9+, InfluxDB 2 disponible sur le port `8086` et Eureka Server sur le port `8761`.

InfluxDB en local (jeton de développement uniquement) :

```bash
docker run -d --name skytrack-iot-influx -p 8086:8086 -e DOCKER_INFLUXDB_INIT_MODE=setup -e DOCKER_INFLUXDB_INIT_USERNAME=admin -e DOCKER_INFLUXDB_INIT_PASSWORD=skytrack-dev -e DOCKER_INFLUXDB_INIT_ORG=skytrack -e DOCKER_INFLUXDB_INIT_BUCKET=sensors -e DOCKER_INFLUXDB_INIT_ADMIN_TOKEN=skytrack-dev-token influxdb:2.7
```

Configuration par variables d'environnement : `INFLUX_URL`, `INFLUX_TOKEN`, `INFLUX_ORG`, `INFLUX_BUCKET`.

Depuis ce dossier :

```bash
mvn spring-boot:run
```

Le service écoute sur `http://localhost:8084` et s'enregistre dans Eureka sous le nom `IOT-SENSOR-SERVICE`.

## Observabilité (atelier Actuator)

Équipe : Med Dhia Allagui, Yasmine Fehri, Ahmed Bouallegue, Abdallah Grissa, Yassine Wesslati, Salim Khaldi.

Adaptation à SkyTrack : IoT Sensor Service (InfluxDB) joue le rôle de Job (MySQL). L'API Gateway reçoit aussi la configuration Actuator (`health`, `info`, `metrics`).

| Étape | Résultat | Capture |
|---|---|---|
| `/actuator/health` | `UP`, composant `influx` fourni par [`InfluxHealthIndicator`](src/main/java/com/skytrack/iot/health/InfluxHealthIndicator.java) | [health-up](docs/captures/health-up.png) |
| `/actuator/info` | Nom, version, description, base, équipe | [info](docs/captures/info.png) |
| Dashboard Eureka, état normal | `IOT-SENSOR-SERVICE` `UP` | [eureka-up](docs/captures/eureka-up.png) |
| Panne : `docker stop skytrack-iot-influx` | `influx` et le service `DOWN`, HTTP 503 | [health-down](docs/captures/health-down.png) |
| Dashboard Eureka pendant la panne | `IOT-SENSOR-SERVICE` `DOWN` en moins de 30 s | [eureka-down](docs/captures/eureka-down.png) |
| Reprise : `docker start skytrack-iot-influx` | Repasse `UP`, HTTP 200 | – |

À la reprise, `/actuator/health` peut rester en 503 un peu plus longtemps que le dashboard : le composant `eureka` lit le registre en cache local (rafraîchi toutes les 30 s).

**Question (`/actuator/metrics/http.server.requests`)**, mesurée après 5 appels à `/api/stations` et 1 appel à une station inconnue (404) :

- `COUNT` = **10** requêtes, appels à `/actuator` compris ;
- `MAX` = **1,058 s** (le premier appel à `/api/stations`, probablement ; `MAX` porte sur une fenêtre glissante et décroît ensuite) ;
- `?tag=status:200` limite la mesure aux réponses 200 : `COUNT` = **10**, car la requête de métriques précédente s'est ajoutée entre-temps et la 404 est exclue (`outcome` ne contient plus que `SUCCESS`).

La [capture](docs/captures/metrics-http-requests.png) a été prise plus tard, d'où des valeurs différentes (`COUNT` = 34).

**Logs sans redémarrage** (`/actuator/loggers/com.skytrack.iot`), niveau `INFO` → `DEBUG` (HTTP 204) :

```bash
curl -X POST -H "Content-Type: application/json" -d '{"configuredLevel":"DEBUG"}' http://localhost:8084/actuator/loggers/com.skytrack.iot
```
