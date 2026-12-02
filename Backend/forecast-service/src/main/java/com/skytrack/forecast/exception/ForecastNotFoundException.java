package com.skytrack.forecast.exception;

/** Aucune prévision avec cet identifiant → 404. */
public class ForecastNotFoundException extends RuntimeException {

    public ForecastNotFoundException(String id) {
        super("Prévision introuvable : " + id);
    }
}
