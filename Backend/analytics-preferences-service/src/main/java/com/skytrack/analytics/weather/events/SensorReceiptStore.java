package com.skytrack.analytics.weather.events;

import java.time.Instant;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

@Repository
public class SensorReceiptStore {
    private final MongoTemplate mongo;

    public SensorReceiptStore(MongoTemplate mongo) { this.mongo = mongo; }

    public void record(String stationId, Instant timestamp) {
        try {
            mongo.insert(new Receipt(stationId + ":" + timestamp, stationId, timestamp));
        } catch (DuplicateKeyException alreadyRecorded) {
            // MongoDB's unique _id makes repeated deliveries safe, including concurrent consumers.
        }
    }

    public Ingestion ingestion(String stationId) {
        Query station = Query.query(Criteria.where("stationId").is(stationId));
        long count = mongo.count(station, Receipt.class);
        Receipt latest = mongo.findOne(station.with(Sort.by(Sort.Direction.DESC, "measuredAt")), Receipt.class);
        return new Ingestion(count, latest == null ? null : latest.measuredAt());
    }

    @Document("sensor_measurement_receipts")
    record Receipt(@Id String id, String stationId, Instant measuredAt) { }

    public record Ingestion(long processedMeasurements, Instant latestMeasurementAt) { }
}
