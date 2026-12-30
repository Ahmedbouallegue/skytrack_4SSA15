# SkyTrack User Service

The ESPRIT SkyTrack stack runs seven business services. The User Service is an ASP.NET Core 10 API that owns user profiles and allocates the numeric IDs used by the Java Alert service. It uses EF Core and a dedicated PostgreSQL 16 database.

## Architecture

```mermaid
flowchart LR
    Browser["Angular :4200"] --> Gateway["API Gateway :8080"]
    Browser --> Keycloak["Keycloak :8089"]
    Gateway --> User["ASP.NET Core User Service"]
    Gateway --> Alert["Spring Boot Alert Service"]
    Alert -->|"Feign with caller JWT"| User
    Alert -->|"Existing city validation"| Location["Location Service"]
    User -->|"Private database network"| Db[("skytrack_users · PostgreSQL")]
    User -->|"Signing keys via internal JWKS"| Keycloak
    User -->|"Register, renew, deregister"| Eureka["Eureka"]
    Eureka -.->|"Service discovery"| Gateway
    Eureka -.->|"Service discovery"| Alert
```

| Layer | Responsibility |
| --- | --- |
| `Controllers/UsersController.cs` | REST endpoints, policies and responses |
| `Services/ProfileService.cs` | Profile lifecycle, ownership and identity association |
| `Dtos/UserDtos.cs` | HTTP contracts and request validation |
| `Entities/UserProfile.cs` | Persistent business profile |
| `Data/UsersDbContext.cs` and `Data/Migrations/` | EF Core mapping, unique indexes and schema |
| `Security/KeycloakAuthentication.cs` | JWT bearer validation and application role mapping |
| `Discovery/EurekaRegistration.cs` | Eureka registration and renewal |
| `Errors/ProfileErrors.cs` | Problem Details for application and database conflicts |

EF Core uses the scoped DbContext as the data-access abstraction. The migration runs before the HTTP listener accepts requests. The database lives in the `user-db-data` named volume. Both new containers have private ports, and the database is reachable only on `user-db-network`.

### Data model

| Field | PostgreSQL representation and rule |
| --- | --- |
| `Id` | `bigint` identity primary key, compatible with Java `Long` |
| `KeycloakSubject` | Nullable unique `varchar(255)`; populated once from a trusted token |
| `Username`, `Email` | Required `varchar(100)` and `varchar(254)` |
| `NormalizedUsername`, `NormalizedEmail` | Uppercase values, each protected by a unique index |
| `FirstName`, `LastName` | Required `varchar(100)` |
| `Active` | Required Boolean |
| `CreatedAt`, `UpdatedAt` | UTC `timestamp with time zone` |
| `xmin` | PostgreSQL row version used for concurrent changes |

Keycloak remains authoritative for credentials and roles. The README's original local role relation is replaced by the existing Analytics-client role mapping. The user database stores no credentials or role table. Existing numeric preference IDs have no verified subject mapping and were not migrated.

### Keycloak and profile association

- Canonical issuer is `http://localhost:8089/realms/skytrack`. Containers retrieve signing keys from `http://keycloak:8080/realms/skytrack/protocol/openid-connect/certs`.
- The Gateway and User Service independently authenticate requests. The User Service validates the RS256 signature, issuer, `skytrack-api` audience, and expiration. IdentityModel caches and refreshes the Keycloak signing keys.
- Human permissions require `email_verified: true` and use `resource_access.analytics-preferences-service.roles` from the `skytrack-web` or `analytics-preferences-service` client. The Gateway's machine identity has no user-profile permission.
- The signed-in Angular layout calls `GET /api/users/me`. It retrieves the profile by subject or initializes one from Keycloak token claims if both normalized identity fields are available. An existing pending profile can be associated through the legacy path only when the token contains a verified email and both normalized fields match the same unlinked row. Unverified collisions return HTTP 409. See the [registration guide](user-registration.md).
- The validated `sub` permanently binds the profile. Request bodies cannot supply a subject or transfer ownership. A user can change their own names. Deactivation blocks personal profile access and Alert recipient selection. It does not revoke the Keycloak session or access to other services.
- If Keycloak changes a linked account's username or email, the association remains based on `sub`. Updating stored identity fields after such a change requires a separate, verified reconciliation procedure.

### REST API

| Method and path | Permission | Result |
| --- | --- | --- |
| `GET /api/users` | Admin | 200 with profiles, including inactive profiles |
| `GET /api/users/{id}` | Admin | 200 with one profile, or 404 |
| `POST /api/users` | Admin | 201 with an unlinked profile and Location header |
| `PUT /api/users/{id}` | Admin | 200 with updated profile. Use `active: true` to reactivate |
| `DELETE /api/users/{id}` | Admin | 204 after soft deactivation, or 404 |
| `DELETE /api/users/{id}/permanent` | Admin | 204 after permanent cleanup, 404 for a missing profile, 409 for a protected administrator, 502 for a rejected dependency request, or 503 for an unavailable dependency |

