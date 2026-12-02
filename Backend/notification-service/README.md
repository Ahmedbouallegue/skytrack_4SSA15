# Notification service (Python / FastAPI)

Client Eureka écrit en Python avec `py-eureka-client`. Enregistré sous le nom **NOTIFICATION** au démarrage de FastAPI (événement `lifespan`) et désenregistré à l'arrêt.

| Endpoint | Réponse |
|---|---|
| `GET /api/notifications/hello` | message de test |
| `GET /health` | `{"status": "UP"}`, déclaré dans Eureka (`health_check_url`) |
| `GET /info` | nom et version, déclaré dans Eureka (`status_page_url`) |

## Lancement

```bash
python -m venv .venv
.venv/Scripts/pip install -r requirements.txt     # Linux/macOS : .venv/bin/pip
PORT=8084 .venv/Scripts/python main.py
PORT=8094 .venv/Scripts/python main.py            # deuxième instance
```

PowerShell : `$env:PORT=8094; .venv\Scripts\python main.py`.

| Variable | Défaut |
|---|---|
| `PORT` | `8084` |
| `HOST_NAME` | `127.0.0.1` |
| `EUREKA_SERVER` | `http://localhost:8761/eureka` |

Vérifier l'enregistrement : `GET http://localhost:8761/eureka/apps/NOTIFICATION` (contient `healthCheckUrl` et `statusPageUrl`).
