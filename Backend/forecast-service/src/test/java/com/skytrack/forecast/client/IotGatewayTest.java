package com.skytrack.forecast.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;

import com.skytrack.forecast.exception.InvalidRemoteResponseException;
import com.skytrack.forecast.exception.IotUnavailableException;

import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import feign.codec.DecodeException;

/** Traduction des erreurs Feign : 404 -> vide, service arrêté -> 503, JSON illisible -> 502. */
class IotGatewayTest {

    private static final Request REQUEST = Request.create(Request.HttpMethod.GET,
            "http://iot-sensor-service/api/stations/st-1", Map.of(), null, StandardCharsets.UTF_8, null);

    private IotClient client;
    private IotGateway gateway;

    /** Circuit breaker minimal : exécute l'appel et passe toute erreur au fallback, comme Resilience4j. */
    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        client = mock(IotClient.class);
        CircuitBreaker passThrough = new CircuitBreaker() {
            @Override
            public <T> T run(Supplier<T> toRun, Function<Throwable, T> fallback) {
                try {
                    return toRun.get();
                } catch (RuntimeException e) {
                    return fallback.apply(e);
                }
            }
        };
        CircuitBreakerFactory factory = mock(CircuitBreakerFactory.class);
        when(factory.create("iot")).thenReturn(passThrough);
        gateway = new IotGateway(client, factory);
    }

    @Test
    void stationInconnue_vide() {
        when(client.getStation("st-1")).thenThrow(mock(FeignException.NotFound.class));

        assertThat(gateway.findStation("st-1")).isEmpty();
    }

    @Test
    void serviceArrete_503() {
        when(client.getStation("st-1")).thenThrow(
                new RetryableException(-1, "Connection refused", Request.HttpMethod.GET, (Long) null, REQUEST));

        assertThatThrownBy(() -> gateway.findStation("st-1")).isInstanceOf(IotUnavailableException.class);
    }

    @Test
    void jsonIllisible_502() {
        when(client.getStation("st-1")).thenThrow(new DecodeException(200, "JSON illisible", REQUEST));

        assertThatThrownBy(() -> gateway.findStation("st-1")).isInstanceOf(InvalidRemoteResponseException.class);
    }

    @Test
    void derniereMesure_laPlusRecente() {
        when(client.getMeasurements("st-1")).thenReturn(List.of(
                new MeasurementDto(Instant.parse("2026-11-27T08:00:00Z"), "st-1", 18.0, 70.0, 0.0),
                new MeasurementDto(Instant.parse("2026-11-27T12:00:00Z"), "st-1", 23.0, 55.0, 0.0)));

        assertThat(gateway.latestMeasurement("st-1")).get()
                .extracting(MeasurementDto::temperature).isEqualTo(23.0);
    }

    @Test
    void mesuresSansTimestamp_derniereDeLaListe() {
        // Comportement actuel de l'IoT Sensor Service : timestamp = null à la lecture
        when(client.getMeasurements("st-1")).thenReturn(List.of(
                new MeasurementDto(null, "st-1", 18.0, 70.0, 0.0),
                new MeasurementDto(null, "st-1", 21.5, 62.0, 0.0)));

        assertThat(gateway.latestMeasurement("st-1")).get()
                .extracting(MeasurementDto::temperature).isEqualTo(21.5);
    }

    @Test
    void aucuneMesure_vide() {
        when(client.getMeasurements("st-1")).thenReturn(List.of());

        assertThat(gateway.latestMeasurement("st-1")).isEmpty();
    }
}
