import { describe, expect, it } from 'vitest';
import { SkyEvent, eventStatus, fillRate } from './event.model';

const event = (over: Partial<SkyEvent> = {}): SkyEvent => ({
  id: 1, name: 'Marathon', description: null, cityId: 1, organizerId: 1, startDate: '2027-01-20T18:00:00',
  capacity: 10, registeredCount: 4, remainingPlaces: 6, ...over,
});
const before = Date.parse('2027-01-20T17:59:00');

describe('event model', () => {
  it('distinguishes open, full and past events', () => {
    expect(eventStatus(event(), before)).toBe('open');
    expect(eventStatus(event({ remainingPlaces: 0 }), before)).toBe('full');
    expect(eventStatus(event({ remainingPlaces: 0 }), before + 60_000)).toBe('past');
  });
  it('computes the fill rate', () => {
    expect(fillRate(event())).toBe(40);
    expect(fillRate(event({ registeredCount: 12 }))).toBe(100);
  });
});
