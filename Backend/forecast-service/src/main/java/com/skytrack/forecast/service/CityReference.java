package com.skytrack.forecast.service;

import com.skytrack.forecast.client.LocationClient;
import com.skytrack.forecast.client.RemoteRead;
import org.springframework.stereotype.Service;

@Service
public class CityReference {
    private final LocationClient location;

    public CityReference(LocationClient location) { this.location = location; }

    public LocationClient.City require(Long id) {
        var city = RemoteRead.required(() -> location.get(id), "Location", "Ville introuvable : " + id);
        if (!id.equals(city.id()) || city.name() == null || city.name().isBlank()) {
            throw RemoteRead.invalid("Location");
        }
        return city;
    }
}
