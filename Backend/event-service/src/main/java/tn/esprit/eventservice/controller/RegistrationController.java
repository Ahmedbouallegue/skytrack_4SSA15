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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.service.RegistrationService;
import tn.esprit.eventservice.service.RemoteReferenceService;

import java.net.URI;
import java.util.List;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/events")
@Tag(name = "Registrations", description = "Inscriptions des utilisateurs aux evenements")
public class RegistrationController {

    private final RegistrationService registrationService;
    private final RemoteReferenceService references;

    public RegistrationController(RegistrationService registrationService, RemoteReferenceService references) {
        this.registrationService = registrationService;
        this.references = references;
    }

    @Operation(summary = "Inscrire un utilisateur a un evenement (transactionnel, capacite respectee)")
    @ApiResponse(responseCode = "201", description = "Inscription creee")
    @ApiResponse(responseCode = "400", description = "Requete invalide")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @ApiResponse(responseCode = "409", description = "Deja inscrit, ou evenement complet")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{eventId}/registrations")
    public ResponseEntity<RegistrationResponse> register(@PathVariable Long eventId,
                                                         @Valid @RequestBody RegistrationRequest request) {
        references.requireActiveUser(request.userId());
        RegistrationResponse created = registrationService.register(eventId, request.userId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Lister les inscrits d'un evenement")
    @ApiResponse(responseCode = "200", description = "Liste des inscriptions")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{eventId}/registrations")
    public List<RegistrationResponse> findByEvent(@PathVariable Long eventId) {
        return registrationService.findByEvent(eventId);
    }

    @Operation(summary = "Recuperer une inscription")
    @ApiResponse(responseCode = "200", description = "Inscription trouvee")
    @ApiResponse(responseCode = "404", description = "Inscription introuvable pour cet evenement")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{eventId}/registrations/{registrationId}")
    public RegistrationResponse findById(@PathVariable Long eventId, @PathVariable Long registrationId) {
        return registrationService.findById(eventId, registrationId);
    }

    @Operation(summary = "Desinscrire (supprimer une inscription)")
    @ApiResponse(responseCode = "204", description = "Inscription supprimee, une place est liberee")
    @ApiResponse(responseCode = "404", description = "Inscription introuvable pour cet evenement")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{eventId}/registrations/{registrationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long eventId, @PathVariable Long registrationId) {
        registrationService.delete(eventId, registrationId);
    }

    @Operation(summary = "Lister les inscriptions d'un utilisateur")
    @ApiResponse(responseCode = "200", description = "Inscriptions de l'utilisateur, les plus recentes d'abord")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/registrations/user/{userId}")
    public List<RegistrationResponse> findByUser(@PathVariable Long userId) {
        return registrationService.findByUser(userId);
    }

    @Operation(summary = "Lister mes inscriptions")
    @ApiResponse(responseCode = "200", description = "Inscriptions de l'appelant")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/registrations/me")
    public List<RegistrationResponse> findMine() {
        return registrationService.findByUser(references.currentUserId());
    }

    @Operation(summary = "M'inscrire a un evenement (l'identite vient du jeton)")
    @ApiResponse(responseCode = "201", description = "Inscription creee")
    @ApiResponse(responseCode = "404", description = "Evenement introuvable")
    @ApiResponse(responseCode = "409", description = "Deja inscrit, evenement complet ou passe")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @PostMapping("/{eventId}/registrations/me")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResponse registerMe(@PathVariable Long eventId) {
        return registrationService.register(eventId, references.currentUserId());
    }

    @Operation(summary = "Annuler mon inscription")
    @ApiResponse(responseCode = "204", description = "Inscription annulee")
    @ApiResponse(responseCode = "404", description = "Je ne suis pas inscrit a cet evenement")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    @DeleteMapping("/{eventId}/registrations/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelMine(@PathVariable Long eventId) {
        registrationService.deleteOwn(eventId, references.currentUserId());
    }
}
