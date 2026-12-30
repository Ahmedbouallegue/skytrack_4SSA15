package com.skytrack.alertnotification.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import com.skytrack.alertnotification.dto.AlertDetailsResponse;
import com.skytrack.alertnotification.dto.AlertRequest;
import com.skytrack.alertnotification.dto.AlertResponse;
import com.skytrack.alertnotification.dto.NotificationResponse;
import com.skytrack.alertnotification.dto.NotifyUsersRequest;
import com.skytrack.alertnotification.service.AlertService;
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
@RequestMapping("/api/alerts")
@Tag(name = "Alertes", description = "Gestion des alertes climatiques")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @Operation(summary = "Créer une alerte")
    @ApiResponse(responseCode = "201", description = "Alerte créée")
    @ApiResponse(responseCode = "400", description = "Requête invalide")
    @ApiResponse(responseCode = "503", description = "Location Service indisponible")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<AlertResponse> create(@Valid @RequestBody AlertRequest request) {
        AlertResponse created = alertService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les alertes (filtres optionnels : ville, gravité)")
    @ApiResponse(responseCode = "200", description = "Liste des alertes")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping
    public List<AlertResponse> findAll(@RequestParam(required = false) Long cityId,
                                       @RequestParam(required = false) String severity) {
        return alertService.findAll(cityId, severity);
    }

    @Operation(summary = "Récupérer une alerte par ID")
    @ApiResponse(responseCode = "200", description = "Alerte trouvée")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}")
    public AlertResponse findById(@PathVariable String id) {
        return alertService.findById(id);
    }

    @Operation(summary = "Récupérer une alerte avec le détail de sa ville (Location Service)")
    @ApiResponse(responseCode = "200", description = "Alerte et ville trouvées")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/details")
    public AlertDetailsResponse getDetails(@PathVariable String id) {
        return alertService.getDetails(id);
    }

    @Operation(summary = "Modifier une alerte")
    @ApiResponse(responseCode = "200", description = "Alerte modifiée")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public AlertResponse update(@PathVariable String id, @Valid @RequestBody AlertRequest request) {
        return alertService.update(id, request);
    }

    @Operation(summary = "Supprimer une alerte et ses notifications")
    @ApiResponse(responseCode = "204", description = "Alerte supprimée")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        alertService.delete(id);
    }

    @Operation(summary = "Lister les notifications envoyées pour une alerte")
    @ApiResponse(responseCode = "200", description = "Liste des notifications")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/notifications")
    public List<NotificationResponse> findNotifications(@PathVariable String id) {
        return alertService.findNotifications(id);
    }

    @Operation(summary = "Notifier des utilisateurs d'une alerte")
    @ApiResponse(responseCode = "201", description = "Notifications créées")
    @ApiResponse(responseCode = "404", description = "Alerte introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/notifications")
    @ResponseStatus(HttpStatus.CREATED)
    public List<NotificationResponse> notifyUsers(@PathVariable String id,
                                                  @Valid @RequestBody NotifyUsersRequest request) {
        return alertService.notifyUsers(id, request);
    }
}
