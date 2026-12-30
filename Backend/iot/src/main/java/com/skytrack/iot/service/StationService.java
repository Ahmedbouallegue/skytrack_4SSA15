package com.skytrack.iot.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.skytrack.iot.dto.MeasurementRequest;
import com.skytrack.iot.dto.MeasurementResponse;
import com.skytrack.iot.dto.StationRequest;
import com.skytrack.iot.dto.StationResponse;
import com.skytrack.iot.entity.SensorMeasurement;
import com.skytrack.iot.entity.Station;
import com.skytrack.iot.exception.ConflictException;
import com.skytrack.iot.exception.InvalidRequestException;
import com.skytrack.iot.exception.ResourceNotFoundException;
import com.skytrack.iot.producer.SensorProducer;
import com.skytrack.iot.repository.SensorRepository;

/**
 * Business logic for weather stations and their sensor measurements.
 * Station IDs must already match {@link Station#ID_PATTERN} (validated by the controller).
 */
@Service
public class StationService {

    private final SensorRepository repository;
    private final SensorProducer producer;

    public StationService(SensorRepository repository, SensorProducer producer) {
        this.repository = repository;
        this.producer = producer;
    }

    public List<StationResponse> findAll() {
        return repository.findStations().stream().map(StationResponse::from).toList();
    }

    public StationResponse findById(String id) {
        return StationResponse.from(getEntityById(id));
    }

    public StationResponse create(StationRequest request) {
        // shortcut: check-then-write is not atomic, add a lock if stations are ever created concurrently
        if (repository.findStation(request.id()).isPresent()) {
            throw new ConflictException("Station déjà existante");
        }
        Station station = new Station(request.id(), request.name());
        repository.saveStation(station);
        return StationResponse.from(station);
    }

    public MeasurementResponse addMeasurement(String stationId, MeasurementRequest request) {
        getEntityById(stationId);
        Instant timestamp = request.timestamp() != null ? request.timestamp() : Instant.now();
        SensorMeasurement measurement = new SensorMeasurement(timestamp, stationId,
                request.temperature(), request.humidity(), request.rainfall());
        repository.saveMeasurement(measurement);
        producer.sendMeasurement(measurement);
        return MeasurementResponse.from(measurement);
    }

    /** Defaults to the last 24 hours. */
    public List<MeasurementResponse> findMeasurements(String stationId, Instant from, Instant to) {
        Instant stop = to != null ? to : Instant.now();
        Instant start = from != null ? from : stop.minus(Duration.ofDays(1));
        if (!start.isBefore(stop)) {
            throw new InvalidRequestException("from doit précéder to");
        }
        getEntityById(stationId);
        return repository.findMeasurements(stationId, start, stop).stream()
                .map(MeasurementResponse::from).toList();
    }

    private Station getEntityById(String id) {
        return repository.findStation(id)
                .orElseThrow(() -> new ResourceNotFoundException("Station introuvable"));
    }
}
