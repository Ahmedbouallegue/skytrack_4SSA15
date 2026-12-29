package com.skytrack.analytics.weather.events;

import com.skytrack.analytics.preference.consumer.SensorConsumer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SensorReceiptTest {
    @Test
    void legacyAndVersionedDeliveriesAreDeduplicatedByTheSameMongoId() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        var receipt = new SensorReceiptStore.Receipt("s:2026-12-01T00:00:00Z", "s",
                Instant.parse("2026-12-01T00:00:00Z"));
        when(mongo.insert(receipt)).thenReturn(receipt).thenThrow(new DuplicateKeyException("duplicate"));
        var consumer = new SensorConsumer(JsonMapper.builder().build(), new SensorReceiptStore(mongo));
        consumer.receive(message("""
                {"stationId":"s","timestamp":"2026-12-01T00:00:00Z","temperature":20,"humidity":50,"rainfall":0}
                """));
        consumer.receive(message("""
                {"version":1,"eventId":"s:2026-12-01T00:00:00Z","stationId":"s","timestamp":"2026-12-01T00:00:00Z","temperature":20,"humidity":50,"rainfall":0}
                """));
        verify(mongo, times(2)).insert(receipt);
    }

    @Test
    void invalidIdentifierFailsBeforeStorage() {
        SensorReceiptStore receipts = mock(SensorReceiptStore.class);
        var consumer = new SensorConsumer(JsonMapper.builder().build(), receipts);
        assertThatThrownBy(() -> consumer.receive(message("""
                {"version":1,"eventId":"wrong","stationId":"s","timestamp":"2026-12-01T00:00:00Z","temperature":20,"humidity":50,"rainfall":0}
                """))).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(receipts);
    }

    private static Message message(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8));
    }
}
