# SkyTrack distributed communication

## Communication map

```mermaid
flowchart LR
  UI[Angular] --> GW[API Gateway]
  GW --> A[Analytics and Preferences]
  GW --> F[Forecast]
  GW --> N[Alert and Notification]
  E[Eureka registry] -. selects registered instances .-> A
  E -. selects registered instances .-> F
  E -. selects registered instances .-> N
  A -->|Feign with caller JWT| I[IoT Sensor]
  F -->|Feign with caller JWT| L[Location]
  N -->|Feign with caller JWT| L
  I --> IDB[(InfluxDB)]
  A --> MDB[(Analytics MongoDB)]
```

```mermaid
flowchart LR
  SW[IoT measurement write] --> IDB[(InfluxDB)]
  IDB --> P[IoT publisher]
  P -->|Persistent JSON via default exchange| Q[sensorQueue]
  Q -->|Ack after processing| C[Analytics consumer]
  C -->|Unique station and sample timestamp| M[(MongoDB processing receipts)]
  C -->|After bounded attempts| D[sensorQueue.dlq]
```

| Interaction | Before | After |
| --- | --- | --- |
| Analytics → IoT | No HTTP dependency | `IotClient` reads stations and time-bounded history from `iot-sensor-service`. |
| Forecast → Location | CRUD accepted an unchecked logical city reference | `LocationClient` validates city references before creating or updating, and enriches forecast details on demand. |
| Alert → Location | Feign used a configured absolute URL and forwarded the user JWT | Name-only Feign resolves `location-service` via Eureka. JWT propagation, references and enriched details continue. |
| Alert → User | URL-backed client for a provider missing from the repository and Gateway | Still unresolved. No stub, fake users or security bypass. |
| Location, IoT and Event | No applicable outbound business Feign call. Event declares Feign support but only has a hello endpoint. | No additional business links. Event's informational Eureka keys now match actual service IDs. |
| IoT → RabbitMQ → Analytics | Durable `sensorQueue`, JSON delivery, logging-only consumer | Persistent versioned JSON, broker confirmation/return diagnostics, acknowledgement after a MongoDB receipt, two retries after the initial attempt, and confirmed republishing to `sensorQueue.dlq` on exhaustion. |

The three implemented Feign callers use the Eureka application name, a compatible Spring Cloud LoadBalancer starter, local DTOs, 2 s connect and 5 s read timeouts, and Feign's default no-retry behavior. They forward the authenticated caller's bearer only to their intended downstream client. Invalid or unreadable upstream responses are `502`, missing referenced resources are `404`, required dependencies that cannot be reached are `503`, and downstream `401`/`403` are preserved. Existing forecast duplicate handling still responds `409`. Alert enrichment can omit a city that has actually been deleted. Other Location failures surface as errors. No new machine privileges were added.

## API and data semantics

| Gateway endpoint | Access and purpose |
| --- | --- |
| `GET /api/analytics/stations` | Admin or user, list IoT stations. |
| `GET /api/analytics/stations/{id}` | Admin or user, read IoT station information. |
| `GET /api/analytics/stations/{id}/summary?from=…&to=…` | Admin or user, aggregate the station's InfluxDB history through IoT. Pass offset-bearing ISO-8601 instants, for example `2026-12-28T08:00:00Z`. The interval is `[from,to)` and must be positive and at most 31 days. |
| `GET /api/analytics/stations/{id}/ingestion` | Admin only, count distinct RabbitMQ measurements processed for the station and show the latest measurement timestamp. |
| `GET /api/forecasts/{id}/details` | Admin or user, return the existing forecast with its Location city data. The original forecast CRUD response stays available. |

The summary returns the measurement count, temperature average, minimum, maximum, average humidity, and timestamp-sorted temperature and humidity points. Temperature uses Celsius by default or Fahrenheit when set in the preferences for the authenticated JWT subject. Empty history returns count zero, null aggregates and an empty series. IoT defines `rainfall` only as a nonnegative reading, with no unit, interval coverage or cumulative-counter rule. `totalRainfall` is therefore null. A cumulative total cannot be inferred safely.

