package tn.esprit.eventservice.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Evenement en plein air (marathon, match, festival...).
 * Relation physique 1..* avec {@link Registration} (cle etrangere event_id dans la table registration).
 * Liens logiques : cityId -> Location Service, organizerId -> User Service.
 */
@Entity
@Table(name = "event")
@Getter
@Setter
@NoArgsConstructor
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "city_id", nullable = false)
    private Long cityId;

    @Column(name = "organizer_id", nullable = false)
    private Long organizerId;

    @Column(name = "start_date", nullable = false)
    private LocalDateTime startDate;

    @Column(nullable = false)
    private Integer capacity;

    /** Supprimer un evenement supprime aussi ses inscriptions. */
    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Registration> registrations = new ArrayList<>();
}
