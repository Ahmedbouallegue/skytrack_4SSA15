package com.skytrack.forecast.client;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

import com.skytrack.forecast.exception.IotUnavailableException;

import feign.FeignException;

/**
 * Appels à l'IoT Sensor Service protégés par le circuit breaker "iot".
 * Station ou mesures introuvables (404) : Optional vide. Service arrêté, absent d'Eureka ou trop lent :
 * IotUnavailableException (503). Réponse JSON illisible : InvalidRemoteResponseException (502).
 */
@Component
public class IotGateway {

    private static final Logger log = LoggerFactory.getLogger(IotGateway.class);

    private final IotClient client;
    private final CircuitBreaker circuitBreaker;

    public IotGateway(IotClient client, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.client = client;
        this.circuitBreaker = circuitBreakerFactory.create("iot");
    }

    public Optional<StationDto> findStation(String stationId) {
        return circuitBreaker.run(
                () -> {
                    try {
                        return Optional.of(client.getStation(stationId));
                    } catch (FeignException.NotFound e) {
                        return Optional.empty();
                    }
                },
                failure -> unavailable(stationId, failure));
    }

    /** Dernière mesure des 24 dernières heures, vide si la station n'a rien envoyé. */
    public Optional<MeasurementDto> latestMeasurement(String stationId) {
        return circuitBreaker.run(
                () -> {
                    try {
                        return latest(client.getMeasurements(stationId));
                    } catch (FeignException.NotFound e) {
                        return Optional.empty();
                    }
                },
                failure -> unavailable(stationId, failure));
    }

    /**
     * Mesure la plus récente. L'IoT Sensor Service renvoie les mesures triées par date, mais avec
     * timestamp = null à la lecture : on prend la plus récente datée, sinon la dernière de la liste.
     */
    static Optional<MeasurementDto> latest(List<MeasurementDto> measurements) {
        if (measurements == null || measurements.isEmpty()) {
            return Optional.empty();
        }
        return measurements.stream()
                .filter(m -> m.timestamp() != null)
                .max(Comparator.comparing(MeasurementDto::timestamp))
                .or(() -> Optional.of(measurements.get(measurements.size() - 1)));
    }

    private <T> T unavailable(String stationId, Throwable failure) {
        RemoteFailures.rethrowIfUnreadable(failure, "IoT Sensor Service");
        log.warn("IoT Sensor Service indisponible (stationId={}) : {}", stationId, failure.toString());
        throw new IotUnavailableException();
    }
}
