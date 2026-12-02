package com.skytrack.location.dto;

import com.skytrack.location.model.Region;

public record RegionResponse(
        Long id,
        String name,
        String country
) {
    public static RegionResponse from(Region region) {
        return new RegionResponse(region.getId(), region.getName(), region.getCountry());
    }
}
