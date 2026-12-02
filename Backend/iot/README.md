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

## Démarrage

Prérequis : Java 17, Maven 3.9+, InfluxDB disponible sur le port `8086` et Eureka Server sur le port `8761`.

Depuis ce dossier :

```bash
mvn spring-boot:run
```

Le service écoute sur `http://localhost:8084` et s'enregistre dans Eureka sous le nom `IOT-SENSOR-SERVICE`.
