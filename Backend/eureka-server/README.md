# Eureka Server

Serveur de découverte (registre des services) de SkyTrack. Spring Boot 3.5 + Spring Cloud Netflix Eureka (2025.0), Java 17. Port **8761**.

- `@EnableEurekaServer` sur [`EurekaApplication`](src/main/java/com/skytrack/eureka/EurekaApplication.java)
- Le serveur ne s'enregistre pas lui-même (`register-with-eureka=false`, `fetch-registry=false`)

## Lancement

À démarrer **avant** les autres microservices :

```bash
./mvnw spring-boot:run        # Windows PowerShell : .\mvnw.cmd spring-boot:run
```

Dashboard : http://localhost:8761 · Registre (REST) : http://localhost:8761/eureka/apps