InfluxDB owns measurement payloads. MongoDB stores only processing receipts in `sensor_measurement_receipts`, keyed by station ID and normalized timestamp. That matches InfluxDB's point identity for the station. Legacy JSON and version 1 use the same identity. MongoDB's unique `_id` makes redeliveries and repeated writes to the same point idempotent. Receipt statistics are independent from the historical summary and are never added to its count. The existing queue retains its declaration arguments, so pending data stays compatible. Because MongoDB stores dates with millisecond precision, the timestamp embedded in the receipt ID retains the original nanoseconds when present.

The publisher writes InfluxDB first, then sends a persistent message through RabbitMQ's default exchange with routing key `sensorQueue`. Confirms and mandatory returns detect publication problems, but a database write and a broker publication are separate operations. Broker outages, process termination, or unavailable recovery routing can still lose an event. A historical summary can therefore include points absent from the ingestion count. This is idempotent processing, with no exactly-once delivery guarantee. The dead-letter queue is durable and retained for inspection. Review failed events before replaying them.

## Start and demonstrate

Use the existing ignored `.env.keycloak.local`. The [Keycloak integration guide](keycloak-integration.md) describes initial credential setup and Postman authentication.

```powershell
docker compose --env-file .env.keycloak.local config --quiet
docker compose --env-file .env.keycloak.local up -d --build --wait
docker compose --env-file .env.keycloak.local ps
python docker/keycloak/communication_smoke.py
```

The smoke test authenticates using the local academic grants, verifies the six OpenAPI schemas, exercises Forecast and Alert, and creates one explicitly named synthetic station with two distinct measurement timestamps. There is currently no station delete operation. The `--pause-analytics` option stops and restarts only Analytics. The optional `--dead-letter` test leaves a deliberately malformed event in `sensorQueue.dlq`; use it only on the local lab stack.

1. At `http://localhost:8761`, show `ANALYTICS-PREFERENCES-SERVICE`, `IOT-SENSOR-SERVICE`, `FORECAST-SERVICE`, and `LOCATION-SERVICE` registered in Eureka. Open the Gateway Swagger portal at `http://localhost:8080/swagger-ui.html` and use the Analytics schema.
2. In Postman, get an admin and a user token as described in the Keycloak guide. Create an IoT station via `POST /api/stations`, then read it through `GET /api/analytics/stations/{id}` at the Gateway. Request its summary with an explicit date range. This exercises Analytics → IoT through Feign. An unknown station returns `404`. A request without a token returns `401`.
3. For the workshop replay, run `python docker/keycloak/communication_smoke.py --pause-analytics`. Alternatively open `http://localhost:15672`, stop only Analytics with `docker compose --env-file .env.keycloak.local stop analytics-preferences-service`, and publish a measurement through `POST /api/stations/{id}/measurements` with an admin token. Verify **Ready** rises in `sensorQueue`. Restart Analytics with `docker compose --env-file .env.keycloak.local start analytics-preferences-service`, wait for it to register, and verify the queue drains. Read `/api/analytics/stations/{id}/ingestion` as admin to show the persisted receipt. Publishing the same station and timestamp twice must not create a second receipt.
4. At `http://localhost:4200`, sign in and open **Analyse météo**. Select the station and a range containing the test measurements. Show temperature and humidity charts, the measurement count, and the separate admin-only ingestion count. Change your own temperature unit under **Mes préférences** and refresh Analytics. A regular user can use the weather page and receives `403` when accessing ingestion diagnostics or another user's preferences.

To inspect just the demonstration station's MongoDB receipts, substitute its printed station ID:

```powershell
docker compose --env-file .env.keycloak.local exec -T mongodb mongosh skytrack_preferences --quiet --eval 'db.sensor_measurement_receipts.find({stationId:"YOUR-DEMO-STATION"}).sort({measuredAt:1}).toArray()'
```

## Boundaries and workshop adaptations

- The synchronous workshop's candidate and job examples are replaced by SkyTrack's station history and verified city references. Existing Spring Boot, Spring Cloud, Java and Angular versions are retained.
- RabbitMQ's workshop prints a notification. SkyTrack records a persistent and idempotent receipt in MongoDB while retaining the stop, publish and restart demonstration.
- A station has an ID and name, with no verified city reference or threshold model. Automatic weather alerts and extra queues for Alert were intentionally omitted. There is no basis for routing an abnormal station reading to a city or for classifying it reliably.
- The missing User Service still blocks recipient validation. Event still exposes only its existing hello endpoint. Legacy preference IDs require verified identity mapping and a separate migration. Multi-replica Round Robin and Random selection can be demonstrated separately on a disposable lab deployment.
