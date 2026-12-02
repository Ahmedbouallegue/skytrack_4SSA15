# Meeting service (Node.js / Express)

Client Eureka écrit en Node.js avec `eureka-js-client`. Enregistré sous le nom **MEETING**.

| Endpoint | Réponse |
|---|---|
| `GET /api/meetings/hello` | message de test |
| `GET /health` | `{"status": "UP"}` (code 200), déclaré dans Eureka (`healthCheckUrl`) |
| `GET /info` | nom et version lus dans `package.json`, déclaré dans Eureka (`statusPageUrl`) |

## Lancement

```bash
npm install
PORT=8083 npm start
PORT=8093 npm start   # deuxième instance
```

PowerShell : `$env:PORT=8093; npm start`.

| Variable | Défaut |
|---|---|
| `PORT` | `8083` |
| `HOST_NAME` | `localhost` |
| `EUREKA_HOST` / `EUREKA_PORT` | `localhost` / `8761` |
