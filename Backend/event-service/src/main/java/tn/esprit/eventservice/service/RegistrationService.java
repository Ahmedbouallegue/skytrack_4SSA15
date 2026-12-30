package tn.esprit.eventservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.model.Event;
import tn.esprit.eventservice.model.Registration;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Inscriptions aux evenements.
 */
@Service
public class RegistrationService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final EventService eventService;
    private final Clock clock;

    public RegistrationService(EventRepository eventRepository,
                               RegistrationRepository registrationRepository,
                               EventService eventService,
                               Clock clock) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.eventService = eventService;
        this.clock = clock;
    }

    /**
     * Inscrit un utilisateur, dans une seule transaction :
     * 1. verrouille la ligne de l'evenement (les inscriptions concurrentes attendent leur tour) ;
     * 2. refuse un evenement passe ou une double inscription ;
     * 3. compte les inscrits et refuse si l'evenement est complet ;
     * 4. enregistre l'inscription.
     * La capacite ne peut donc jamais etre depassee.
     */
    @Transactional
    public RegistrationResponse register(Long eventId, Long userId) {
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> EventService.notFound(eventId));

        LocalDateTime now = LocalDateTime.now(clock);
        if (!event.getStartDate().isAfter(now)) {
            throw new ConflictException("L'événement est déjà passé : inscriptions fermées");
        }

        if (registrationRepository.existsByEventIdAndUserId(eventId, userId)) {
            throw new ConflictException("Cet utilisateur est déjà inscrit à cet événement");
        }

        long registered = registrationRepository.countByEventId(eventId);
        if (registered >= event.getCapacity()) {
            throw new ConflictException("L'événement est complet (%d places)".formatted(event.getCapacity()));
        }

        Registration registration = registrationRepository.save(new Registration(event, userId, now));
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

    /** Un utilisateur ne peut annuler que sa propre inscription : userId vient de son jeton. */
    @Transactional
    public void deleteOwn(Long eventId, Long userId) {
        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Vous n'êtes pas inscrit à cet événement"));
        registrationRepository.delete(registration);
    }

    private Registration getEntity(Long eventId, Long registrationId) {
        return registrationRepository.findByIdAndEventId(registrationId, eventId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Inscription %d introuvable pour l'événement %d".formatted(registrationId, eventId)));
    }
}
