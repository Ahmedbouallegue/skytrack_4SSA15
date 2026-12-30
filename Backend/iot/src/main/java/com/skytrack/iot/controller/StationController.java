package com.skytrack.iot.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.skytrack.iot.dto.MeasurementRequest;
import com.skytrack.iot.dto.MeasurementResponse;
import com.skytrack.iot.dto.StationRequest;
import com.skytrack.iot.dto.StationResponse;
import com.skytrack.iot.entity.Station;
import com.skytrack.iot.service.StationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/stations")
@Tag(name = "Station", description = "Stations météo et mesures")
public class StationController {

    private final StationService stationService;

    public StationController(StationService stationService) {
        this.stationService = stationService;
    }

    @Operation(summary = "Lister les stations")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping
    public List<StationResponse> getStations() {
        return stationService.findAll();
    }

    @Operation(summary = "Récupérer une station par ID")
    @ApiResponse(responseCode = "200", description = "Station trouvée")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}")
    public StationResponse getStation(@PathVariable @Pattern(regexp = Station.ID_PATTERN) String id) {
        return stationService.findById(id);
    }

    @Operation(summary = "Enregistrer une station")
    @ApiResponse(responseCode = "201", description = "Station créée")
    @ApiResponse(responseCode = "409", description = "ID déjà utilisé")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StationResponse createStation(@Valid @RequestBody StationRequest request) {
        return stationService.create(request);
    }

    @Operation(summary = "Recevoir une mesure d'une station")
    @ApiResponse(responseCode = "201", description = "Mesure enregistrée")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/measurements")
    @ResponseStatus(HttpStatus.CREATED)
    public MeasurementResponse addMeasurement(
            @PathVariable @Pattern(regexp = Station.ID_PATTERN) String id,
            @Valid @RequestBody MeasurementRequest request) {
        return stationService.addMeasurement(id, request);
    }

    @Operation(summary = "Lire les mesures d'une station sur un intervalle (24 dernières heures par défaut)")
    @ApiResponse(responseCode = "200", description = "Mesures triées par date")
    @ApiResponse(responseCode = "404", description = "Station introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}/measurements")
    public List<MeasurementResponse> getMeasurements(
            @PathVariable @Pattern(regexp = Station.ID_PATTERN) String id,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return stationService.findMeasurements(id, from, to);
    }
}
