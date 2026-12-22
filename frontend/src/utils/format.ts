import type { TransitFilter, TravelMode } from '../api/schemas';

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

export function formatTransitFilter(filter?: TransitFilter | null): string {
  if (filter === 'ALL') {
    return 'All trains (ICE/IC)';
  }
  return 'Regional / D-Ticket';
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

export function formatShortPlaceLabel(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return '';
  const primary = trimmed.split(',')[0]?.trim() || trimmed;
  return primary.replace(/\bHauptbahnhof\b/gi, 'Hbf');
}

export function formatTransitLegLabel(mode: string, lineName?: string | null): string {
  const trimmed = lineName?.trim();
  if (!trimmed) {
    return formatLegMode(mode);
  }
  switch (mode) {
    case 'BUS':
      return /^bus\b/i.test(trimmed) ? trimmed : `Bus ${trimmed}`;
    case 'TRAM':
      return /^(tram|str)\b/i.test(trimmed) ? trimmed : `Tram ${trimmed}`;
    case 'SUBWAY':
      return /^(subway|metro|u\s?\d)/i.test(trimmed) ? trimmed : `Subway ${trimmed}`;
    case 'FERRY':
      return /^ferry\b/i.test(trimmed) ? trimmed : `Ferry ${trimmed}`;
    default:
      return trimmed;
  }
}

export function formatStopEndpoint(name: string): string {
  const trimmed = name.trim();
  if (trimmed === 'START') return 'Origin';
  if (trimmed === 'END') return 'Destination';
  return trimmed;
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

export function removeTripSummary(tripId: string): SavedTripSummary[] {
  const next = loadSavedTrips().filter((item) => item.tripId !== tripId);
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // shortcut: localStorage may be disabled; ignore persistence failure cleanly
  }
  return next;
}

export function formatCuisine(raw?: string | null, maxTags = 2): string | null {
  if (!raw) return null;
  const parts = raw
    .split(/[;,/]/)
    .map((part) => part.trim())
    .filter(Boolean);
  if (parts.length === 0) return null;

  const formatted: string[] = [];
  const seen = new Set<string>();
  for (const part of parts) {
    const label = part
      .replace(/_/g, ' ')
      .replace(/\s+/g, ' ')
      .split(' ')
      .map((word) => (word ? word[0].toUpperCase() + word.slice(1).toLowerCase() : ''))
      .join(' ')
      .trim();
    if (!label) continue;
    const key = label.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    formatted.push(label);
    if (formatted.length >= maxTags) break;
  }

  return formatted.length > 0 ? formatted.join(' · ') : null;
}

const OSM_DAY_INDEX: Record<string, number> = {
  mo: 0,
  tu: 1,
  we: 2,
  th: 3,
  fr: 4,
  sa: 5,
  su: 6,
};

const DISPLAY_DAY_LABELS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] as const;

const TIME_SPEC_REGEX =
  /^\d{1,2}:\d{2}(?:\s*[-–]\s*\d{1,2}:\d{2}|\+)?(?:\s*,\s*\d{1,2}:\d{2}(?:\s*[-–]\s*\d{1,2}:\d{2}|\+)?)*$/;

function parseDaySelector(
  selector: string,
): { days: Set<number>; includesPh: boolean } | null {
  const days = new Set<number>();
  let includesPh = false;
  const tokens = selector
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);
  if (tokens.length === 0) return null;

  for (const token of tokens) {
    const lower = token.toLowerCase();
    if (lower === 'ph') {
      includesPh = true;
      continue;
    }
    const rangeMatch = /^([a-z]{2})\s*[-–]\s*([a-z]{2})$/.exec(lower);
    if (rangeMatch) {
      const start = OSM_DAY_INDEX[rangeMatch[1]];
      const end = OSM_DAY_INDEX[rangeMatch[2]];
      if (start === undefined || end === undefined) return null;
      let cur = start;
      for (let i = 0; i < 7; i += 1) {
        days.add(cur);
        if (cur === end) break;
        cur = (cur + 1) % 7;
      }
      continue;
    }
    const single = OSM_DAY_INDEX[lower];
    if (single !== undefined) {
      days.add(single);
      continue;
    }
    return null;
  }

  return { days, includesPh };
}

function normalizeTimeSpec(spec: string): string {
  return spec
    .replace(/\s*[-–]\s*/g, '–')
    .replace(/\s*,\s*/g, ', ')
    .trim();
}

function resolveOsmWeekday(isoDate?: string): number | null {
  if (!isoDate) return null;
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(isoDate.trim());
  if (!match) return null;
  const date = new Date(
    Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])),
  );
  if (Number.isNaN(date.getTime())) return null;
  return (date.getUTCDay() + 6) % 7;
}

export function formatOpeningHoursForDate(
  raw?: string | null,
  isoDate?: string,
  isPublicHoliday = false,
): { label: string; isClosed: boolean } | null {
  if (!raw) return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  if (trimmed === '24/7') {
    return { label: 'Open 24/7', isClosed: false };
  }

  const targetDay = resolveOsmWeekday(isoDate);
  const rules = trimmed
    .split(';')
    .map((r) => r.trim())
    .filter(Boolean);

  let phMatch: { isClosed: boolean; times: string } | null = null;
  let dayMatch: { isClosed: boolean; times: string } | null = null;

  for (const rule of rules) {
    const lowerRule = rule.toLowerCase();
    if (lowerRule === 'off' || lowerRule === 'closed') {
      dayMatch = { isClosed: true, times: '' };
      continue;
    }

    if (TIME_SPEC_REGEX.test(rule)) {
      dayMatch = { isClosed: false, times: normalizeTimeSpec(rule) };
      continue;
    }

    const splitMatch = /^([A-Za-z,\-\s–]+?)\s+(off|closed|\d{1,2}:\d{2}.*)$/i.exec(rule);
    if (!splitMatch) continue;

    const selector = parseDaySelector(splitMatch[1].trim());
    if (!selector) continue;

    const rawSpec = splitMatch[2].trim();
    const isClosed = /^(off|closed)$/i.test(rawSpec);
    if (!isClosed && !TIME_SPEC_REGEX.test(rawSpec)) {
      continue;
    }
    const times = isClosed ? '' : normalizeTimeSpec(rawSpec);

    if (isPublicHoliday && selector.includesPh) {
      phMatch = { isClosed, times };
    }
    if (targetDay !== null && selector.days.has(targetDay)) {
      dayMatch = { isClosed, times };
    }
  }

  if (isPublicHoliday && phMatch) {
    return phMatch.isClosed
      ? { label: 'Closed Holiday', isClosed: true }
      : { label: `Holiday: ${phMatch.times}`, isClosed: false };
  }

  if (dayMatch) {
    const dayPrefix = targetDay !== null ? DISPLAY_DAY_LABELS[targetDay] : 'Hours';
    return dayMatch.isClosed
      ? { label: `Closed ${dayPrefix}`, isClosed: true }
      : { label: `${dayPrefix}: ${dayMatch.times}`, isClosed: false };
  }

  return null;
}
