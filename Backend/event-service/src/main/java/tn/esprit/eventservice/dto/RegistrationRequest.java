package tn.esprit.eventservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RegistrationRequest(
        @NotNull(message = "L'utilisateur (userId) est obligatoire")
        @Positive(message = "userId doit etre positif")
        Long userId
) {
}
