# SkyTrack user registration

## Registration and profile creation

From Angular, **Se connecter avec Keycloak** starts Authorization Code with PKCE S256. Keycloak's **Register** link opens its native form for username, email, first name and last name. The user verifies their email and then sets and confirms a password before completing sign-in. Keycloak enforces unique usernames and emails and a password of at least 12 characters that differs from the username. The identity fields use the same maximum lengths as User Service.

New accounts join the Keycloak default group `/skytrack-registered-users`, which grants the existing `analytics-preferences-service` client role `user`. The access token carries it in `resource_access.analytics-preferences-service.roles`. Angular, the Gateway and the business services use this claim for authorization. Administration requires the separate `admin` role. Existing accounts keep their memberships and role mappings.

After authentication, Angular calls `GET /api/users/me` when it opens the signed-in layout. User Service validates the token's signature, issuer, expiration and `skytrack-api` audience and uses the validated `sub` as the profile identity. It returns the existing active profile or creates a PostgreSQL row with a numeric SkyTrack ID, the subject, identity fields from Keycloak and timestamps. Unique indexes protect the subject and the normalized username and email. Concurrent initialization requests for the same subject return the winning profile. `PUT /api/users/me` allows the account holder to edit their business first and last names.

**Mon profil** shows the profile or gives the user a chance to retry when initialization fails. **Mes préférences** continues to address preferences by the Keycloak subject. An inactive profile stays associated with its subject and returns HTTP 403 on personal profile requests. Deactivation applies to the business profile and Alert recipient selection. To suspend sign-in itself, an administrator disables the Keycloak account and revokes its sessions.

## Identity conflicts

User Service rejects unverified human tokens. It returns HTTP 409 when a verified identity's username or email matches an existing row for a different subject, or when only one field matches an unlinked profile. The legacy association path requires a verified email in the validated token and an exact match on both normalized fields of a single unlinked profile. An existing subject binding always takes precedence.

For a reported conflict, use **Utilisateurs** to find the existing profile and record its numeric ID and linked status. Find the new account in the **skytrack** realm and check its Keycloak user ID. Establish ownership through an independent trusted record or an in-person check. A matching field or a screenshot from the registrant is insufficient.

- For two different people, preserve the existing profile and its ID. Have the registrant use their own distinct username and email in Keycloak. Ask them to sign out and back in to refresh the token.
- For the same person with an unlinked reservation, an authorized database administrator can reconcile the profile after independently verifying ownership. Within a transaction, lock the existing row by numeric ID with `SELECT ... FOR UPDATE`, recheck that its subject is null and that both stored identity fields match the verified Keycloak account, and update only `KeycloakSubject` and `UpdatedAt`. Take the subject from the trusted Keycloak Admin Console, use bound SQL parameters, and commit only if exactly one unlinked row was updated and the unique constraints pass. Keep the numeric ID and active status, record the reconciliation, and ask the user to sign in again.
- For a profile already linked to a different subject, retain the binding and escalate the case to the realm and database administrators for an ownership review.

## Fresh installation

From the repository root, fill in the local values in the ignored `.env.keycloak.local` file before launching Compose. Keep those credentials when restarting the same volumes. Startup import configures registration, profile validation, password policy and the default group when the realm is absent.

```powershell
Copy-Item .env.keycloak.example .env.keycloak.local
# Fill in the ignored .env.keycloak.local file before proceeding.
docker compose --env-file .env.keycloak.local config --quiet
docker compose --env-file .env.keycloak.local up -d --build --wait
```

## Update an existing installation after pulling

Keep the existing credential file and PostgreSQL volumes. Start Keycloak if it is stopped. The first script run previews the changes. Applying the update edits realm settings, profile validation, the default group and any out-of-date audience mappers through the Keycloak Admin API. Re-running it leaves an up-to-date realm alone. Keycloak can apply the settings while it is running.

```powershell
docker compose --env-file .env.keycloak.local up -d --wait mailpit keycloak
python -B docker/keycloak/update_realm.py
docker compose --env-file .env.keycloak.local up -d --no-deps --build --wait api-gateway user-service frontend
python -B docker/keycloak/update_realm.py --apply
python -B docker/keycloak/update_realm.py
docker compose --env-file .env.keycloak.local ps --format '{{.Service}} {{.State}} {{.Health}}'
curl.exe -fsS -H 'Accept: application/json' http://localhost:8761/eureka/apps
```

## Manual checks

1. Open `http://localhost:4200` in a private window. Click **Se connecter avec Keycloak**, then **Register**. Enter a unique username and email and your first and last names. Open `http://localhost:8025`, follow the verification link for your test account, and then set and confirm a password of at least 12 characters. [Account management guide](authentication-account-management.md)
2. Open **Mon profil** and record the numeric SkyTrack ID. Change the given name, save, and reload to confirm it persists. Open **Mes préférences**, change the temperature unit, and save.
3. Visit `http://localhost:4200/admin/utilisateurs` as the new user. Angular should redirect to the dashboard. Sign out using **Déconnexion**, then sign back in and verify the same profile ID.
4. In another private session, register the same username with a different email and then the same email with a different username. Keycloak should reject both. Try an invalid email, a short password and a mismatched confirmation.
5. Sign in with the existing demo administrator, verify **9/9 en ligne**, and find the new account under **Utilisateurs**. Deactivate the test profile and sign in again as that user. **Mon profil** should report that access is refused. Confirm the original profile is inactive in the directory. Sign in separately with the existing regular demo account to verify its access.

## Repeatable smoke tests

Run these commands from the repository root. The browser tests require Google Chrome. The registration smoke creates recognizable `registration-smoke-*` accounts and records. It deactivates the test profiles and retains the records. The optional argument briefly restarts User Service.

```powershell
$skytrackBrowserTools = Join-Path $env:TEMP 'skytrack-browser-tools'
npm --prefix $skytrackBrowserTools install playwright-core
$env:NODE_PATH = Join-Path $skytrackBrowserTools 'node_modules'
$env:SKYTRACK_CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
node docker/keycloak/registration_browser_smoke.cjs --restart-user-service
node docker/keycloak/user_browser_smoke.cjs
python -B docker/keycloak/user_service_smoke.py
python -B docker/keycloak/security_smoke.py
python -B docker/keycloak/communication_smoke.py
```
