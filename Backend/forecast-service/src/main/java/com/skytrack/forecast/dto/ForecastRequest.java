package com.skytrack.forecast.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Corps des requêtes POST et PUT /api/forecasts. */
@Schema(description = "Prévision à créer ou à modifier")
public record ForecastRequest(

        @Schema(description = "Identifiant de la ville (Location Service)", example = "1")
        @NotNull(message = "cityId est obligatoire")
        @Positive(message = "cityId doit être positif")
        Long cityId,

        @Schema(description = "Date de la prévision (AAAA-MM-JJ)", example = "2026-11-27")
        @NotNull(message = "date est obligatoire")
        LocalDate date,

        @Schema(description = "Résumé lisible", example = "Ensoleillé")
        @NotBlank(message = "summary est obligatoire")
        @Size(max = 80, message = "summary : 80 caractères maximum")
        String summary,

        @Schema(description = "Détails atmosphériques (sous-document embarqué)")
        @NotNull(message = "weatherDetail est obligatoire")
        @Valid
        WeatherDetailRequest weatherDetail,

        @Schema(description = "Station IoT source (facultatif) : doit exister et avoir envoyé une mesure depuis 24 h",
                example = "1")
        @Pattern(regexp = "[A-Za-z0-9_-]{1,64}", message = "stationId invalide")
        String stationId) {

    /** Prévision sans station IoT. */
    public ForecastRequest(Long cityId, LocalDate date, String summary, WeatherDetailRequest weatherDetail) {
        this(cityId, date, summary, weatherDetail, null);
    }
}
