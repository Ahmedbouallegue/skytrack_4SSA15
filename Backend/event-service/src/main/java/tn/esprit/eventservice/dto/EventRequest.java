package tn.esprit.eventservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record EventRequest(
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 150, message = "Le nom ne doit pas depasser 150 caracteres")
        String name,

        @Size(max = 1000, message = "La description ne doit pas depasser 1000 caracteres")
        String description,

        @NotNull(message = "La ville (cityId) est obligatoire")
        @Positive(message = "cityId doit etre positif")
        Long cityId,

        @NotNull(message = "L'organisateur (organizerId) est obligatoire")
        @Positive(message = "organizerId doit etre positif")
        Long organizerId,

        @NotNull(message = "La date de debut est obligatoire")
        LocalDateTime startDate,

        @NotNull(message = "La capacite est obligatoire")
        @Min(value = 1, message = "La capacite doit etre au moins 1")
        Integer capacity
) {
}
