package tn.esprit.eventservice.controller;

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
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.service.EventService;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/events")
@Tag(name = "Events", description = "Evenements en plein air (marathon, match, festival...)")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @Operation(summary = "Creer un evenement")
    @ApiResponse(responseCode = "201", description = "Evenement cree")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request) {
        EventResponse created = eventService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les evenements (filtres optionnels : cityId, organizerId)")
    @ApiResponse(responseCode = "200", description = "Liste des evenements, tries par date de debut")
    @GetMapping
    public List<EventResponse> findAll(@RequestParam(required = false) Long cityId,
                                       @RequestParam(required = false) Long organizerId) {
        return eventService.findAll(cityId, organizerId);
    }

    @Operation(summary = "Recuperer un evenement par ID")
    @ApiResponse(responseCode = "200", description = "Evenement trouve")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @GetMapping("/{id}")
    public EventResponse findById(@PathVariable Long id) {
        return eventService.findById(id);
    }

    @Operation(summary = "Modifier un evenement")
    @ApiResponse(responseCode = "200", description = "Evenement modifie")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @ApiResponse(responseCode = "409", description = "Capacite inferieure au nombre d'inscrits")
    @PutMapping("/{id}")
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        return eventService.update(id, request);
    }

    @Operation(summary = "Supprimer un evenement (et ses inscriptions)")
    @ApiResponse(responseCode = "204", description = "Evenement supprime")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        eventService.delete(id);
    }
}
