package com.skytrack.alertnotification.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Declares the queue on which event-service publishes its messages. */
@Configuration
public class RabbitMQConfig {

    public static final String EVENT_QUEUE = "eventQueue";

    // durable = true: the queue survives a RabbitMQ restart
    @Bean
    public Queue eventQueue() {
        return new Queue(EVENT_QUEUE, true);
    }
}
