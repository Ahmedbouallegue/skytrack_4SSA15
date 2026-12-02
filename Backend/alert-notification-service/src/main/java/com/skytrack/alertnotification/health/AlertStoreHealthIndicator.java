package com.skytrack.alertnotification.health;

import com.skytrack.alertnotification.repository.AlertRepository;
import com.skytrack.alertnotification.repository.NotificationRepository;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Custom health indicator, shown as "alertStore" in /actuator/health.
 * It is DOWN when the alert and notification collections cannot be read.
 */
@Component
public class AlertStoreHealthIndicator implements HealthIndicator {

    private final AlertRepository alertRepository;
    private final NotificationRepository notificationRepository;

    public AlertStoreHealthIndicator(AlertRepository alertRepository,
                                     NotificationRepository notificationRepository) {
        this.alertRepository = alertRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    public Health health() {
        try {
            return Health.up()
                    .withDetail("alerts", alertRepository.count())
                    .withDetail("notifications", notificationRepository.count())
                    .build();
        } catch (Exception e) {
            return Health.down(e).build();
        }
    }
}
