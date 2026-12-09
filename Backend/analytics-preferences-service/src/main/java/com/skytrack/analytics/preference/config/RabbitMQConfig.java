package com.skytrack.analytics.preference.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String SENSOR_QUEUE = "sensorQueue";

    @Bean
    public Queue sensorQueue() {
        return new Queue(SENSOR_QUEUE, true);
    }
}