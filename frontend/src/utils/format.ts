import type { TravelMode } from '../api/schemas';

const eurFormatter = new Intl.NumberFormat('de-DE', {
  style: 'currency',
  currency: 'EUR',
});

export function formatEur(amount: number): string {
  return eurFormatter.format(amount);
}

export function formatClockTime(iso: string, timeZone?: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    const timePart = iso.split('T')[1];
    return timePart ? timePart.slice(0, 5) : iso;
  }
  try {
    return new Intl.DateTimeFormat('en-GB', {
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
      timeZone,
    }).format(date);
  } catch {
    return new Intl.DateTimeFormat('en-GB', {
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    }).format(date);
  }
}

export function formatDuration(minutes: number): string {
  if (minutes < 60) {
    return `${minutes} min`;
  }
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}

export function formatDistance(meters: number): string {
  if (meters < 1000) {
    return `${meters} m`;
  }
  return `${(meters / 1000).toFixed(1)} km`;
}

export function getDefaultTripDate(): string {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return d.toISOString().slice(0, 10);
}

export function formatTravelMode(mode: TravelMode): string {
  switch (mode) {
    case 'BIKE_TRANSIT':
      return 'By bike';
    case 'CAR_TRANSIT':
      return 'By car';
    case 'WALK_TRANSIT':
    default:
      return 'On foot';
  }
}

export function formatLegMode(mode: string): string {
  switch (mode) {
    case 'WALK':
      return 'Walk';
    case 'BIKE':
      return 'Bike';
    case 'CAR':
      return 'Car';
    case 'REGIONAL_RAIL':
      return 'Regional Rail';
    case 'HIGHSPEED_RAIL':
      return 'Long-distance Rail';
    case 'SUBURBAN':
      return 'Suburban Rail';
    case 'BUS':
      return 'Bus';
    case 'TRAM':
      return 'Tram';
    case 'SUBWAY':
      return 'Subway';
    case 'FERRY':
      return 'Ferry';
    default:
      return 'Transit';
  }
}

export interface SavedTripSummary {
  tripId: string;
  shortCode?: string | null;
  origin: string;
  destination: string;
  date: string;
  travelMode: TravelMode;
  createdAt: string;
}

const STORAGE_KEY = 'trippulse_saved_trips_v1';
const MAX_SAVED_TRIPS = 12;

export function loadSavedTrips(): SavedTripSummary[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (item): item is SavedTripSummary =>
        Boolean(item) &&
        typeof item.tripId === 'string' &&
        typeof item.origin === 'string' &&
        typeof item.destination === 'string' &&
        typeof item.date === 'string',
    );
  } catch {
    return [];
  }
}

export function saveTripSummary(summary: SavedTripSummary): SavedTripSummary[] {
  const existing = loadSavedTrips().filter((item) => item.tripId !== summary.tripId);
  const next = [summary, ...existing].slice(0, MAX_SAVED_TRIPS);
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // shortcut: localStorage may be full or disabled; ignore persistence failure cleanly
  }
  return next;
}
