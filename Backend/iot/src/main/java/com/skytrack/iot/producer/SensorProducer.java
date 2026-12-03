package com.skytrack.iot.producer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.skytrack.iot.config.RabbitMQConfig;

@Component
public class SensorProducer {

    private static final Logger log = LoggerFactory.getLogger(SensorProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public SensorProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendMessage(String message) {
        // shortcut: the message is lost if RabbitMQ is down, add an outbox if every measurement must be delivered
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.SENSOR_QUEUE, message);
            log.info("Message sent to RabbitMQ: {}", message);
        } catch (AmqpException e) {
            log.error("Message not sent to RabbitMQ: {}", message, e);
        }
    }
}
