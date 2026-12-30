package tn.esprit.eventservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Inscription d'un utilisateur a un evenement.
 * Un utilisateur ne peut pas s'inscrire deux fois au meme evenement : contrainte d'unicite (event_id, user_id).
 * Lien logique : userId -> User Service.
 */
@Entity
@Table(
        name = "registration",
        uniqueConstraints = @UniqueConstraint(name = "uk_registration_event_user", columnNames = {"event_id", "user_id"})
)
@Getter
@Setter
@NoArgsConstructor
public class Registration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "registered_at", nullable = false)
    private LocalDateTime registeredAt;

    public Registration(Event event, Long userId, LocalDateTime registeredAt) {
        this.event = event;
        this.userId = userId;
        this.registeredAt = registeredAt;
    }
}
