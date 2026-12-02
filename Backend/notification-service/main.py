import os
from contextlib import asynccontextmanager

import py_eureka_client.eureka_client as eureka_client
import uvicorn
from fastapi import FastAPI

APP_NAME = "NOTIFICATION"
APP_VERSION = "1.0.0"
# Port read from an environment variable so several instances can run
PORT = int(os.getenv("PORT", "8084"))
HOST = os.getenv("HOST_NAME", "127.0.0.1")
EUREKA_SERVER = os.getenv("EUREKA_SERVER", "http://localhost:8761/eureka")
BASE_URL = f"http://{HOST}:{PORT}"


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Register in Eureka when FastAPI starts
    await eureka_client.init_async(
        eureka_server=EUREKA_SERVER,
        app_name=APP_NAME,
        instance_id=f"{HOST}:notification:{PORT}",
        instance_host=HOST,
        instance_port=PORT,
        health_check_url=f"{BASE_URL}/health",
        status_page_url=f"{BASE_URL}/info",
        home_page_url=f"{BASE_URL}/",
    )
    yield
    # Unregister from Eureka when the application stops
    await eureka_client.stop_async()


app = FastAPI(title="Notification service", version=APP_VERSION, lifespan=lifespan)


@app.get("/api/notifications/hello")
def hello():
    return {"message": f"Hello from Notification service (port {PORT})"}


@app.get("/health")
def health():
    return {"status": "UP"}


@app.get("/info")
def info():
    return {
        "app": {
            "name": "notification-service",
            "version": APP_VERSION,
            "description": "Microservice Notification (Python / FastAPI) enregistre dans Eureka",
        }
    }


if __name__ == "__main__":
    uvicorn.run(app, host="0.0.0.0", port=PORT)