Permanent deletion checks the linked account by Keycloak subject. A confirmed account-level 404 allows orphan cleanup. Existing accounts must pass the administrator check, and administrators cannot delete their own profile. The User Service removes the profile's notification records by numeric profile ID and its preferences by Keycloak subject. It keeps the profile inactive until cleanup succeeds so an administrator can retry a partial failure.

Provision the confidential client and its Admin API audience with `python docker/keycloak/update_realm.py --user-service-only --apply`. The command uses `SKYTRACK_USER_SERVICE_CLIENT_SECRET` and updates only the User Service client and service account. Run `python docker/keycloak/user_service_smoke.py --deletion-only` against the running stack to check deletion with disposable accounts.
| `GET /api/users/me` | Admin or user | 200 for an active profile, including on initial provisioning. 403 when inactive or required identity claims are invalid, 409 for an identity conflict, or 404 when a legacy verified account needs to supply names |
| `PUT /api/users/me` | Admin or user | 200 after linking, creating or updating an owned profile |
| `GET /health/users` | Public | Gateway routes to database-backed `/actuator/health` |
| `GET /user-service/v3/api-docs` | Public | User Service OpenAPI document through the Gateway |

Missing or invalid bearer credentials return 401. Insufficient permissions return 403. Invalid input returns 400. Duplicate identity or concurrent profile changes return 409. The admin write payload uses `username`, `email`, `firstName`, `lastName`, and `active`. The personal write payload uses only `firstName` and `lastName`.

### Eureka and Alert

User Service registers in Eureka as `USER-SERVICE` under the Docker DNS name `user-service`. It renews the lease every 30 seconds and re-registers when Eureka reports the lease missing. Graceful shutdown deregisters the instance. The Gateway routes business, health and OpenAPI requests through `lb://user-service`.

```mermaid
sequenceDiagram
    actor Admin
    participant Gateway
    participant Alert
    participant Location
    participant User as User Service
    participant Db as User PostgreSQL
    Admin->>Gateway: POST /api/alerts with recipient IDs and JWT
    Gateway->>Alert: Forward JWT
    Alert->>Location: Validate city with caller JWT
    loop Each distinct recipient
        Alert->>User: GET /api/users/{id} via Eureka and Feign
        User->>Db: Look up numeric profile ID
        Db-->>User: Profile or missing row
        User-->>Alert: Active status or HTTP error
    end
    alt All recipients valid
        Alert->>Alert: Save alert and in-app notification records
        Alert-->>Admin: 201 through Gateway
    else Validation failed
        Alert-->>Admin: Error through Gateway, before any insert
    end
```

Alert uses 2-second connect and 5-second read timeouts. A missing user returns 404, an inactive user returns 409, a malformed dependency response returns 502, and dependency unavailability returns 503. Remote 401 and 403 are propagated. Alert writes notification records locally. Recipient validation and MongoDB writes are separate operations, so this change does not provide a distributed transaction for persistence failures or concurrent deactivation.

## Start and verify locally

Keep the existing ignored `.env.keycloak.local` file. On the first User Service setup, add a generated `USER_DB_PASSWORD` to that file. `.env.keycloak.example` lists the variable. Keep the same password for the life of the initialized PostgreSQL volume. Edit the ignored file directly to avoid placing credentials in shell history.

```powershell
docker compose --env-file .env.keycloak.local config --quiet
docker compose --env-file .env.keycloak.local up -d --build --wait
docker compose --env-file .env.keycloak.local ps --format '{{.Service}} {{.State}} {{.Health}}'
curl.exe -fsS http://localhost:8080/health/users
curl.exe -fsS -H 'Accept: application/json' http://localhost:8761/eureka/apps/USER-SERVICE
```

