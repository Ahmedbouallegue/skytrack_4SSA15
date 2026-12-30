package com.skytrack.analytics.weather;

import com.skytrack.analytics.client.IotClient;
import com.skytrack.analytics.weather.events.SensorReceiptStore;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics/stations")
@PreAuthorize("hasAnyRole('ADMIN', 'USER')")
@SecurityRequirement(name = "bearerAuth")
public class WeatherAnalyticsController {
    private final WeatherAnalytics analytics;
    private final SensorReceiptStore receipts;

    public WeatherAnalyticsController(WeatherAnalytics analytics, SensorReceiptStore receipts) {
        this.analytics = analytics;
        this.receipts = receipts;
    }

    @GetMapping
    public List<IotClient.Station> stations() { return analytics.stations(); }

    @GetMapping("/{id}")
    public IotClient.Station station(@PathVariable String id) { return analytics.station(id); }

    @GetMapping("/{id}/summary")
    public WeatherAnalytics.Summary summary(@PathVariable String id, @RequestParam Instant from,
                                           @RequestParam Instant to, @AuthenticationPrincipal Jwt owner) {
        return analytics.summarize(id, from, to, owner.getSubject());
    }

    @GetMapping("/{id}/ingestion")
    @PreAuthorize("hasRole('ADMIN')")
    public SensorReceiptStore.Ingestion ingestion(@PathVariable String id) {
        analytics.station(id);
        return receipts.ingestion(id);
    }
}
