package com.skytrack.location.dto;

import com.skytrack.location.model.City;

public record CityResponse(
        Long id,
        String name,
        Double latitude,
        Double longitude,
        Long regionId,
        String regionName,
        String country
) {
    public static CityResponse from(City city) {
        return new CityResponse(
                city.getId(),
                city.getName(),
                city.getLatitude(),
                city.getLongitude(),
                city.getRegion().getId(),
                city.getRegion().getName(),
                city.getRegion().getCountry()
        );
    }
}
