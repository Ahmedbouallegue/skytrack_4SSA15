package com.skytrack.analytics.preference.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import com.skytrack.analytics.preference.model.UserPreference;
import com.skytrack.analytics.preference.service.PreferenceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;

@PreAuthorize("hasRole('ADMIN')")
@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/preferences")
public class PreferenceController {

    private final PreferenceService preferenceService;

    public PreferenceController(PreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public UserPreference getOwn(@AuthenticationPrincipal Jwt jwt) {
        return preferenceService.getByUserId(jwt.getSubject());
    }

    @PostMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<UserPreference> createOwn(@AuthenticationPrincipal Jwt jwt,
                                                     @Valid @RequestBody PreferenceFields fields) {
        return ResponseEntity.status(HttpStatus.CREATED).body(preferenceService.create(fields.forOwner(jwt.getSubject())));
    }

    @PutMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public UserPreference updateOwn(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PreferenceFields fields) {
        return preferenceService.update(jwt.getSubject(), fields.forOwner(jwt.getSubject()));
    }

    @DeleteMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Void> deleteOwn(@AuthenticationPrincipal Jwt jwt) {
        preferenceService.delete(jwt.getSubject());
        return ResponseEntity.noContent().build();
    }

    public record PreferenceFields(@NotBlank String temperatureUnit, @NotBlank String language,
                                   @NotNull Boolean alertsEnabled) {

        UserPreference forOwner(String subject) {
            return UserPreference.builder().userId(subject).temperatureUnit(temperatureUnit)
                    .language(language).alertsEnabled(alertsEnabled).build();
        }
    }

    @GetMapping
    public ResponseEntity<List<UserPreference>> getAllPreferences() {
        return ResponseEntity.ok(preferenceService.getAllPreferences());
    }
    @GetMapping("/{userId}")
    public ResponseEntity<UserPreference> getByUserId(@PathVariable String userId) {
        return ResponseEntity.ok(preferenceService.getByUserId(userId));
    }

    @PostMapping
    public ResponseEntity<UserPreference> create(@Valid @RequestBody UserPreference preference) {
        return ResponseEntity.status(HttpStatus.CREATED).body(preferenceService.create(preference));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<UserPreference> update(
            @PathVariable String userId,
            @RequestBody UserPreference preference) {
        return ResponseEntity.ok(preferenceService.update(userId, preference));
    }
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> delete(@PathVariable String userId) {
        preferenceService.delete(userId);
        return ResponseEntity.noContent().build();
    }
}
