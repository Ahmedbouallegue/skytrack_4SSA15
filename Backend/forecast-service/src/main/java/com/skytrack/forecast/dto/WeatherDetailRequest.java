package com.skytrack.forecast.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Détails météo envoyés par le client ; deviennent le sous-document WeatherDetail. */
@Schema(description = "Détails atmosphériques")
public record WeatherDetailRequest(

        @Schema(description = "Température en °C", example = "22.4")
        @NotNull(message = "temperature est obligatoire")
        @DecimalMin(value = "-90", message = "temperature : minimum -90 °C")
        @DecimalMax(value = "60", message = "temperature : maximum 60 °C")
        Double temperature,

        @Schema(description = "Humidité en %", example = "58")
        @NotNull(message = "humidity est obligatoire")
        @DecimalMin(value = "0", message = "humidity doit être comprise entre 0 et 100")
        @DecimalMax(value = "100", message = "humidity doit être comprise entre 0 et 100")
        Double humidity,

        @Schema(description = "Vitesse du vent en km/h", example = "14")
        @NotNull(message = "windSpeed est obligatoire")
        @DecimalMin(value = "0", message = "windSpeed doit être positive ou nulle")
        Double windSpeed,

        @Schema(description = "Pression en hPa", example = "1016")
        @NotNull(message = "pressure est obligatoire")
        @Positive(message = "pressure doit être positive")
        Double pressure) {
}
