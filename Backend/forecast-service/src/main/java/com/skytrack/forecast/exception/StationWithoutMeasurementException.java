package com.skytrack.forecast.exception;

/** La station existe mais n'a envoyé aucune mesure depuis 24 h : elle ne peut pas servir de source (409). */
public class StationWithoutMeasurementException extends RuntimeException {

    public StationWithoutMeasurementException(String stationId) {
        super("La station " + stationId + " n'a envoyé aucune mesure depuis 24 h");
    }
}
