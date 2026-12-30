package tn.esprit.eventservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Les dates des evenements sont locales, alors que le conteneur Docker est en UTC : on fixe le fuseau. */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(@Value("${skytrack.time-zone:Africa/Tunis}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
