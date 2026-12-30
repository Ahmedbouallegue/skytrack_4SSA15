package com.skytrack.apigateway.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

@Configuration
public class GatewaySecurityConfig {

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http) {
        JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(new SkyTrackAuthorities());
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .requestCache(ServerHttpSecurity.RequestCacheSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .authorizeExchange(requests -> requests
                        .pathMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**",
                                "/health/gateway", "/health/eureka", "/health/location", "/health/forecast",
                                "/health/alert", "/health/iot", "/health/analytics", "/health/event", "/health/users",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**",
                                "/location-service/v3/api-docs", "/location-service/v3/api-docs/**",
                                "/alert-notification-service/v3/api-docs", "/alert-notification-service/v3/api-docs/**",
                                "/forecast-service/v3/api-docs", "/forecast-service/v3/api-docs/**",
                                "/iot-sensor-service/v3/api-docs", "/iot-sensor-service/v3/api-docs/**",
                                "/analytics-preferences-service/v3/api-docs", "/analytics-preferences-service/v3/api-docs/**",
                                "/event-service/v3/api-docs", "/event-service/v3/api-docs/**",
                                "/user-service/v3/api-docs", "/user-service/v3/api-docs/**").permitAll()
                        .pathMatchers("/actuator/**").hasRole("ADMIN")
                        .pathMatchers("/api/analytics/stations/*/ingestion").hasRole("ADMIN")
                        .pathMatchers("/api/preferences/me", "/api/users/me").hasAnyRole("ADMIN", "USER")
                        .pathMatchers("/api/users", "/api/users/**").hasRole("ADMIN")
                        .pathMatchers("/api/preferences/**", "/api/notifications/**",
                                "/api/alerts/*/notifications", "/api/alerts/*/details").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/cities/**", "/api/regions/**")
                                .hasAnyAuthority("ROLE_ADMIN", "ROLE_USER", "LOCATION_READ")
                        .pathMatchers(HttpMethod.GET, "/api/forecasts/**", "/api/alerts/**", "/api/stations/**",
                                "/api/events/**", "/api/analytics/**").hasAnyRole("ADMIN", "USER")
                        .pathMatchers("/api/events/*/registrations/me").hasAnyRole("ADMIN", "USER")
                        .pathMatchers("/api/**").hasRole("ADMIN")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(
                        new ReactiveJwtAuthenticationConverterAdapter(authentication))))
                .build();
    }
}
