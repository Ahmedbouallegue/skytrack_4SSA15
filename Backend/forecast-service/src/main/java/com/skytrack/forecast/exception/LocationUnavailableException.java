package com.skytrack.forecast.exception;

/** Le Location Service ne répond pas (arrêté, timeout, circuit ouvert) → 503. */
public class LocationUnavailableException extends RuntimeException {

    public LocationUnavailableException() {
        super("Location Service indisponible : impossible de vérifier la ville, réessayez plus tard");
    }
}
