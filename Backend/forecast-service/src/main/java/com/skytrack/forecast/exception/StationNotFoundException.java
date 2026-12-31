package com.skytrack.forecast.exception;

public class StationNotFoundException extends RuntimeException {

    public StationNotFoundException(String stationId) {
        super("Station introuvable dans l'IoT Sensor Service : " + stationId);
    }
}
