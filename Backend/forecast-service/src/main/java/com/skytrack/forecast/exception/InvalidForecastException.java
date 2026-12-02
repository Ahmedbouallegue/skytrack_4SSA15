package com.skytrack.forecast.exception;

/** Requête valide syntaxiquement mais refusée par une règle métier → 400. */
public class InvalidForecastException extends RuntimeException {

    public InvalidForecastException(String message) {
        super(message);
    }
}
