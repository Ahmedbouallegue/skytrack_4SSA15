package com.skytrack.iot.entity;

import java.time.Instant;

import com.influxdb.annotations.Column;
import com.influxdb.annotations.Measurement;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

@Measurement(name = "sensor_measurements")
public class SensorMeasurement {

    @Column(name = "_time", timestamp = true)
    private Instant timestamp;

    @Column(name = "stationId", tag = true)
    private String stationId;

    @NotNull
    @DecimalMin("-100")
    @DecimalMax("100")
    @Column(name = "temperature")
    private Double temperature;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100")
    @Column(name = "humidity")
    private Double humidity;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("10000")
    @Column(name = "rainfall")
    private Double rainfall;

    public SensorMeasurement() {
    }

    public SensorMeasurement(
            Instant timestamp,
            String stationId,
            Double temperature,
            Double humidity,
            Double rainfall) {
        this.timestamp = timestamp;
        this.stationId = stationId;
        this.temperature = temperature;
        this.humidity = humidity;
        this.rainfall = rainfall;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public String getStationId() {
        return stationId;
    }

    public void setStationId(String stationId) {
        this.stationId = stationId;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Double getHumidity() {
        return humidity;
    }

    public void setHumidity(Double humidity) {
        this.humidity = humidity;
    }

    public Double getRainfall() {
        return rainfall;
    }

    public void setRainfall(Double rainfall) {
        this.rainfall = rainfall;
    }
}
