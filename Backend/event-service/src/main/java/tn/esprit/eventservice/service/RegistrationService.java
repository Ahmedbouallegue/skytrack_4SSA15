package tn.esprit.eventservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.model.Event;
import tn.esprit.eventservice.model.Registration;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;

import java.util.List;

/**
 * Inscriptions aux evenements.
 */
@Service
public class RegistrationService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final EventService eventService;

    public RegistrationService(EventRepository eventRepository,
                               RegistrationRepository registrationRepository,
                               EventService eventService) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.eventService = eventService;
    }

    /**
     * Inscrit un utilisateur, dans une seule transaction :
     * 1. verrouille la ligne de l'evenement (les inscriptions concurrentes attendent leur tour) ;
     * 2. refuse une double inscription ;
     * 3. compte les inscrits et refuse si l'evenement est complet ;
     * 4. enregistre l'inscription.
     * La capacite ne peut donc jamais etre depassee.
     */
    @Transactional
    public RegistrationResponse register(Long eventId, RegistrationRequest request) {
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + eventId));

        if (registrationRepository.existsByEventIdAndUserId(eventId, request.userId())) {
            throw new ConflictException("L'utilisateur %d est deja inscrit a l'evenement %d"
                    .formatted(request.userId(), eventId));
        }

        long registered = registrationRepository.countByEventId(eventId);
        if (registered >= event.getCapacity()) {
            throw new ConflictException("L'evenement %d est complet (%d places)"
                    .formatted(eventId, event.getCapacity()));
        }

        Registration registration = registrationRepository.save(new Registration(event, request.userId()));
        return RegistrationResponse.from(registration);
    }

    @Transactional(readOnly = true)
    public List<RegistrationResponse> findByEvent(Long eventId) {
        eventService.getEntityById(eventId);
        return registrationRepository.findByEventIdOrderByRegisteredAtAsc(eventId)
                .stream()
                .map(RegistrationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RegistrationResponse> findByUser(Long userId) {
        return registrationRepository.findByUserIdOrderByRegisteredAtDesc(userId)
                .stream()
                .map(RegistrationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RegistrationResponse findById(Long eventId, Long registrationId) {
        return RegistrationResponse.from(getEntity(eventId, registrationId));
    }

    /** Desinscription : libere une place. */
    @Transactional
    public void delete(Long eventId, Long registrationId) {
        registrationRepository.delete(getEntity(eventId, registrationId));
    }

    private Registration getEntity(Long eventId, Long registrationId) {
        return registrationRepository.findByIdAndEventId(registrationId, eventId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Registration %d not found for event %d".formatted(registrationId, eventId)));
    }
}
