package tn.esprit.eventservice.dto;

import tn.esprit.eventservice.model.Registration;

import java.time.LocalDateTime;

public record RegistrationResponse(
        Long id,
        Long eventId,
        String eventName,
        Long userId,
        LocalDateTime registeredAt
) {
    public static RegistrationResponse from(Registration registration) {
        return new RegistrationResponse(
                registration.getId(),
                registration.getEvent().getId(),
                registration.getEvent().getName(),
                registration.getUserId(),
                registration.getRegisteredAt()
        );
    }
}
