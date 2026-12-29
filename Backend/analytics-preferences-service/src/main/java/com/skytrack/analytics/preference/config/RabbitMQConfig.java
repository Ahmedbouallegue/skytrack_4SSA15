package com.skytrack.analytics.preference.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecovererWithConfirms;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String SENSOR_QUEUE = "sensorQueue";
    public static final String DEAD_LETTER_QUEUE = "sensorQueue.dlq";

    @Bean
    public Queue sensorQueue() {
        return new Queue(SENSOR_QUEUE, true);
    }

    @Bean
    public Queue sensorDeadLetterQueue() {
        return new Queue(DEAD_LETTER_QUEUE, true);
    }

    @Bean
    public MessageRecoverer sensorRecovery(RabbitTemplate rabbit) {
        var recoverer = new RepublishMessageRecovererWithConfirms(rabbit, "", DEAD_LETTER_QUEUE,
                CachingConnectionFactory.ConfirmType.CORRELATED);
        recoverer.setConfirmTimeout(5_000);
        return recoverer;
    }
}
