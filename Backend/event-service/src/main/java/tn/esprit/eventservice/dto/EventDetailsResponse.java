package tn.esprit.eventservice.dto;

import tn.esprit.eventservice.client.LocationClient;

/** city est null si Location Service est indisponible : l'evenement reste consultable. */
public record EventDetailsResponse(EventResponse event, LocationClient.City city, WeatherResponse weather) {
}
