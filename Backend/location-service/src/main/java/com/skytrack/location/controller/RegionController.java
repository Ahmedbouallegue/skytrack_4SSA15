package com.skytrack.location.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.dto.RegionRequest;
import com.skytrack.location.dto.RegionResponse;
import com.skytrack.location.service.CityService;
import com.skytrack.location.service.RegionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/regions")
@Tag(name = "Regions", description = "Gestion des regions et gouvernorats")
public class RegionController {

    private final RegionService regionService;
    private final CityService cityService;

    public RegionController(RegionService regionService, CityService cityService) {
        this.regionService = regionService;
        this.cityService = cityService;
    }

    @Operation(summary = "Creer une region")
    @ApiResponse(responseCode = "201", description = "Region creee")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "409", description = "Region deja existante")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<RegionResponse> create(@Valid @RequestBody RegionRequest request) {
        RegionResponse created = regionService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les regions (filtre optionnel par pays)")
    @ApiResponse(responseCode = "200", description = "Liste des regions")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_USER', 'LOCATION_READ')")
    @GetMapping
    public List<RegionResponse> findAll(@RequestParam(required = false) String country) {
        return regionService.findAll(country);
    }

    @Operation(summary = "Recuperer une region par ID")
    @ApiResponse(responseCode = "200", description = "Region trouvee")
    @ApiResponse(responseCode = "404", description = "Region introuvable")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_USER', 'LOCATION_READ')")
    @GetMapping("/{id}")
    public RegionResponse findById(@PathVariable Long id) {
        return regionService.findById(id);
    }

    @Operation(summary = "Lister les villes d'une region")
    @ApiResponse(responseCode = "200", description = "Liste des villes de la region")
    @ApiResponse(responseCode = "404", description = "Region introuvable")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_USER', 'LOCATION_READ')")
    @GetMapping("/{id}/cities")
    public List<CityResponse> findCitiesByRegion(@PathVariable Long id) {
        return cityService.findByRegionId(id);
    }

    @Operation(summary = "Modifier une region")
    @ApiResponse(responseCode = "200", description = "Region modifiee")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Region introuvable")
    @ApiResponse(responseCode = "409", description = "Region deja existante")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public RegionResponse update(@PathVariable Long id, @Valid @RequestBody RegionRequest request) {
        return regionService.update(id, request);
    }

    @Operation(summary = "Supprimer une region")
    @ApiResponse(responseCode = "204", description = "Region supprimee")
    @ApiResponse(responseCode = "404", description = "Region introuvable")
    @ApiResponse(responseCode = "409", description = "Region encore associee a des villes")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        regionService.delete(id);
    }
}
