package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.eventservice.model.Registration;

import java.util.List;
import java.util.Optional;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    long countByEventId(Long eventId);

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    List<Registration> findByEventIdOrderByRegisteredAtAsc(Long eventId);

    List<Registration> findByUserIdOrderByRegisteredAtDesc(Long userId);

    Optional<Registration> findByIdAndEventId(Long id, Long eventId);

    Optional<Registration> findByEventIdAndUserId(Long eventId, Long userId);
}
