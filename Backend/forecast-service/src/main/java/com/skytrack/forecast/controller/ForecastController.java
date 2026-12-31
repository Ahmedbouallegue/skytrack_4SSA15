package com.skytrack.forecast.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.skytrack.forecast.dto.ForecastDetailsResponse;
import com.skytrack.forecast.dto.ForecastRequest;
import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.service.ForecastService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/forecasts")
@Tag(name = "Prévisions", description = "Prévisions météo par ville (Forecast Service)")
public class ForecastController {

    private final ForecastService service;

    public ForecastController(ForecastService service) {
        this.service = service;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping
    @Operation(summary = "Lister les prévisions", description = "Filtres optionnels : cityId et/ou date")
    @ApiResponse(responseCode = "200", description = "Liste des prévisions (éventuellement vide)")
    public List<Forecast> findAll(
            @Parameter(description = "Filtrer par ville", example = "1")
            @RequestParam(required = false) Long cityId,
            @Parameter(description = "Filtrer par date (AAAA-MM-JJ)", example = "2026-11-27")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.findAll(cityId, date);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}")
    @Operation(summary = "Récupérer une prévision par identifiant")
    @ApiResponse(responseCode = "200", description = "Prévision trouvée")
    @ApiResponse(responseCode = "404", description = "Prévision introuvable")
    public Forecast findById(@PathVariable String id) {
        return service.findById(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}/details")
    @Operation(summary = "Prévision enrichie (ville + station IoT)",
            description = "Deux appels OpenFeign : nom de la ville (Location) et station + dernière mesure (IoT). "
                    + "Un champ vaut null si le service correspondant est indisponible.")
    @ApiResponse(responseCode = "200", description = "Prévision trouvée (champs distants éventuellement null)")
    @ApiResponse(responseCode = "404", description = "Prévision introuvable")
    public ForecastDetailsResponse findDetailsById(@PathVariable String id) {
        return service.findDetailsById(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @Operation(summary = "Créer une prévision")
    @ApiResponse(responseCode = "201", description = "Prévision créée (en-tête Location)")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "404", description = "Ville (Location) ou station (IoT) inexistante")
    @ApiResponse(responseCode = "409", description = "Prévision déjà existante (ville + date) ou station sans mesure depuis 24 h")
    @ApiResponse(responseCode = "503", description = "Location ou IoT Sensor Service indisponible")
    @ApiResponse(responseCode = "403", description = "Rôle admin requis")
    public ResponseEntity<Forecast> create(@Valid @RequestBody ForecastRequest request) {
        Forecast created = service.create(request);
        return ResponseEntity.created(URI.create("/api/forecasts/" + created.getId())).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    @Operation(summary = "Modifier une prévision", description = "Le cityId n'est pas modifiable")
    @ApiResponse(responseCode = "200", description = "Prévision modifiée")
    @ApiResponse(responseCode = "400", description = "Données invalides ou cityId modifié")
    @ApiResponse(responseCode = "404", description = "Prévision introuvable")
    @ApiResponse(responseCode = "409", description = "Une prévision existe déjà pour cette ville et cette date")
    @ApiResponse(responseCode = "403", description = "Rôle admin requis")
    public Forecast update(@PathVariable String id, @Valid @RequestBody ForecastRequest request) {
        return service.update(id, request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une prévision")
    @ApiResponse(responseCode = "204", description = "Prévision supprimée")
    @ApiResponse(responseCode = "404", description = "Prévision introuvable")
    @ApiResponse(responseCode = "403", description = "Rôle admin requis")
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}
