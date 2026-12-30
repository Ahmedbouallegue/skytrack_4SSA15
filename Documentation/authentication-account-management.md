# SkyTrack authentication and account management

## How sign-in and account actions work

Angular uses Keycloak Authorization Code with PKCE S256. Keycloak owns registration, email verification, recovery and credentials. SkyTrack uses the existing fixed callback URI and sends access tokens to same-origin API routes. The Gateway and User Service accept human roles only when the signed token contains `email_verified: true`. The Gateway's dedicated machine access to Location still works without an email.

Keycloak adds new accounts to `/skytrack-registered-users`, which grants the existing Analytics client role `user`. Native verification blocks completion of sign-in until the user proves control of the mailbox. Angular then initializes `GET /api/users/me`. User Service uses the validated Keycloak subject to retrieve or create the PostgreSQL profile. Role and ownership rules stay in effect, with the existing numeric profile ID and subject retained across logins and password changes. Preferences use the subject. [User Service integration](user-service-integration.md)

## Registration and verification

1. Open `http://localhost:4200`, choose **Se connecter avec Keycloak**, then **Register**. Supply a unique username and email and your first and last names.
2. Open `http://localhost:8025`. Find the verification email for the address used in the form, and follow its link in the browser session that started registration. If Keycloak asks for confirmation, continue there. Verification links expire after 30 minutes.
3. Set and confirm a password of at least 12 characters that differs from the username. Keycloak's email-first flow lets the mailbox owner set the initial password. Open **Mon profil** after you return to SkyTrack. Record the numeric ID, edit your own names, and try **Mes préférences**. [Keycloak registration documentation](https://www.keycloak.org/docs/latest/server_admin/)

Keycloak keeps each existing account's verification status. An unverified existing user must complete the same email challenge on their next sign-in. The Gateway denies protected requests from any human token without a verified email claim, including tokens issued before the update. A profile matching only the username or only the email returns HTTP 409. The legacy association requires verified email, an exact match on both fields and a single unlinked row. [Conflict resolution](user-registration.md#identity-conflicts)

## Password recovery

1. Sign out and choose **Forgot Password** on the Keycloak login page. Enter your username or email. Keycloak displays the same confirmation for a known or unknown account.
2. Open the reset email in Mailpit. Follow the link, enter and confirm a policy-compliant new password, then sign in with it.
3. Try the old password and the used link. Keycloak rejects both. To check expiration, request a separate link and leave it unopened for over five minutes before trying it.

The reset changes the Keycloak credential. The profile ID, preferences, existing roles and inactive status remain tied to the same subject. Recovery links grant temporary access to change credentials, so treat them as secrets.

## Authenticated password change

Open **Mon profil** and select **Changer le mot de passe**. SkyTrack starts the Keycloak `UPDATE_PASSWORD` application-initiated action with reauthentication. Enter the current password in Keycloak, then enter and confirm the new password. Keycloak returns to **Mon profil**. For an independent check, sign out, verify the old password fails, then sign in with the new password and confirm your profile and preferences.

## Administrator password reset

In `http://localhost:8089/admin/`, select the **skytrack** realm, find the account under **Users**, then open **Credentials → Reset password**. Verify the person's identity independently before resetting. Use a temporary password and deliver it securely so Keycloak forces a change at the next sign-in. Resetting a password does not change the verification flag. Account verification and business profile activation are separate administrator operations.

## Mailpit and external SMTP

The Compose stack runs 19 containers. Mailpit listens on `mailpit:1025` on the dedicated Docker mail network. Its inbox is published only at `127.0.0.1:8025`. The local sender is **SkyTrack** at `no-reply@skytrack.local`. Use Mailpit only on a trusted local development machine. Anyone who can open the inbox can read the captured action links. Captured mail is temporary and is lost if the container is replaced. [Mailpit Docker documentation](https://mailpit.axllent.org/docs/install/docker/)

For external SMTP, configure a trusted SMTP host, port and real sender in the deployment secret configuration. In the existing local configuration format these are `SKYTRACK_SMTP_HOST`, `SKYTRACK_SMTP_PORT` and `SKYTRACK_SMTP_FROM`. Configure `SKYTRACK_SMTP_STARTTLS=true` for STARTTLS, typically port 587, or `SKYTRACK_SMTP_SSL=true` for implicit TLS, typically port 465. Set `SKYTRACK_SMTP_AUTH=true` with `SKYTRACK_SMTP_USER` and `SKYTRACK_SMTP_PASSWORD` for authenticated SMTP. Use the deployment's HTTPS issuer, frontend origin and exact callback URLs so links point to the public Keycloak hostname. Apply changed settings through the realm Admin API or Admin Console. For existing realms updated through the local script, pass `--rotate-smtp-password --apply` when changing only the SMTP secret because the Admin API masks the stored value.

## Run after pulling

For a fresh installation, copy `.env.keycloak.example` to `.env.keycloak.local` once and fill the required credentials. Leave the Mailpit values for local testing. Keycloak configures the fresh realm during import.

```powershell
Copy-Item .env.keycloak.example .env.keycloak.local
# Fill the credentials in the ignored local file before starting.
docker compose --env-file .env.keycloak.local config --quiet
docker compose --env-file .env.keycloak.local up -d --build --wait
```

For an existing installation, keep the same ignored credential file and volumes. The new SMTP keys are optional for the local Mailpit defaults. Start Mailpit and Keycloak, rebuild only the affected application components, then apply the settings to the live realm. The update checks before it writes and keeps accounts, passwords, role mappings and application data in place.

```powershell
docker compose --env-file .env.keycloak.local up -d --wait mailpit keycloak
docker compose --env-file .env.keycloak.local up -d --no-deps --build --wait api-gateway user-service frontend
python -B docker/keycloak/update_realm.py
python -B docker/keycloak/update_realm.py --apply
docker compose --env-file .env.keycloak.local ps --format '{{.Service}} {{.State}} {{.Health}}'
curl.exe -fsS http://localhost:8025/readyz
```

After deployment, verify **9/9 en ligne** in Angular and sign in separately using the existing admin and regular demo accounts. With an independent regular account, go directly to `http://localhost:4200/admin/utilisateurs` and verify the redirect to the dashboard. For a new test identity, try duplicate registration and a weak password before exercising the workflows above.

## Automated browser and regression checks

Run from the repository root. The main Chrome smoke test exercises registration, verification, recovery, authenticated change, administrator reset, ownership, collisions and deactivation. The separate expiration run waits for a real reset link to expire in five minutes. The test generates synthetic accounts and leaves their captured mail available for review.

```powershell
$skytrackBrowserTools = Join-Path $env:TEMP 'skytrack-browser-tools'
npm --prefix $skytrackBrowserTools install playwright-core
$env:NODE_PATH = Join-Path $skytrackBrowserTools 'node_modules'
$env:SKYTRACK_CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
node docker/keycloak/registration_browser_smoke.cjs
node docker/keycloak/registration_browser_smoke.cjs --expiry-only
node docker/keycloak/user_browser_smoke.cjs
python -B docker/keycloak/user_service_smoke.py
python -B docker/keycloak/security_smoke.py
python -B docker/keycloak/communication_smoke.py
```
