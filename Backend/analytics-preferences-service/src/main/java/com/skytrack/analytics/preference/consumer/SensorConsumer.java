package com.skytrack.analytics.preference.consumer;

import com.skytrack.analytics.preference.config.RabbitMQConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
public class SensorConsumer {

    @RabbitListener(queues = RabbitMQConfig.SENSOR_QUEUE)
    public void recevoirNotification(String message) {

        System.out.println("============================");
        System.out.println("   NEW SENSOR MEASUREMENT   ");
        System.out.println("============================");
        System.out.println(message);
        System.out.println("============================");
    }
}