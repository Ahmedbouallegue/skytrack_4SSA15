package tn.esprit.eventservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.eventservice.client.ForecastClient;
import tn.esprit.eventservice.client.LocationClient;
import tn.esprit.eventservice.client.RemoteRead;
import tn.esprit.eventservice.client.UserClient;
import tn.esprit.eventservice.dto.WeatherResponse;
import tn.esprit.eventservice.exception.ConflictException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Liens logiques vers Location, User et Forecast (OpenFeign + Eureka).
 * Les methodes require* sont appelees avant d'ouvrir la transaction : aucune ecriture si une reference est invalide.
 */
@Service
public class RemoteReferenceService {

    private static final Logger log = LoggerFactory.getLogger(RemoteReferenceService.class);

    private static final double STRONG_WIND = 50;
    private static final double HOT = 38;
    private static final double COLD = 3;
    private static final List<String> BAD_WEATHER = List.of("pluie", "pluvieux", "averse", "orage", "tempête", "neige", "grêle");

    private final LocationClient locationClient;
    private final UserClient userClient;
    private final ForecastClient forecastClient;

    public RemoteReferenceService(LocationClient locationClient, UserClient userClient, ForecastClient forecastClient) {
        this.locationClient = locationClient;
        this.userClient = userClient;
        this.forecastClient = forecastClient;
    }

    public LocationClient.City requireCity(Long cityId) {
        LocationClient.City city = RemoteRead.required(() -> locationClient.getCity(cityId),
                "Location Service", "Ville introuvable : " + cityId);
        if (!cityId.equals(city.id()) || city.name() == null || city.name().isBlank()) {
            throw RemoteRead.invalid("Location Service");
        }
        return city;
    }

    /** Organisateur ou participant designe par un administrateur : il doit exister et etre actif. */
    public void requireActiveUser(Long userId) {
        UserClient.User user = RemoteRead.required(() -> userClient.getUser(userId),
                "User Service", "Utilisateur introuvable : " + userId);
        if (!userId.equals(user.id()) || user.active() == null) {
            throw RemoteRead.invalid("User Service");
        }
        if (!user.active()) {
            throw new ConflictException("L'utilisateur %d est désactivé".formatted(userId));
        }
    }

    /** Id metier de l'appelant. User Service refuse lui-meme (403) un profil desactive. */
    public Long currentUserId() {
        UserClient.User user = RemoteRead.required(userClient::getCurrentUser,
                "User Service", "Complétez d'abord votre profil dans « Mon profil »");
        if (user.id() == null) {
            throw RemoteRead.invalid("User Service");
        }
        return user.id();
    }

    /** Lecture tolerante pour l'affichage : null si la ville ne peut pas etre lue. */
    public LocationClient.City findCity(Long cityId) {
        try {
            return requireCity(cityId);
        } catch (ResponseStatusException failure) {
            log.warn("Ville {} non lue : {}", cityId, failure.getReason());
            return null;
        }
    }

    public WeatherResponse findWeather(Long cityId, LocalDate date) {
        List<ForecastClient.Forecast> forecasts;
        try {
            forecasts = RemoteRead.required(() -> forecastClient.getForecasts(cityId, date.toString()),
                    "Forecast Service", "Prévision introuvable");
        } catch (ResponseStatusException failure) {
            log.warn("Météo de la ville {} au {} non lue : {}", cityId, date, failure.getReason());
            return WeatherResponse.without(WeatherResponse.Status.UNAVAILABLE, date);
        }
        if (forecasts.isEmpty()) {
            return WeatherResponse.without(WeatherResponse.Status.NOT_FOUND, date);
        }
        ForecastClient.Forecast forecast = forecasts.get(0);
        if (forecast == null || forecast.weatherDetail() == null
                || !cityId.equals(forecast.cityId()) || !date.toString().equals(forecast.date())) {
            log.warn("Réponse inattendue de Forecast Service pour la ville {} au {}", cityId, date);
            return WeatherResponse.without(WeatherResponse.Status.UNAVAILABLE, date);
        }
        ForecastClient.WeatherDetail detail = forecast.weatherDetail();
        return new WeatherResponse(WeatherResponse.Status.AVAILABLE, date, forecast.summary(), detail.temperature(),
                detail.humidity(), detail.windSpeed(), detail.pressure(), warnings(forecast.summary(), detail));
    }

    static List<String> warnings(String summary, ForecastClient.WeatherDetail detail) {
        List<String> warnings = new ArrayList<>();
        String text = summary == null ? "" : summary.toLowerCase(Locale.FRENCH);
        if (BAD_WEATHER.stream().anyMatch(text::contains)) {
            warnings.add("Intempéries prévues : " + summary);
        }
        if (detail.windSpeed() != null && detail.windSpeed() >= STRONG_WIND) {
            warnings.add("Vent fort");
        }
        if (detail.temperature() != null && detail.temperature() >= HOT) {
            warnings.add("Forte chaleur");
        }
        if (detail.temperature() != null && detail.temperature() <= COLD) {
            warnings.add("Froid marqué");
        }
        return warnings;
    }
}