Angular is at [localhost:4200](http://localhost:4200). Its dashboard lists nine backend components. The Gateway's seven OpenAPI documents are available through [Swagger UI](http://localhost:8080/swagger-ui.html).

```powershell
python -u docker/keycloak/user_service_smoke.py
python -u docker/keycloak/user_service_smoke.py --restart-user-service
python -u docker/keycloak/security_smoke.py
python -u docker/keycloak/communication_smoke.py
dotnet build Backend/user-service/UserService.csproj
mvn -f Backend/alert-notification-service/pom.xml test
mvn -f Backend/api-gateway/pom.xml test
npm --prefix Frontend/skytrack-web test -- --watch=false
```

The optional restart check briefly stops User Service. It checks Eureka removal, Alert's 503 response, rediscovery and the original numeric profile ID after restart. The script leaves recognizable synthetic rows and deactivates its pending profiles. It preserves pre-existing profiles and keeps all volumes in place.

After the API smoke test has linked the two demo accounts, the optional browser check uses installed Chrome and Playwright Core. From the repository root on Windows:

```powershell
$skytrackBrowserTools = Join-Path $env:TEMP 'skytrack-browser-tools'
npm --prefix $skytrackBrowserTools install playwright-core
$env:NODE_PATH = Join-Path $skytrackBrowserTools 'node_modules'
$env:SKYTRACK_CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
node docker/keycloak/user_browser_smoke.cjs
```

### Postman walkthrough

1. Set `gateway` to `http://localhost:8080`. Request an access token from `http://localhost:8089/realms/skytrack/protocol/openid-connect/token` using Basic Authorization with the confidential Analytics client ID and its local secret. Use form fields `grant_type=password`, `username`, and `password` with each demo account. Keep secrets and tokens in local Postman values. This grant is for the existing academic demo. Angular uses Authorization Code with PKCE.
2. Send `GET {{gateway}}/api/users` without a token and then with the regular token. Expect 401 and 403 respectively. Send it with the admin token and expect 200.
3. As a demo account, `GET /api/users/me` and record the numeric ID. Both demo accounts should receive their own ID. A legacy verified account missing its name claims can supply its first and last names with `PUT /api/users/me`.
4. As admin, create a synthetic pending profile. Retrieve it by ID, edit the names, and submit another profile with the same email in a different case. Expect 409 on the duplicate. Deactivate the original using DELETE and verify its `active` value is false. Set it to true using PUT to demonstrate reactivation.
5. As admin, send `POST /api/alerts` with a valid city ID, `type`, `severity`, and `userIds` containing an active profile ID. Inspect `GET /api/alerts/{id}/notifications`. Repeat with an inactive ID and an unknown ID. Expect 409 and 404 respectively, with neither failed alert persisted.

### Individual academic demonstration

1. Show the nineteen containers, the private PostgreSQL volume, and the nine dashboard indicators.
2. Open Eureka and Swagger. Show the registered service, its lease renewal and the User Service schema.
3. Sign into Angular as a regular user and open **Mon profil**. Show the profile ID, edit the names and reload. Try opening `/admin/utilisateurs` directly to demonstrate the route guard.
4. Sign in as admin. Open **Utilisateurs**, search for the demo profile, and demonstrate pending-profile creation, detail editing, deactivation and reactivation.
5. Use Postman to demonstrate the cross-language Alert recipient lookup and rejection of an invalid recipient. Use the optional restart test to show the 503 response and recovery.

## Files in this integration

| Directory | Created or modified files |
| --- | --- |
| Repository root | `.env.keycloak.example`, `.gitignore`, `docker-compose.yml` |
| `Backend/user-service/` | `.dockerignore`, `Dockerfile`, `UserService.csproj`, `Program.cs`, `appsettings.json` |
| `Backend/user-service/` | `Controllers/UsersController.cs`, `Data/UsersDbContext.cs`, `Data/UsersDbContextFactory.cs`, `Discovery/EurekaRegistration.cs`, `Dtos/UserDtos.cs`, `Entities/UserProfile.cs`, `Errors/ProfileErrors.cs`, `Security/KeycloakAuthentication.cs`, `Services/ProfileService.cs` |
| `Backend/user-service/Data/Migrations/` | `20261229185248_InitialUserProfiles.cs`, `20261229185248_InitialUserProfiles.Designer.cs`, `UsersDbContextModelSnapshot.cs` |
| `Backend/api-gateway/` | `src/main/resources/application.properties`, `src/main/java/com/skytrack/apigateway/security/GatewaySecurityConfig.java` |
| `Backend/alert-notification-service/` | `README.md`, `docker-compose.yml`, `src/main/resources/application.properties` |
| Alert Java source under `com/skytrack/alertnotification/` | `client/LocationBearer.java`, `client/UserClient.java`, `client/UserDto.java`, `service/AlertService.java`, `service/NotificationService.java`, `service/RemoteReferenceService.java` |
| Alert Java tests under `com/skytrack/alertnotification/` | `service/AlertServiceTest.java`, `service/UserReferenceTest.java` |
| `Frontend/skytrack-web/src/app/` | `app.routes.ts`, `layouts/admin-layout/admin-layout.ts`, `layouts/admin-layout/admin-dashboard.page.ts` |
| `Frontend/skytrack-web/src/app/features/users/` | `my-profile.page.ts`, `user-api.service.ts`, `users.page.ts`, `users.page.spec.ts` |
| `docker/keycloak/` and `Documentation/` | `user_service_smoke.py`, `user_browser_smoke.cjs`, `user-service-integration.md` |

The ignored `.env.keycloak.local` was updated locally with a generated User database password.
