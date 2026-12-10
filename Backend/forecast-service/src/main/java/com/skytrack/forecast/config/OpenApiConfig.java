package com.skytrack.forecast.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;

/**
 * Métadonnées OpenAPI.
 * Le serveur relatif "/" fait passer les appels « Try it out » par l'hôte qui affiche Swagger :
 * le service lui-même (:8082) ou l'API Gateway (:8090) dans le portail unifié.
 * Bouton « Authorize » : coller un access token Keycloak (realm SkyTrack, client forecast-service).
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "SkyTrack — Forecast Service", version = "1.0.0",
                description = "Prévisions météo par ville (MongoDB, collection forecasts)"),
        servers = @Server(url = "/", description = "Hôte courant (service ou API Gateway)"),
        security = @SecurityRequirement(name = "keycloak"))
@SecurityScheme(name = "keycloak", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
