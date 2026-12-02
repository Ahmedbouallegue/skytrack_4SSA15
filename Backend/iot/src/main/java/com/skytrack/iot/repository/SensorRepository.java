package com.skytrack.iot.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.skytrack.iot.entity.SensorMeasurement;
import com.skytrack.iot.entity.Station;

/** Station IDs are concatenated into Flux: callers must validate them with Station.ID_PATTERN. */
@Repository
public class SensorRepository {

    private final InfluxDBClient influx;
    private final String bucket;

    public SensorRepository(InfluxDBClient influx, @Value("${influx.bucket}") String bucket) {
        this.influx = influx;
        this.bucket = bucket;
    }

    public void saveStation(Station station) {
        // Fixed timestamp: one point per station. Requires a bucket with infinite retention.
        influx.getWriteApiBlocking().writePoint(Point.measurement("stations")
                .addTag("id", station.getId())
                .addField("name", station.getName())
                .time(Instant.EPOCH, WritePrecision.NS));
    }

    public List<Station> findStations() {
        return queryStations("");
    }

    public Optional<Station> findStation(String id) {
        return queryStations(" and r.id == \"" + id + "\"").stream().findFirst();
    }

    public void saveMeasurement(SensorMeasurement measurement) {
        influx.getWriteApiBlocking().writeMeasurement(WritePrecision.NS, measurement);
    }

    public List<SensorMeasurement> findMeasurements(String stationId, Instant from, Instant to) {
        return influx.getQueryApi().query("from(bucket: \"" + bucket + "\")"
                + " |> range(start: " + from + ", stop: " + to + ")"
                + " |> filter(fn: (r) => r._measurement == \"sensor_measurements\""
                + " and r.stationId == \"" + stationId + "\")"
                + " |> pivot(rowKey: [\"_time\"], columnKey: [\"_field\"], valueColumn: \"_value\")"
                + " |> sort(columns: [\"_time\"])", SensorMeasurement.class);
    }

    private List<Station> queryStations(String condition) {
        return influx.getQueryApi().query("from(bucket: \"" + bucket + "\")"
                + " |> range(start: 1970-01-01T00:00:00Z, stop: 1970-01-01T00:00:01Z)"
                + " |> filter(fn: (r) => r._measurement == \"stations\"" + condition + ")"
                + " |> pivot(rowKey: [\"_time\"], columnKey: [\"_field\"], valueColumn: \"_value\")"
                + " |> group() |> sort(columns: [\"id\"])", Station.class);
    }
}
