package com.skytrack.analytics.preference.consumer;

import com.skytrack.analytics.preference.config.RabbitMQConfig;
import com.skytrack.analytics.weather.events.SensorReceiptStore;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class SensorConsumer {
    private final JsonMapper json;
    private final SensorReceiptStore receipts;

    public SensorConsumer(JsonMapper json, SensorReceiptStore receipts) {
        this.json = json;
        this.receipts = receipts;
    }

    @RabbitListener(queues = RabbitMQConfig.SENSOR_QUEUE)
    public void receive(Message message) {
        JsonNode event = json.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
        if (event == null || !event.isObject()) throw new IllegalArgumentException("Expected a sensor event object");
        JsonNode version = event.path("version");
        if (!version.isMissingNode() && (!version.isIntegralNumber() || version.intValue() != 1)) {
            throw new IllegalArgumentException("Unsupported sensor event version");
        }
        String station = event.path("stationId").asString("");
        if (!station.matches("[A-Za-z0-9_-]{1,64}")) throw new IllegalArgumentException("Invalid station id");
        Instant timestamp = Instant.parse(event.path("timestamp").asString(""));
        String id = station + ":" + timestamp;
        if (event.has("eventId") && !id.equals(event.path("eventId").asString())) {
            throw new IllegalArgumentException("Invalid sensor event id");
        }
        validate(event.path("temperature"), -100, 100);
        validate(event.path("humidity"), 0, 100);
        validate(event.path("rainfall"), 0, 10_000);
        receipts.record(station, timestamp);
    }

    private static void validate(JsonNode field, double minimum, double maximum) {
        double value = field.doubleValue();
        if (!field.isNumber() || !Double.isFinite(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException("Invalid sensor event measurement");
        }
    }
}
