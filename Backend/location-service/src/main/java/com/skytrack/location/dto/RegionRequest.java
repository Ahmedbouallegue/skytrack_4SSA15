package com.skytrack.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegionRequest(
        @NotBlank(message = "Region name is required")
        @Size(max = 120, message = "Region name must not exceed 120 characters")
        String name,

        @NotBlank(message = "Country is required")
        @Size(max = 120, message = "Country must not exceed 120 characters")
        String country
) {
}
