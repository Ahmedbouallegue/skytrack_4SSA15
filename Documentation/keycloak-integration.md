# SkyTrack Keycloak integration

The Angular browser client uses Keycloak Authorization Code with PKCE S256. It sends bearer tokens only to same-origin `/api` paths. Nginx proxies those requests to the Spring Cloud Gateway, which validates JWTs and forwards the original bearer header on its existing Eureka routes. The six servlet services independently validate the token and enforce method permissions. Eureka registration, RabbitMQ broker authorization, and database connections use their existing protocols and credentials.

## Start the secured stack

Generate and retain `.env.keycloak.local` with the [Phase 2.1 credential steps](keycloak-phase-2.1.md#start-and-check-readiness). If the SkyTrack realm already exists, start Keycloak first if necessary and apply the audience update before starting the secured apps. Startup import skips existing realms, so updating the JSON alone will not add the audience to an existing realm.

```powershell
docker compose --env-file .env.keycloak.local up -d --wait keycloak
python docker/keycloak/update_realm.py
python docker/keycloak/update_realm.py --apply
docker compose --env-file .env.keycloak.local config --quiet
docker compose --env-file .env.keycloak.local up -d --build --wait
```

The last line is the standard full launch command. On a new database, the startup import already contains the mappers and the update is unnecessary. The script only reads the three existing clients, then creates or updates their named audience mappers. It preserves user records, role assignments, credentials, sessions, and other mappers. Keep the current credential file when reusing the existing PostgreSQL volume. If a full build is unnecessary, target the seven Java application services and `frontend` with `--no-deps` to leave the running infrastructure in place.

Open Angular at `http://localhost:4200`, the Gateway and its Swagger UI at `http://localhost:8080`, and the Keycloak Admin Console at `http://localhost:8089/admin/`. Sign in to the latter with the local bootstrap administrator credentials and select the `skytrack` realm. The six business service ports are Docker-only in the standard stack. The gateway and frontend host bindings are loopback-only. Keycloak management port `9000` is container-only.

## Realm and JWT validation

| Setting | Value |
| --- | --- |
| Canonical issuer | `http://localhost:8089/realms/skytrack` |
| Native JWKS | `http://localhost:8089/realms/skytrack/protocol/openid-connect/certs` |
| Docker JWKS | `http://keycloak:8080/realms/skytrack/protocol/openid-connect/certs` |
| Required access-token audience | `skytrack-api` |
| Human role claim | `resource_access.analytics-preferences-service.roles` |

The resource servers validate the signature, issuer, time constraints and audience using Spring Security. Use `SKYTRACK_ISSUER_URI` and `SKYTRACK_JWK_SET_URI` only to adapt a deployment's endpoints. They must describe the same trusted issuer. Missing or invalid credentials return `401`. A valid identity outside the permitted role or scope receives `403`. No security bypass is configured when Keycloak is unavailable. Previously cached public keys can still validate unexpired tokens with known signing keys while Keycloak is unreachable.

The Gateway probes registered instances before choosing an address, which filters stale Eureka entries after a roll. Alert retains Random selection and the other services retain the default Round Robin strategy. Header observation logging is disabled because bearer tokens are credentials.

The `api-gateway` client retains Client Credentials and has only the Location read scope assigned by the application to its verified `azp`. Human roles are accepted from `skytrack-web` and `analytics-preferences-service`. Analytics Direct Access Grants are enabled for the local academic workshop. The Angular client has no secret. It uses an exact callback and logout URI at the Angular root. On refresh, the adapter can restore the Keycloak session through SSO. Access and refresh tokens are stored in memory. Angular refreshes an access token before API calls and shows a sign-in prompt on `401` and a forbidden message on `403`.

## Endpoint authorization

| Endpoint | Anonymous | User | Admin | Gateway machine |
| --- | --- | --- | --- | --- |
| Gateway's eight `/health/*` routes, service `/actuator/health` | Read status | Read status | Read with details where configured | Read status |
| Swagger portal and configured OpenAPI schemas | Read | Read | Read | Read |
| Other exposed Actuator endpoints | Denied | Denied | Allowed where exposed, Gateway route inspection is read-only | Denied |
| `GET /api/cities/**`, `/api/regions/**` | Denied | Allowed | Allowed | Allowed |
| `GET /api/forecasts/**`, `/api/stations/**`, `/api/events/**` | Denied | Allowed for implemented endpoints | Allowed | Denied |
| `GET /api/alerts` and `GET /api/alerts/{id}` | Denied | Allowed | Allowed | Denied |
| Alert details, alert recipient operations, `/api/notifications/**` | Denied | Denied | Allowed | Denied |
| `GET`, `POST`, `PUT`, `DELETE /api/preferences/me` | Denied | JWT subject only | JWT subject only | Denied |
| Administrative `/api/preferences` and `/api/preferences/{userId}` | Denied | Denied | Allowed | Denied |
| Other business writes | Denied | Denied | Allowed where implemented | Denied |

Existing preference records remain unchanged. Records already keyed by the Keycloak subject are visible under `/me`. Legacy records keyed by a numeric ID, username, or another identifier remain available to admins. To migrate them, verify an authoritative legacy-ID-to-Keycloak-subject mapping, check for existing subject records and duplicates, and reconcile conflicts before applying an explicitly approved migration. Never infer account ownership from a username or from a request body.

The existing service relies on the MongoDB unique index for concurrent user-ID creation. Verify and, after resolving historical duplicates, provision that index on long-lived installations as part of a data migration.

Alert's Location Feign client propagates the validated caller bearer token. No token is delegated to Alert's unimplemented User Service dependency. Alert CRUD without recipients remains available. Recipient validation and dispatch still require that User Service and are intentionally unavailable; Event still exposes only its implemented hello endpoint. RabbitMQ continues using its broker identity, with no JWT on AMQP messages.

## Academic demonstration

1. Open Angular in a private browsing session and click **Se connecter avec Keycloak**. Sign in with `skytrack-user`. Verify the username, read-only feature pages, and **Mes préférences**. Verify that opening `/admin/preferences` returns to the dashboard. Inspect request status and header presence for a local `/api/` request in DevTools without copying the token. Sign out, verify that protected navigation returns to sign-in, then repeat with `skytrack-admin` and demonstrate CRUD on a test region. Refresh the page while signed in to exercise SSO restoration.
2. In Postman, use `http://localhost:8089/realms/skytrack/protocol/openid-connect/token`. Test `grant_type=client_credentials` with Basic Auth `api-gateway` and its local secret. Use the resulting token on `GET http://localhost:8080/api/cities`, then verify `403` for `/api/preferences`.
3. To demonstrate the microservice workshop, use Basic Auth for `analytics-preferences-service`, with a form body providing `grant_type=password`, `username`, and `password`. Do this for each demo account. Inspect `iss`, `aud`, and the Analytics role claim locally. A user can call `/api/preferences/me` through the Gateway, while `/api/preferences` and any other user's preference ID return `403`. The admin can manage the collection. Verify `401` with no bearer or with a malformed bearer. Use **Authorize** in Gateway Swagger to test its API operations with an appropriate token.
4. Run `python docker/keycloak/security_smoke.py` for a repeatable API check. It exercises the six direct Docker endpoints, the Nginx and Gateway routes, ownership, scope, admin CRUD, and Alert-to-Location Feign. Add `--rabbit` to verify that Analytics consumes a synthetic IoT measurement. The synthetic station and its measurement remain because IoT has no station delete route. Use `docker compose --env-file .env.keycloak.local ps` to check service readiness.

The workshop uses example names and servlet security for one service. SkyTrack uses the required reactive security chain at the Gateway, servlet resource servers on all six services, independent audience validation, public status-only health, and an explicit preference ownership endpoint. The public Swagger schemas remain available, while using business endpoints from Swagger requires a bearer token.

## Troubleshooting

- `401` with a token issued before the audience update requires a fresh token. Check the exact issuer, audience, token expiry and the internal `/certs` endpoint. Avoid publishing bearer values or full rendered Compose output.
- `403` means the caller lacks the required role or machine scope. For Angular, use the realm's **Client roles** assignment on `analytics-preferences-service` and sign in again. Check the callback origin includes the explicit trailing slash for the redirect URI.
- `503` from a Gateway route can indicate no healthy instance has registered in Eureka. Wait for registration, check `/health/eureka` and service health, then retry. Alert recipient operations can also return an unavailable dependency response because User Service is absent.
- Keycloak's local HTTP mode and Analytics password grant are for the academic environment. A shared deployment needs HTTPS, a deployment-specific issuer and browser origins, secret management, and removal of the workshop grant.
