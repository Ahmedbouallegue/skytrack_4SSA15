package tn.esprit.eventservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.model.Event;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * CRUD des evenements.
 */
@Service
public class EventService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final Clock clock;

    public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository,
                        Clock clock) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.clock = clock;
    }

    @Transactional
    public EventResponse create(EventRequest request) {
        requireFuture(request.startDate());
        Event event = new Event();
        apply(event, request);
        return EventResponse.from(eventRepository.save(event), 0);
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
        // Meme verrou que l'inscription : la capacite ne peut pas passer sous le nombre d'inscrits.
        Event event = eventRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        if (!event.getStartDate().equals(request.startDate())) {
            requireFuture(request.startDate());
        }
        long registered = registrationRepository.countByEventId(id);
        if (request.capacity() < registered) {
            throw new ConflictException("La capacité (%d) ne peut pas être inférieure au nombre d'inscrits (%d)"
                    .formatted(request.capacity(), registered));
        }
        apply(event, request);
        return EventResponse.from(eventRepository.save(event), registered);
    }

    /** Supprime l'evenement et ses inscriptions (cascade). */
    @Transactional
    public void delete(Long id) {
        eventRepository.delete(eventRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id)));
    }

    Event getEntityById(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> notFound(id));
    }

    static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Événement introuvable : " + id);
    }

    private void requireFuture(LocalDateTime startDate) {
        if (!startDate.isAfter(LocalDateTime.now(clock))) {
            throw new ConflictException("La date de début doit être dans le futur");
        }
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
