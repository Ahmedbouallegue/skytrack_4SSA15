package com.skytrack.alertnotification.consumer;

import com.skytrack.alertnotification.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Receives the messages that event-service sends to eventQueue. */
@Component
public class EventConsumer {

    private static final Logger log = LoggerFactory.getLogger(EventConsumer.class);

    @RabbitListener(queues = RabbitMQConfig.EVENT_QUEUE)
    public void receiveEvent(String message) {
        System.out.println("===========================");
        System.out.println("   NOUVELLE NOTIFICATION   ");
        System.out.println("===========================");
        System.out.println(message);
        System.out.println("===========================");
        log.info("Message recu de event-service via RabbitMQ : {}", message);
    }
}
