package com.skytrack.iot.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.skytrack.iot.entity.SensorMeasurement;
import com.skytrack.iot.entity.Station;
import com.skytrack.iot.producer.SensorProducer;
import com.skytrack.iot.repository.SensorRepository;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/stations")
@Tag(name = "Station", description = "Stations météo et mesures")
public class StationController {

    private final SensorRepository repository;
    private final SensorProducer producer;

    public StationController(SensorRepository repository, SensorProducer producer) {
        this.repository = repository;
        this.producer = producer;
    }

    @Operation(summary = "Lister les stations")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping
    public List<Station> getStations() {
        return repository.findStations();
    }

    @Operation(summary = "Récupérer une station par ID")
    @ApiResponse(responseCode = "200", description = "Station trouvée")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}")
    public Station getStation(@PathVariable @Pattern(regexp = Station.ID_PATTERN) String id) {
        return repository.findStation(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Station introuvable"));
    }

    @Operation(summary = "Enregistrer une station")
    @ApiResponse(responseCode = "201", description = "Station créée")
    @ApiResponse(responseCode = "409", description = "ID déjà utilisé")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Station createStation(@Valid @RequestBody Station station) {
        // shortcut: check-then-write is not atomic, add a lock if stations are ever created concurrently
        if (repository.findStation(station.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Station déjà existante");
        }
        repository.saveStation(station);
        return station;
    }

    @Operation(summary = "Recevoir une mesure d'une station")
    @ApiResponse(responseCode = "201", description = "Mesure enregistrée")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/measurements")
    @ResponseStatus(HttpStatus.CREATED)
    public SensorMeasurement addMeasurement(
            @PathVariable @Pattern(regexp = Station.ID_PATTERN) String id,
            @Valid @RequestBody SensorMeasurement measurement) {
        getStation(id);
        measurement.setStationId(id);
        if (measurement.getTimestamp() == null) {
            measurement.setTimestamp(Instant.now());
        }
        repository.saveMeasurement(measurement);
        producer.sendMeasurement(measurement);
        return measurement;
    }

    @Operation(summary = "Lire les mesures d'une station sur un intervalle (24 dernières heures par défaut)")
    @ApiResponse(responseCode = "200", description = "Mesures triées par date")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}/measurements")
    public List<SensorMeasurement> getMeasurements(
            @PathVariable @Pattern(regexp = Station.ID_PATTERN) String id,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        Instant stop = to != null ? to : Instant.now();
        Instant start = from != null ? from : stop.minus(Duration.ofDays(1));
        if (!start.isBefore(stop)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from doit précéder to");
        }
        getStation(id);
        return repository.findMeasurements(id, start, stop);
    }
}
