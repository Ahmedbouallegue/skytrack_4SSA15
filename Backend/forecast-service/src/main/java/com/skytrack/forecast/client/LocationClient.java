package com.skytrack.forecast.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign du Location Service, résolu par son nom Eureka (pas d'adresse codée en dur).
 * Répond 404 si la ville n'existe pas : Feign lève alors {@code FeignException.NotFound}.
 * {@link CallerBearer} transmet le token Keycloak de l'appelant (Location est sécurisé).
 */
@FeignClient(name = "location-service", configuration = CallerBearer.class)
public interface LocationClient {

    @GetMapping("/api/cities/{id}")
    CityDto getCity(@PathVariable("id") Long id);
}
