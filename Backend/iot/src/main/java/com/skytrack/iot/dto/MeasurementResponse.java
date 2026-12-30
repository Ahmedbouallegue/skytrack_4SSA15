package com.skytrack.iot.dto;

import java.time.Instant;

import com.skytrack.iot.entity.SensorMeasurement;

public record MeasurementResponse(
        Instant timestamp,
        String stationId,
        Double temperature,
        Double humidity,
        Double rainfall
) {
    public static MeasurementResponse from(SensorMeasurement measurement) {
        return new MeasurementResponse(
                measurement.getTimestamp(),
                measurement.getStationId(),
                measurement.getTemperature(),
                measurement.getHumidity(),
                measurement.getRainfall()
        );
    }
}
