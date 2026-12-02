# ---- Étape 1 : build Maven ----
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
# Dépendances d'abord (mise en cache de la couche tant que le pom ne change pas)
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# ---- Étape 2 : image d'exécution ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/forecast-service-*.jar app.jar

# Valeurs par défaut pour Docker (surchargeables dans docker-compose)
ENV SPRING_DATA_MONGODB_URI=mongodb://mongo:27017/forecast_db?serverSelectionTimeoutMS=2000 \
    EUREKA_CLIENT_SERVICEURL_DEFAULTZONE=http://eureka-server:8761/eureka/

EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
