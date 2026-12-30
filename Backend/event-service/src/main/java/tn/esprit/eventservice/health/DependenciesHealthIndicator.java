package tn.esprit.eventservice.health;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Vérifie que les services dont Event dépend (Location, User, Forecast) sont visibles dans Eureka.
 * Le statut reste UP même si un service est absent : avec eureka.client.healthcheck.enabled=true,
 * un DOWN marquerait EVENT comme DOWN dans Eureka dès qu'un collègue n'a pas lancé son service.
 */
@Component
public class DependenciesHealthIndicator implements HealthIndicator {

    private final DiscoveryClient discoveryClient;

    public DependenciesHealthIndicator(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Override
    public Health health() {
        List<String> services = discoveryClient.getServices();
        boolean location = services.contains("location-service");
        boolean user = services.contains("user-service");
        boolean forecast = services.contains("forecast-service");

        return Health.up()
                .withDetail("location", location ? "disponible" : "absent")
                .withDetail("user", user ? "disponible" : "absent")
                .withDetail("forecast", forecast ? "disponible" : "absent")
                .build();
    }
}
