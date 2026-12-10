package tn.esprit.eventservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.model.Event;
import tn.esprit.eventservice.producer.EventProducer;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;

import java.util.List;

/**
 * CRUD des evenements.
 */
@Service
public class EventService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final EventProducer eventProducer;

    public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository,
                        EventProducer eventProducer) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.eventProducer = eventProducer;
    }

    @Transactional
    public EventResponse create(EventRequest request) {
        // 1. Creation de l'entite et mapping
        Event event = new Event();
        apply(event, request);

        // 2. Sauvegarde en PostgreSQL
        Event savedEvent = eventRepository.save(event);

        // 3. Construction d'un message simple
        String message = "Nouvel evenement disponible : " + savedEvent.getName();

        // 4. Publication asynchrone dans RabbitMQ
        eventProducer.envoyerNotification(message);

        // 5. Reponse REST habituelle
        return EventResponse.from(savedEvent, 0);
    }

    @Transactional(readOnly = true)
    public List<EventResponse> findAll(Long cityId, Long organizerId) {
        List<Event> events;
        if (cityId != null && organizerId != null) {
            events = eventRepository.findByCityIdAndOrganizerIdOrderByStartDateAsc(cityId, organizerId);
        } else if (cityId != null) {
            events = eventRepository.findByCityIdOrderByStartDateAsc(cityId);
        } else if (organizerId != null) {
            events = eventRepository.findByOrganizerIdOrderByStartDateAsc(organizerId);
        } else {
            events = eventRepository.findAllByOrderByStartDateAsc();
        }
        return events.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public EventResponse findById(Long id) {
        return toResponse(getEntityById(id));
    }

    @Transactional
    public EventResponse update(Long id, EventRequest request) {
        Event event = getEntityById(id);
        long registered = registrationRepository.countByEventId(id);
        if (request.capacity() < registered) {
            throw new ConflictException("La capacite (%d) ne peut pas etre inferieure au nombre d'inscrits (%d)"
                    .formatted(request.capacity(), registered));
        }
        apply(event, request);
        return EventResponse.from(eventRepository.save(event), registered);
    }

    /** Supprime l'evenement et ses inscriptions (cascade). */
    @Transactional
    public void delete(Long id) {
        eventRepository.delete(getEntityById(id));
    }

    Event getEntityById(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));
    }

    private EventResponse toResponse(Event event) {
        return EventResponse.from(event, registrationRepository.countByEventId(event.getId()));
    }

    private void apply(Event event, EventRequest request) {
        event.setName(request.name().trim());
        event.setDescription(request.description());
        event.setCityId(request.cityId());
        event.setOrganizerId(request.organizerId());
        event.setStartDate(request.startDate());
        event.setCapacity(request.capacity());
    }
}
