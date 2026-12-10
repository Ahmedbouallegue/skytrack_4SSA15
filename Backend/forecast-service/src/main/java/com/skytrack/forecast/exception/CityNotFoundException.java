package com.skytrack.forecast.exception;

/** Le cityId n'existe pas dans le Location Service → 404. */
public class CityNotFoundException extends RuntimeException {

    public CityNotFoundException(Long cityId) {
        super("Ville introuvable dans le Location Service : " + cityId);
    }
}
