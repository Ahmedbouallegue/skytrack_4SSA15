/** Noms de champs identiques à ceux d'event-service. */
export interface SkyEvent {
  id: number;
  name: string;
  description: string | null;
  cityId: number;
  organizerId: number;
  /** Date locale sans fuseau, ex. « 2027-01-20T18:00:00 ». */
  startDate: string;
  capacity: number;
  registeredCount: number;
  remainingPlaces: number;
}
export type EventRequest = Omit<SkyEvent, 'id' | 'registeredCount' | 'remainingPlaces'>;

export interface Weather {
  status: 'AVAILABLE' | 'NOT_FOUND' | 'UNAVAILABLE';
  date: string;
  summary: string | null;
  temperature: number | null;
  humidity: number | null;
  windSpeed: number | null;
  pressure: number | null;
  warnings: string[];
}
export interface EventDetails {
  event: SkyEvent;
  city: { id: number; name: string; regionName: string; country: string } | null;
  weather: Weather;
}

export interface Registration {
  id: number;
  eventId: number;
  eventName: string;
  userId: number;
  registeredAt: string;
}

export type EventStatus = 'past' | 'full' | 'open';
export function eventStatus(e: SkyEvent, now = Date.now()): EventStatus {
  return Date.parse(e.startDate) <= now ? 'past' : e.remainingPlaces <= 0 ? 'full' : 'open';
}
export function fillRate(e: SkyEvent): number {
  return e.capacity > 0 ? Math.min(100, Math.round((e.registeredCount / e.capacity) * 100)) : 0;
}
