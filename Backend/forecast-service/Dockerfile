FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /app/target/forecast-service-*.jar app.jar

ENV SPRING_DATA_MONGODB_URI=mongodb://mongodb:27017/forecast_db?serverSelectionTimeoutMS=2000

ENV SPRING_APPLICATION_JSON='{"eureka":{"client":{"service-url":{"defaultZone":"http://eureka:8761/eureka/"}}}}'

EXPOSE 8082

ENTRYPOINT ["java", "-jar", "app.jar"]