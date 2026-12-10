package com.skytrack.forecast.client;

import java.time.Instant;

/** Mesure d'une station (GET /api/stations/{id}/measurements) : reprend les clés du JSON de l'IoT Sensor Service. */
public record MeasurementDto(Instant timestamp, String stationId, Double temperature, Double humidity,
                             Double rainfall) {
}
