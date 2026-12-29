package com.skytrack.analytics.weather;

import com.skytrack.analytics.client.IotClient;
import com.skytrack.analytics.client.RemoteRead;
import com.skytrack.analytics.preference.model.UserPreference;
import com.skytrack.analytics.preference.repository.UserPreferenceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class WeatherAnalytics {
    private static final String IOT = "IoT Sensor";
    private static final Pattern STATION_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private final IotClient iot;
    private final UserPreferenceRepository preferences;

    public WeatherAnalytics(IotClient iot, UserPreferenceRepository preferences) {
        this.iot = iot;
        this.preferences = preferences;
    }

    public List<IotClient.Station> stations() {
        var stations = RemoteRead.required(iot::stations, IOT, "Liste des stations indisponible");
        if (stations.stream().anyMatch(station -> !validStation(station))) throw RemoteRead.invalid(IOT);
        return stations;
    }

    public IotClient.Station station(String stationId) {
        if (!STATION_ID.matcher(stationId).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiant de station invalide");
        }
        var station = RemoteRead.required(() -> iot.station(stationId), IOT, "Station introuvable");
        if (!validStation(station) || !stationId.equals(station.id())) throw RemoteRead.invalid(IOT);
        return station;
    }

    public Summary summarize(String stationId, Instant from, Instant to, String subject) {
        if (!from.isBefore(to) || Duration.between(from, to).compareTo(Duration.ofDays(31)) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez une période positive de 31 jours au maximum");
        }
        var station = station(stationId);
        var measurements = RemoteRead.required(
                () -> iot.measurements(stationId, from.toString(), to.toString()), IOT, "Station introuvable");
        boolean fahrenheit = preferences.findByUserId(subject).map(UserPreference::getTemperatureUnit)
                .filter("FAHRENHEIT"::equals).isPresent();
        String unit = fahrenheit ? "FAHRENHEIT" : "CELSIUS";
        for (var sample : measurements) {
            if (sample == null || !stationId.equals(sample.stationId()) || sample.timestamp() == null
                    || sample.timestamp().isBefore(from) || !sample.timestamp().isBefore(to)
                    || !inRange(sample.temperature(), -100, 100) || !inRange(sample.humidity(), 0, 100)) {
                throw RemoteRead.invalid(IOT);
            }
        }
        // The IoT contract does not define rainfall intervals or cumulative counter semantics.
        var points = measurements.stream().sorted(Comparator.comparing(IotClient.Measurement::timestamp))
                .map(m -> new Point(m.timestamp(), fahrenheit ? m.temperature() * 9 / 5 + 32 : m.temperature(),
                        m.humidity())).toList();
        if (points.isEmpty()) return new Summary(station, from, to, unit, 0, null, null, null, null, null, points);

        DoubleSummaryStatistics temperature = points.stream().mapToDouble(Point::temperature).summaryStatistics();
        double humidity = points.stream().mapToDouble(Point::humidity).average().orElseThrow();
        return new Summary(station, from, to, unit, points.size(), temperature.getAverage(), temperature.getMin(),
                temperature.getMax(), humidity, null, points);
    }

    private static boolean validStation(IotClient.Station station) {
        return station != null && station.id() != null && STATION_ID.matcher(station.id()).matches()
                && station.name() != null && !station.name().isBlank();
    }

    private static boolean inRange(Double value, double min, double max) {
        return value != null && Double.isFinite(value) && value >= min && value <= max;
    }

    public record Point(Instant timestamp, double temperature, double humidity) { }

    public record Summary(IotClient.Station station, Instant from, Instant to, String temperatureUnit,
                          int measurementCount, Double averageTemperature, Double minimumTemperature,
                          Double maximumTemperature, Double averageHumidity, Double totalRainfall,
                          List<Point> points) { }
}
