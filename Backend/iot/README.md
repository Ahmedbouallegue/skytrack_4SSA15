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
