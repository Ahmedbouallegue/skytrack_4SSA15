package com.skytrack.iot.producer;

import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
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
        String id = measurement.getStationId() + ":" + measurement.getTimestamp();
        var event = new MeasurementEvent(1, id, measurement.getStationId(), measurement.getTimestamp(),
                measurement.getTemperature(), measurement.getHumidity(), measurement.getRainfall());
        try {
            String message = objectMapper.writeValueAsString(event);
            var correlation = new CorrelationData();
            rabbitTemplate.convertAndSend(RabbitMQConfig.SENSOR_QUEUE, message, outbound -> {
                var properties = outbound.getMessageProperties();
                properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                properties.setMessageId(id);
                return outbound;
            }, correlation);
            correlation.getFuture().orTimeout(5, TimeUnit.SECONDS).whenComplete((confirm, error) -> {
                if (error != null || !confirm.isAck() || correlation.getReturned() != null) {
                    log.warn("Sensor publication not confirmed or not routable: {}", id);
                }
            });
        } catch (JsonProcessingException | AmqpException e) {
            log.warn("InfluxDB saved the measurement, but RabbitMQ publication failed: {}", id);
        }
    }

    private record MeasurementEvent(int version, String eventId, String stationId, Instant timestamp,
                                    Double temperature, Double humidity, Double rainfall) { }
}
