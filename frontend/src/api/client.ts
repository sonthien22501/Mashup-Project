import { z } from 'zod';
import {
  ErrorResponseSchema,
  SpotStoryResponseSchema,
  StationSearchResponseSchema,
  TripPlanResponseSchema,
  type ErrorResponse,
  type RefineTripRequest,
  type SpotStoryResponse,
  type StationSearchResponse,
  type TripPlanRequest,
  type TripPlanResponse,
} from './schemas';

const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(
  /\/$/,
  '',
);

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: string[];
  readonly timestamp: string;
  readonly correlationId: string;

  constructor(status: number, body: ErrorResponse) {
    super(body.message);
    this.name = 'ApiError';
    this.status = status;
    this.code = body.code;
    this.details = body.details;
    this.timestamp = body.timestamp;
    this.correlationId = body.correlationId;
  }
}

function generateCorrelationId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `tp-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
}

async function requestJson<T>(
  path: string,
  schema: z.ZodType<T, z.ZodTypeDef, unknown>,
  init: RequestInit = {},
): Promise<T> {
  const correlationId = generateCorrelationId();
  const headers = new Headers(init.headers);
  headers.set('X-Correlation-ID', correlationId);
  if (init.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers,
  });

  const text = await response.text();
  let rawJson: unknown = null;
  if (text) {
    try {
      rawJson = JSON.parse(text);
    } catch {
      rawJson = null;
    }
  }

  if (!response.ok) {
    const parsedErr = ErrorResponseSchema.safeParse(rawJson);
    if (parsedErr.success) {
      throw new ApiError(response.status, parsedErr.data);
    }
    throw new ApiError(response.status, {
      code: `HTTP_${response.status}`,
      message:
        typeof text === 'string' && text.trim().length > 0 && rawJson === null
          ? text.trim().slice(0, 200)
          : `Request failed with status ${response.status}.`,
      details: [],
      timestamp: new Date().toISOString(),
      correlationId: response.headers.get('X-Correlation-ID') ?? correlationId,
    });
  }

  const parsed = schema.safeParse(rawJson);
  if (!parsed.success) {
    throw new ApiError(502, {
      code: 'INVALID_RESPONSE_SCHEMA',
      message: 'API gateway returned a payload that does not match the OpenAPI contract.',
      details: parsed.error.issues.map(
        (issue) => `${issue.path.join('.') || 'root'}: ${issue.message}`,
      ),
      timestamp: new Date().toISOString(),
      correlationId: response.headers.get('X-Correlation-ID') ?? correlationId,
    });
  }

  return parsed.data;
}

export function planTrip(
  req: TripPlanRequest,
  signal?: AbortSignal,
): Promise<TripPlanResponse> {
  return requestJson('/api/v1/trips/plan', TripPlanResponseSchema, {
    method: 'POST',
    body: JSON.stringify(req),
    signal,
  });
}

export function refineTrip(
  req: RefineTripRequest,
  signal?: AbortSignal,
): Promise<TripPlanResponse> {
  return requestJson('/api/v1/trips/refine', TripPlanResponseSchema, {
    method: 'POST',
    body: JSON.stringify(req),
    signal,
  });
}

export function saveTrip(
  trip: TripPlanResponse,
  signal?: AbortSignal,
): Promise<TripPlanResponse> {
  const payload = {
    origin: trip.origin,
    destination: trip.destination,
    date: trip.date,
    destinationTimezone: trip.destinationTimezone,
    countryCode: trip.countryCode,
    travelMode: trip.travelMode,
    targetLang: trip.targetLang,
    transit: trip.transit ?? null,
    weather: trip.weather ?? null,
    holiday: trip.holiday ?? null,
    places: trip.places,
    itinerary: trip.itinerary,
    status: trip.status,
    warnings: trip.warnings,
  };
  return requestJson('/api/v1/trips/save', TripPlanResponseSchema, {
    method: 'POST',
    body: JSON.stringify(payload),
    signal,
  });
}

export function getTripById(
  tripId: string,
  signal?: AbortSignal,
): Promise<TripPlanResponse> {
  return requestJson(
    `/api/v1/trips/${encodeURIComponent(tripId)}`,
    TripPlanResponseSchema,
    { method: 'GET', signal },
  );
}

export function getTripByCode(
  shortCode: string,
  signal?: AbortSignal,
): Promise<TripPlanResponse> {
  return requestJson(
    `/api/v1/trips/code/${encodeURIComponent(shortCode.trim())}`,
    TripPlanResponseSchema,
    { method: 'GET', signal },
  );
}

export async function deleteTrip(
  tripId: string,
  signal?: AbortSignal,
): Promise<void> {
  const correlationId = generateCorrelationId();
  const headers = new Headers({ 'X-Correlation-ID': correlationId });
  const response = await fetch(
    `${API_BASE}/api/v1/trips/${encodeURIComponent(tripId)}`,
    {
      method: 'DELETE',
      headers,
      signal,
    },
  );

  if (response.ok) {
    return;
  }

  const text = await response.text();
  let rawJson: unknown = null;
  if (text) {
    try {
      rawJson = JSON.parse(text);
    } catch {
      rawJson = null;
    }
  }
  const parsedErr = ErrorResponseSchema.safeParse(rawJson);
  if (parsedErr.success) {
    throw new ApiError(response.status, parsedErr.data);
  }
  throw new ApiError(response.status, {
    code: `HTTP_${response.status}`,
    message:
      typeof text === 'string' && text.trim().length > 0 && rawJson === null
        ? text.trim().slice(0, 200)
        : `Request failed with status ${response.status}.`,
    details: [],
    timestamp: new Date().toISOString(),
    correlationId: response.headers.get('X-Correlation-ID') ?? correlationId,
  });
}

export function autocompleteStations(
  query: string,
  limit = 5,
  signal?: AbortSignal,
): Promise<StationSearchResponse> {
  const params = new URLSearchParams({
    query,
    limit: String(limit),
  });
  return requestJson(
    `/api/v1/trips/stations?${params.toString()}`,
    StationSearchResponseSchema,
    { method: 'GET', signal },
  );
}

export function getSpotStory(
  params: {
    pageId: number;
    wikiLang: string;
    targetLang?: string;
    placeName?: string;
  },
  signal?: AbortSignal,
): Promise<SpotStoryResponse> {
  const query = new URLSearchParams({
    wikiLang: params.wikiLang,
    targetLang: params.targetLang ?? 'en',
  });
  if (params.placeName) {
    query.set('placeName', params.placeName);
  }
  return requestJson(
    `/api/v1/trips/spots/${encodeURIComponent(String(params.pageId))}/story?${query.toString()}`,
    SpotStoryResponseSchema,
    { method: 'GET', signal },
  );
}
