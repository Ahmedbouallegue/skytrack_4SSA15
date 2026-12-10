package com.skytrack.forecast.exception;

public class IotUnavailableException extends RuntimeException {

    public IotUnavailableException() {
        super("IoT Sensor Service indisponible : impossible de vérifier la station, réessayez plus tard");
    }
}
