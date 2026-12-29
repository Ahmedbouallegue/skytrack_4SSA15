package com.skytrack.iot.repository;

import com.influxdb.query.FluxRecord;
import com.influxdb.query.internal.FluxResultMapper;
import com.skytrack.iot.entity.SensorMeasurement;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensorMeasurementMappingTest {
    @Test
    void mapsFluxTimeIntoTheHistoricalMeasurementTimestamp() {
        Instant time = Instant.parse("2026-12-28T10:15:00.123456789Z");
        FluxRecord result = new FluxRecord(0);
        result.getValues().put("_time", time);
        result.getValues().put("stationId", "station-1");
        result.getValues().put("temperature", 20.0);

        SensorMeasurement measurement = new FluxResultMapper().toPOJO(result, SensorMeasurement.class);

        assertThat(measurement.getTimestamp()).isEqualTo(time);
        assertThat(measurement.getStationId()).isEqualTo("station-1");
        assertThat(measurement.getTemperature()).isEqualTo(20.0);
    }
}
