package com.skytrack.location.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import com.skytrack.location.dto.CityRequest;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.service.CityService;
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
@RequestMapping("/api/cities")
@Tag(name = "Cities", description = "Referentiel des villes et coordonnees geographiques")
public class CityController {

    private final CityService cityService;

    public CityController(CityService cityService) {
        this.cityService = cityService;
    }

    @Operation(summary = "Creer une ville")
    @ApiResponse(responseCode = "201", description = "Ville creee")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Region introuvable")
    @ApiResponse(responseCode = "409", description = "Ville deja existante dans cette region")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<CityResponse> create(@Valid @RequestBody CityRequest request) {
        CityResponse created = cityService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les villes (filtres optionnels : regionId, name)")
    @ApiResponse(responseCode = "200", description = "Liste des villes")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_USER', 'LOCATION_READ')")
    @GetMapping
    public List<CityResponse> findAll(@RequestParam(required = false) Long regionId,
                                      @RequestParam(required = false) String name) {
        return cityService.findAll(regionId, name);
    }

    @Operation(summary = "Recuperer une ville par ID")
    @ApiResponse(responseCode = "200", description = "Ville trouvee")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_USER', 'LOCATION_READ')")
    @GetMapping("/{id}")
    public CityResponse findById(@PathVariable Long id) {
        return cityService.findById(id);
    }

    @Operation(summary = "Modifier une ville")
    @ApiResponse(responseCode = "200", description = "Ville modifiee")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Ville ou region introuvable")
    @ApiResponse(responseCode = "409", description = "Ville deja existante dans cette region")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public CityResponse update(@PathVariable Long id, @Valid @RequestBody CityRequest request) {
        return cityService.update(id, request);
    }

    @Operation(summary = "Supprimer une ville")
    @ApiResponse(responseCode = "204", description = "Ville supprimee")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        cityService.delete(id);
    }
}
