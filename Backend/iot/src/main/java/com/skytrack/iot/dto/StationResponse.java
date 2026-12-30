package com.skytrack.iot.dto;

import com.skytrack.iot.entity.Station;

public record StationResponse(
        String id,
        String name
) {
    public static StationResponse from(Station station) {
        return new StationResponse(station.getId(), station.getName());
    }
}
