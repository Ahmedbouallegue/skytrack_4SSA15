# SkyTrack Keycloak local setup

For the current secured stack, follow the [Keycloak integration guide](keycloak-integration.md). This page records the infrastructure-only Phase 2.1 workflow.

Phase 2.1 adds a local OpenID Connect provider and a dedicated PostgreSQL database. The existing 14 services run with their original Compose configuration. Keycloak is opt-in through the `keycloak` profile, which activates automatically when you target the `keycloak` service.

## Start and check readiness

From the repository root in PowerShell, create the local environment file on first use. Keep the same values on subsequent starts.

```powershell
if (-not (Test-Path .env.keycloak.local)) {
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        Get-Content .env.keycloak.example | ForEach-Object {
            if ($_ -match '^[A-Z_]+=$') {
                $bytes = New-Object byte[] 32
                $generator.GetBytes($bytes)
                $_ + ([BitConverter]::ToString($bytes) -replace '-', '').ToLowerInvariant()
            } else {
                $_
            }
        } | Set-Content .env.keycloak.local -Encoding ASCII
    } finally {
        $generator.Dispose()
    }
}

docker compose --env-file .env.keycloak.local --profile keycloak config --quiet
docker compose --env-file .env.keycloak.local up -d --wait --wait-timeout 300 keycloak
docker compose --env-file .env.keycloak.local --profile keycloak ps keycloak keycloak-db
```

Both services should be `healthy`. Keycloak's readiness probe uses management port `9000` inside the container and checks database connectivity. To troubleshoot startup, run `docker compose --env-file .env.keycloak.local --profile keycloak logs --tail 100 keycloak keycloak-db`. To keep local credentials private, use `config --quiet` instead of printing the rendered configuration.

Check discovery and key access from the host and Docker network:

```powershell
$issuer = 'http://localhost:8089/realms/skytrack'
$discovery = Invoke-RestMethod "$issuer/.well-known/openid-configuration"
if ($discovery.issuer -cne $issuer) { throw "Unexpected issuer: $($discovery.issuer)" }
$discovery | Select-Object issuer, authorization_endpoint, token_endpoint, jwks_uri

docker compose exec -T api-gateway curl -fsS http://keycloak:8080/realms/skytrack/protocol/openid-connect/certs
```

The Docker container uses `http://keycloak:8080` to retrieve signing keys. A future JWT resource server must validate the canonical issuer `http://localhost:8089/realms/skytrack` even when it retrieves keys from the internal URL. No Spring or Angular authentication configuration is applied in this phase.

## Inspect the realm in the administration console

1. Open [the local administration console](http://localhost:8089/admin/). Sign in with `KEYCLOAK_ADMIN_USERNAME` and `KEYCLOAK_ADMIN_PASSWORD` from the local file. This bootstrap account belongs to the `master` realm.
2. Switch to `skytrack` and open **Clients**. Verify the following settings.

   | Client | Configuration |
   | --- | --- |
   | `api-gateway` | Client authentication and service accounts enabled. Standard flow and Direct Access Grants disabled. |
   | `analytics-preferences-service` | Client authentication and Direct Access Grants enabled. Standard flow and service accounts disabled. The **Roles** tab lists `admin` and `user`. |
   | `skytrack-web` | Public, Standard flow enabled, PKCE method `S256`. Valid redirect and post-logout redirect `http://localhost:4200/`. Web origin `http://localhost:4200`. |

3. Under **Users**, open **Role mapping** for `skytrack-admin` and `skytrack-user`. The `analytics-preferences-service` client assigns them `admin` and `user` respectively. The application admin role grants no authority over the Keycloak administration console.

## Test OAuth flows in Postman

Use the token endpoint from discovery, `http://localhost:8089/realms/skytrack/protocol/openid-connect/token`. Keep token and credential values in local Postman variables with sharing disabled.

1. **Gateway workshop.** Send `POST` with Basic Auth username `api-gateway` and the password from `SKYTRACK_GATEWAY_CLIENT_SECRET`. Set **Body → x-www-form-urlencoded** to `grant_type=client_credentials`. Expect HTTP `200`, a bearer access token, and `iss` equal to the canonical issuer.
2. **Microservice workshop.** Send `POST` to the same endpoint with Basic Auth username `analytics-preferences-service` and `SKYTRACK_ANALYTICS_CLIENT_SECRET` as the password. Set the form body to `grant_type=password`, `username=skytrack-admin`, and `password` from `SKYTRACK_DEMO_ADMIN_PASSWORD`. Repeat with `skytrack-user` and `SKYTRACK_DEMO_USER_PASSWORD`. Inspect the access token payload locally. `resource_access.analytics-preferences-service.roles` should contain the corresponding `admin` or `user` role. This grant exists for the local workshop only.
3. **Angular client.** Verify its redirect, origin and PKCE settings in the console. The exact registered callback is the Angular root. A future Angular implementation must use that callback or explicitly register a new exact path. There is no application login flow in Phase 2.1.

Startup imports `skytrack-realm.json` into a new database and skips the import if `skytrack` already exists. Editing the realm JSON or local env file later does not rotate existing secrets or passwords. Make credential changes through Keycloak or PostgreSQL administration as appropriate, and update the local file to match. Keep the database volume when reusing the setup.
