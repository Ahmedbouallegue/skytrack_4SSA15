package com.skytrack.forecast.client;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

import com.skytrack.forecast.exception.LocationUnavailableException;

import feign.FeignException;

/**
 * Accès au Location Service protégé par le circuit breaker "location".
 *
 * - Ville trouvée → {@code Optional.of(city)}
 * - Ville inexistante (404) → {@code Optional.empty()} : réponse normale, ne compte pas comme un échec
 * - Service arrêté, timeout, erreur 5xx ou circuit ouvert → {@link LocationUnavailableException}
 */
@Component
public class LocationGateway {

    private static final Logger log = LoggerFactory.getLogger(LocationGateway.class);

    private final LocationClient client;
    private final CircuitBreaker circuitBreaker;

    public LocationGateway(LocationClient client, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.client = client;
        this.circuitBreaker = circuitBreakerFactory.create("location");
    }

    public Optional<CityDto> findCity(Long cityId) {
        return circuitBreaker.run(
                () -> {
                    try {
                        return Optional.of(client.getCity(cityId));
                    } catch (FeignException.NotFound e) {
                        return Optional.empty();
                    }
                },
                failure -> {
                    RemoteFailures.rethrowIfUnreadable(failure, "Location Service");
                    log.warn("Location Service indisponible (cityId={}) : {}", cityId, failure.toString());
                    throw new LocationUnavailableException();
                });
    }
}
