package com.skytrack.alertnotification.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import com.skytrack.alertnotification.dto.NotificationResponse;
import com.skytrack.alertnotification.dto.UnreadCountResponse;
import com.skytrack.alertnotification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@PreAuthorize("hasRole('ADMIN')")
@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Notifications envoyées aux utilisateurs")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** All notifications, or those of one user ({@code userId}), optionally filtered by {@code read}. */
    @Operation(summary = "Lister les notifications (filtres optionnels : utilisateur, lu / non lu)")
    @ApiResponse(responseCode = "200", description = "Liste des notifications")
    @GetMapping
    public List<NotificationResponse> findAll(@RequestParam(required = false) Long userId,
                                              @RequestParam(required = false) Boolean read) {
        return notificationService.findAll(userId, read);
    }

    @Operation(summary = "Compter les notifications non lues d'un utilisateur")
    @ApiResponse(responseCode = "200", description = "Nombre de notifications non lues")
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(@RequestParam Long userId) {
        return new UnreadCountResponse(userId, notificationService.countUnread(userId));
    }

    @Operation(summary = "Récupérer une notification par ID")
    @ApiResponse(responseCode = "200", description = "Notification trouvée")
    @ApiResponse(responseCode = "404", description = "Notification introuvable")
    @GetMapping("/{id}")
    public NotificationResponse findById(@PathVariable String id) {
        return notificationService.findById(id);
    }

    @Operation(summary = "Marquer une notification comme lue")
    @ApiResponse(responseCode = "200", description = "Notification marquée comme lue")
    @ApiResponse(responseCode = "404", description = "Notification introuvable")
    @PatchMapping("/{id}/read")
    public NotificationResponse markAsRead(@PathVariable String id) {
        return notificationService.markAsRead(id);
    }

    @Operation(summary = "Marquer toutes les notifications d'un utilisateur comme lues")
    @ApiResponse(responseCode = "200", description = "Nombre de notifications modifiées")
    @PatchMapping("/read-all")
    public Map<String, Object> markAllAsRead(@RequestParam Long userId) {
        return Map.of("userId", userId, "updated", notificationService.markAllAsRead(userId));
    }

    @Operation(summary = "Supprimer une notification")
    @ApiResponse(responseCode = "204", description = "Notification supprimée")
    @ApiResponse(responseCode = "404", description = "Notification introuvable")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        notificationService.delete(id);
    }
}
