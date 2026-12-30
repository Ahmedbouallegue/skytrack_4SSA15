package tn.esprit.eventservice.dto;

import tn.esprit.eventservice.model.Event;

import java.time.LocalDateTime;

public record EventResponse(
        Long id,
        String name,
        String description,
        Long cityId,
        Long organizerId,
        LocalDateTime startDate,
        Integer capacity,
        long registeredCount,
        long remainingPlaces
) {
    public static EventResponse from(Event event, long registeredCount) {
        return new EventResponse(
                event.getId(),
                event.getName(),
                event.getDescription(),
                event.getCityId(),
                event.getOrganizerId(),
                event.getStartDate(),
                event.getCapacity(),
                registeredCount,
                Math.max(0, event.getCapacity() - registeredCount)
        );
    }
}
