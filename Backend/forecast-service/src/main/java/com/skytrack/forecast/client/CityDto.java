package com.skytrack.forecast.client;

/**
 * Ville renvoyée par le Location Service ({@code CityResponse}).
 * Seuls les champs utiles au Forecast Service sont déclarés ; les autres sont ignorés.
 */
public record CityDto(Long id, String name, String country) {
}
