package tn.esprit.eventservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.model.Event;

import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findAllByOrderByStartDateAsc();

    List<Event> findByCityIdOrderByStartDateAsc(Long cityId);

    List<Event> findByOrganizerIdOrderByStartDateAsc(Long organizerId);

    List<Event> findByCityIdAndOrganizerIdOrderByStartDateAsc(Long cityId, Long organizerId);

    /**
     * Lit l'evenement en posant un verrou en ecriture (SELECT ... FOR UPDATE).
     * Deux inscriptions simultanees au meme evenement passent donc l'une apres l'autre :
     * le comptage des inscrits et l'ajout se font sans risque de depasser la capacite.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);
}
