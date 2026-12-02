package com.skytrack.iot.health;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import com.influxdb.client.InfluxDBClient;

/** Publié dans /actuator/health sous le nom « influx » ; DOWN dans Eureka si InfluxDB tombe. */
@Component("influx")
public class InfluxHealthIndicator implements HealthIndicator {

    private final InfluxDBClient influx;

    public InfluxHealthIndicator(InfluxDBClient influx) {
        this.influx = influx;
    }

    @Override
    public Health health() {
        return influx.ping() ? Health.up().build() : Health.down().build();
    }
}
