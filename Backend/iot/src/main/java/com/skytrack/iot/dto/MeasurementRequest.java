package com.skytrack.iot.dto;

import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** The station comes from the URL path; a timestamp is optional and defaults to now. */
public record MeasurementRequest(
        Instant timestamp,

        @NotNull(message = "Temperature is required")
        @DecimalMin("-100")
        @DecimalMax("100")
        Double temperature,

        @NotNull(message = "Humidity is required")
        @DecimalMin("0")
        @DecimalMax("100")
        Double humidity,

        @NotNull(message = "Rainfall is required")
        @DecimalMin("0")
        @DecimalMax("10000")
        Double rainfall
) {
}
