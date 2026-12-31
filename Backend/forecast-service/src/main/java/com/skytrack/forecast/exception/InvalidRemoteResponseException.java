package com.skytrack.forecast.exception;

/** Réponse JSON d'un autre microservice impossible à convertir en DTO (DecodeException) : 502 Bad Gateway. */
public class InvalidRemoteResponseException extends RuntimeException {

    public InvalidRemoteResponseException(String service) {
        super("Réponse illisible du " + service);
    }
}
