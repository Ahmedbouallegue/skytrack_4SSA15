package tn.esprit.eventservice.producer;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Producteur RabbitMQ : publie un message texte dans eventQueue.
 * La queue est declaree cote consommateur (alert-notification-service, RabbitMQConfig).
 */
@Service
public class EventProducer {

    public static final String EVENT_QUEUE = "eventQueue";

    private final RabbitTemplate rabbitTemplate;

    public EventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void envoyerNotification(String message) {
        try {
            // exchange par defaut : la routing key est le nom de la queue
            rabbitTemplate.convertAndSend(EVENT_QUEUE, message);
            System.out.println("Notification envoyée à RabbitMQ : " + message);
        } catch (AmqpException e) {
            // L'evenement est deja sauvegarde : une panne du broker ne doit pas faire echouer la requete REST
            System.out.println("RabbitMQ indisponible, notification non envoyée : " + message);
        }
    }
}
