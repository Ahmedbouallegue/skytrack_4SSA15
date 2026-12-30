package tn.esprit.eventservice.dto;

import java.time.LocalDate;
import java.util.List;

/** Meteo du jour de l'evenement. Les mesures sont nulles si le statut n'est pas AVAILABLE. */
public record WeatherResponse(
        Status status,
        LocalDate date,
        String summary,
        Double temperature,
        Double humidity,
        Double windSpeed,
        Double pressure,
        List<String> warnings
) {
    public enum Status {
        /** Prevision trouvee. */
        AVAILABLE,
        /** Forecast repond, mais n'a rien pour cette ville et cette date. */
        NOT_FOUND,
        /** Forecast injoignable ou reponse inexploitable. */
        UNAVAILABLE
    }

    public static WeatherResponse without(Status status, LocalDate date) {
        return new WeatherResponse(status, date, null, null, null, null, null, List.of());
    }
}
