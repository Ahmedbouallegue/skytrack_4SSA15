package com.skytrack.forecast.dto;

import java.time.LocalDate;

import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.entity.WeatherDetail;

/**
 * Prévision enrichie avec le nom de la ville (lu dans le Location Service).
 * cityName vaut null si le Location Service est indisponible (mode dégradé).
 */
public record ForecastDetailsResponse(
        String id,
        Long cityId,
        String cityName,
        LocalDate date,
        String summary,
        WeatherDetail weatherDetail) {

    public static ForecastDetailsResponse of(Forecast f, String cityName) {
        return new ForecastDetailsResponse(f.getId(), f.getCityId(), cityName, f.getDate(), f.getSummary(),
                f.getWeatherDetail());
    }
}
