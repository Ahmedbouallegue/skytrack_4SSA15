package com.skytrack.iot.dto;

import com.skytrack.iot.entity.Station;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record StationRequest(
        @NotNull(message = "Station ID is required")
        @Pattern(regexp = Station.ID_PATTERN, message = "Station ID must match " + Station.ID_PATTERN)
        String id,

        @NotBlank(message = "Station name is required")
        String name
) {
}
