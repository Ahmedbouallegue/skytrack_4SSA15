package tn.esprit.eventservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.eventservice.dto.EventDetailsResponse;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.service.EventService;
import tn.esprit.eventservice.service.RemoteReferenceService;

import java.net.URI;
import java.util.List;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/events")
@Tag(name = "Events", description = "Evenements en plein air (marathon, match, festival...)")
public class EventController {

    private final EventService eventService;
    private final RemoteReferenceService references;

    public EventController(EventService eventService, RemoteReferenceService references) {
        this.eventService = eventService;
        this.references = references;
    }

    @Operation(summary = "Creer un evenement")
    @ApiResponse(responseCode = "201", description = "Evenement cree")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request) {
        references.requireCity(request.cityId());
        references.requireActiveUser(request.organizerId());
        EventResponse created = eventService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les evenements (filtres optionnels : cityId, organizerId)")
    @ApiResponse(responseCode = "200", description = "Liste des evenements, tries par date de debut")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping
    public List<EventResponse> findAll(@RequestParam(required = false) Long cityId,
                                       @RequestParam(required = false) Long organizerId) {
        return eventService.findAll(cityId, organizerId);
    }

    @Operation(summary = "Recuperer un evenement par ID")
    @ApiResponse(responseCode = "200", description = "Evenement trouve")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}")
    public EventResponse findById(@PathVariable Long id) {
        return eventService.findById(id);
    }

    @Operation(summary = "Detail d'un evenement avec sa ville et la meteo du jour J")
    @ApiResponse(responseCode = "200", description = "Detail ; la meteo indique elle-meme si elle est disponible")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/{id}/details")
    public EventDetailsResponse findDetails(@PathVariable Long id) {
        EventResponse event = eventService.findById(id);
        return new EventDetailsResponse(event, references.findCity(event.cityId()),
                references.findWeather(event.cityId(), event.startDate().toLocalDate()));
    }

    @Operation(summary = "Modifier un evenement")
    @ApiResponse(responseCode = "200", description = "Evenement modifie")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @ApiResponse(responseCode = "409", description = "Capacite inferieure au nombre d'inscrits")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        references.requireCity(request.cityId());
        references.requireActiveUser(request.organizerId());
        return eventService.update(id, request);
    }

    @Operation(summary = "Supprimer un evenement (et ses inscriptions)")
    @ApiResponse(responseCode = "204", description = "Evenement supprime")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        eventService.delete(id);
    }
}
