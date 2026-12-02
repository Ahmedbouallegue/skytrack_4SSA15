package com.skytrack.gateway;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

// Method 1. Keep the same paths and ports as application-static-props.properties (method 2).
@Configuration
@Profile("static-java")
public class StaticRoutesConfig {

    @Bean
    public RouteLocator staticRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("IOT", r -> r.path("/api/stations/**", "/api/measurements/**")
                        .uri("http://localhost:8084"))
                .route("ALERT", r -> r.path("/api/alerts/**")
                        .uri("http://localhost:8083"))
                .build();
    }
}
