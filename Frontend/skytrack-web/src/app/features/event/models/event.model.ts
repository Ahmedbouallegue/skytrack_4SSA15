/** Field names are exactly those of event-service (EventResponse / RegistrationResponse). */
export interface Event {
  id: number;
  name: string;
  description: string | null;
  cityId: number;
  organizerId: number;
  /** ISO 8601 LocalDateTime, e.g. "2026-12-20T18:00:00" */
  startDate: string;
  capacity: number;
  registeredCount: number;
  remainingPlaces: number;
}

/** Body of POST / PUT /api/events. */
export interface EventRequest {
  name: string;
  description: string | null;
  cityId: number;
  organizerId: number;
  startDate: string;
  capacity: number;
}

export interface Registration {
  id: number;
  eventId: number;
  eventName: string;
  userId: number;
  registeredAt: string;
}

/** Body of POST /api/events/{eventId}/registrations. */
export interface RegistrationRequest {
  userId: number;
}
