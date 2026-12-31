package com.skytrack.forecast.client;

/** Station météo renvoyée par l'IoT Sensor Service (GET /api/stations/{id}). */
public record StationDto(String id, String name) {
}
