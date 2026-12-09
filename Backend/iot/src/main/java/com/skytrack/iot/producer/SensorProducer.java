package com.skytrack.iot.producer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skytrack.iot.config.RabbitMQConfig;
import com.skytrack.iot.entity.SensorMeasurement;

@Service
public class SensorProducer {

    private static final Logger log = LoggerFactory.getLogger(SensorProducer.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public SensorProducer(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void sendMeasurement(SensorMeasurement measurement) {
        // shortcut: the message is lost if RabbitMQ is down, add an outbox if every measurement must be delivered
        try {
            String message = objectMapper.writeValueAsString(measurement);
            rabbitTemplate.convertAndSend(RabbitMQConfig.SENSOR_QUEUE, message);
            log.info("Message published to RabbitMQ queue '{}': {}", RabbitMQConfig.SENSOR_QUEUE, message);
        } catch (JsonProcessingException | AmqpException e) {
            log.error("Message not published to RabbitMQ for station {}", measurement.getStationId(), e);
        }
    }
}
