package com.skytrack.forecast.dto;

import java.time.LocalDate;

import com.skytrack.forecast.client.MeasurementDto;
import com.skytrack.forecast.client.StationDto;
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
        WeatherDetail weatherDetail,
        String stationId,
        StationDto station,
        MeasurementDto latestMeasurement) {

    /**
     * cityName : Location Service ; station et latestMeasurement : IoT Sensor Service.
     * Chacun vaut null si le service correspondant ne répond pas (mode dégradé).
     */
    public static ForecastDetailsResponse of(Forecast f, String cityName, StationDto station,
                                             MeasurementDto latestMeasurement) {
        return new ForecastDetailsResponse(f.getId(), f.getCityId(), cityName, f.getDate(), f.getSummary(),
                f.getWeatherDetail(), f.getStationId(), station, latestMeasurement);
    }
}
