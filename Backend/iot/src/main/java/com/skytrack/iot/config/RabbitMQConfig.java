package com.skytrack.iot.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String SENSOR_QUEUE = "sensorQueue";

    // Also declared by the consumer: RabbitMQ drops messages sent to a missing queue.
    @Bean
    public Queue sensorQueue() {
        return new Queue(SENSOR_QUEUE, true);
    }
}
