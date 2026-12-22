import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ApiError,
  autocompleteStations,
  deleteTrip,
  getSpotStory,
  getTripByCode,
  getTripById,
  planTrip,
  saveTrip,
} from './client';
import type { TripPlanRequest, TripPlanResponse } from './schemas';

const baseRequest: TripPlanRequest = {
  origin: 'Hildesheim',
  destination: 'Goslar',
  date: '2026-12-10',
  startTime: '08:00',
  endTime: '18:00',
  travelMode: 'BIKE_TRANSIT',
  targetLang: 'en',
  budgetEur: 45,
  interests: ['history', 'cafe'],
};

const completeTripResponse: TripPlanResponse = {
  tripId: '550e8400-e29b-41d4-a716-446655440000',
  saved: false,
  shortCode: null,
  origin: 'Hildesheim',
  destination: 'Goslar',
  date: '2026-12-10',
  status: 'COMPLETE',
  correlationId: '7f8c2a1b-4d3e-4a9b-8c1d-2e3f4a5b6c7d',
  destinationTimezone: 'Europe/Berlin',
  countryCode: 'DE',
  travelMode: 'BIKE_TRANSIT',
  targetLang: 'en',
  transit: {
    originStation: {
      id: 'de-DELFI_de:03254:9922',
      name: 'Hildesheim Hauptbahnhof',
      lat: 52.160625,
      lon: 9.953497,
      countryCode: 'DE',
      timezone: 'Europe/Berlin',
      modes: ['REGIONAL_RAIL'],
    },
    destinationStation: {
      id: 'de-DELFI_de:03153:100',
      name: 'Goslar Bahnhof',
      lat: 51.9114,
      lon: 10.422,
      countryCode: 'DE',
      timezone: 'Europe/Berlin',
      modes: ['REGIONAL_RAIL'],
    },
    outbound: {
      departureTime: '2026-12-10T08:12:00+01:00',
      arrivalTime: '2026-12-10T08:51:00+01:00',
      durationMinutes: 39,
      transfers: 0,
      legs: [
        {
          mode: 'REGIONAL_RAIL',
          lineName: 'RE10',
          operatorName: 'erixx',
          headsign: 'Bad Harzburg',
          fromName: 'Hildesheim Hbf',
          toName: 'Goslar Bahnhof',
          departureTime: '2026-12-10T08:12:00+01:00',
          arrivalTime: '2026-12-10T08:51:00+01:00',
          platform: '3',
          cancelled: false,
        },
      ],
    },
    returnJourney: {
      departureTime: '2026-12-10T17:08:00+01:00',
      arrivalTime: '2026-12-10T17:48:00+01:00',
      durationMinutes: 40,
      transfers: 0,
      legs: [],
    },
    advisories: [],
  },
  weather: {
    timezone: 'Europe/Berlin',
    summary: 'Light rain expected in the afternoon',
    maxRainProbability: 70,
    avgTempC: 6.5,
    indoorRecommended: true,
    bikeRainAdvisory: 'Rain chance exceeds 60% — pack rain gear or switch to Walk + Transit.',
    hourly: [
      {
        time: '2026-12-10T09:00',
        temperatureC: 5.8,
        precipitationProbability: 30,
        weatherCode: 3,
      },
      {
        time: '2026-12-10T14:00',
        temperatureC: 7.2,
        precipitationProbability: 70,
        weatherCode: 61,
      },
    ],
  },
  holiday: null,
  places: [
    {
      id: 'wiki-3031865',
      name: 'Imperial Palace of Goslar',
      category: 'SIGHT',
      lat: 51.9026,
      lon: 10.4256,
      distanceMeters: 1100,
      indoor: false,
      source: 'WIKIPEDIA',
      pageId: 3031865,
      wikiLang: 'de',
      summary: 'Historic Romanesque palace built in the 11th century.',
      thumbnailUrl: 'https://upload.wikimedia.org/example.jpg',
      sourceUrl: 'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
      rating: 4.7,
      reviewCount: 412,
      priceLevel: '€',
      cuisine: null,
      openingHours: '10:00–17:00',
      reviewSnippets: ['Stunning imperial hall'],
    },
  ],
  itinerary: {
    budgetEur: 45,
    totalEstimatedCostEur: 28.5,
    generationMode: 'LLM',
    summary: 'Compact medieval Harz day trip.',
    weatherAdvisory: 'Prioritize indoor stops after 13:00.',
    bikeAdvisory: 'Bring a rain shell for the afternoon ride.',
    items: [
      {
        placeId: 'wiki-3031865',
        title: 'Imperial Palace of Goslar',
        category: 'SIGHT',
        startTime: '09:30',
        endTime: '11:00',
        estimatedCostEur: 12,
        indoor: false,
        rationale: 'Morning dry window.',
      },
    ],
  },
  warnings: [],
  createdAt: '2026-12-10T08:00:00Z',
};

describe('api-gateway client', () => {
  const fetchMock = vi.fn<typeof fetch>();

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('planTrip sends POST with JSON body and X-Correlation-ID and parses COMPLETE response', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(completeTripResponse), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const result = await planTrip(baseRequest);

    expect(result).toEqual(completeTripResponse);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/v1\/trips\/plan$/);
    expect(init?.method).toBe('POST');
    const headers = new Headers(init?.headers);
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(headers.get('X-Correlation-ID')).toBeTruthy();
    expect(JSON.parse(String(init?.body))).toEqual(baseRequest);
  });

  it('planTrip parses PARTIAL response with null transit, null weather, and warnings', async () => {
    const partialResponse = {
      ...completeTripResponse,
      status: 'PARTIAL',
      transit: null,
      weather: null,
      warnings: [
        {
          service: 'mobility-service',
          code: 'TRANSIT_DEGRADED',
          message: 'Mobility service timed out.',
          fallbackUsed: true,
        },
        {
          service: 'context-service',
          code: 'WEATHER_DEGRADED',
          message: 'Weather unavailable.',
          fallbackUsed: true,
        },
      ],
    };

    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(partialResponse), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const result = await planTrip(baseRequest);

    expect(result.status).toBe('PARTIAL');
    expect(result.transit).toBeNull();
    expect(result.weather).toBeNull();
    expect(result.warnings).toHaveLength(2);
  });

  it('planTrip throws structured ApiError on 400 and 503 ErrorResponse envelopes', async () => {
    const badRequestBody = {
      code: 'VALIDATION_ERROR',
      message: 'Request validation failed.',
      details: ['budgetEur: must be >= 0'],
      timestamp: '2026-12-10T08:00:00Z',
      correlationId: 'corr-400',
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(badRequestBody), {
        status: 400,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    await expect(planTrip(baseRequest)).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      message: 'Request validation failed.',
      details: ['budgetEur: must be >= 0'],
      correlationId: 'corr-400',
    });

    const unavailableBody = {
      code: 'SERVICE_UNAVAILABLE',
      message: 'Itinerary AI service unavailable.',
      details: [],
      timestamp: '2026-12-10T08:00:00Z',
      correlationId: 'corr-503',
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(unavailableBody), {
        status: 503,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    try {
      await planTrip(baseRequest);
      throw new Error('Expected ApiError');
    } catch (err) {
      expect(err).toBeInstanceOf(ApiError);
      const apiErr = err as ApiError;
      expect(apiErr.status).toBe(503);
      expect(apiErr.correlationId).toBe('corr-503');
    }
  });

  it('autocompleteStations queries GET /api/v1/trips/stations with encoded query and limit', async () => {
    const payload = {
      query: 'Hildesheim',
      stations: [
        {
          id: 'de-DELFI_de:03254:9922',
          name: 'Hildesheim Hauptbahnhof',
          lat: 52.160625,
          lon: 9.953497,
          countryCode: 'DE',
          timezone: 'Europe/Berlin',
          modes: ['REGIONAL_RAIL'],
        },
      ],
      status: 'COMPLETE',
      warnings: [],
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(payload), { status: 200 }),
    );

    const result = await autocompleteStations('Hildesheim', 5);
    expect(result.stations).toHaveLength(1);
    expect(String(fetchMock.mock.calls[0][0])).toMatch(
      /\/api\/v1\/trips\/stations\?query=Hildesheim&limit=5$/,
    );
  });

  it('getSpotStory queries GET /api/v1/trips/spots/{pageId}/story with wikiLang, targetLang, placeName', async () => {
    const story = {
      pageId: 3031865,
      title: 'Kaiserpfalz Goslar',
      wikiLang: 'de',
      targetLang: 'en',
      thumbnailUrl: 'https://upload.wikimedia.org/example.jpg',
      sourceUrl: 'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
      whyFamous: 'Medieval seat of German emperors.',
      historyHighlights: ['Built under Henry III in the 11th century.'],
      visitorTip: 'Allow 60 minutes for the imperial hall.',
      groundedSource: 'de.wikipedia.org',
      generationMode: 'LLM',
      fallbackUsed: false,
      status: 'COMPLETE',
      warnings: [],
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(story), { status: 200 }),
    );

    const result = await getSpotStory({
      pageId: 3031865,
      wikiLang: 'de',
      targetLang: 'en',
      placeName: 'Kaiserpfalz',
    });

    expect(result.whyFamous).toBe('Medieval seat of German emperors.');
    const calledUrl = String(fetchMock.mock.calls[0][0]);
    expect(calledUrl).toContain('/api/v1/trips/spots/3031865/story?');
    expect(calledUrl).toContain('wikiLang=de');
    expect(calledUrl).toContain('targetLang=en');
    expect(calledUrl).toContain('placeName=Kaiserpfalz');
  });

  it('getTripById calls GET /api/v1/trips/{tripId} and throws ApiError(404) when missing', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(completeTripResponse), { status: 200 }),
    );
    const found = await getTripById(completeTripResponse.tripId);
    expect(found.tripId).toBe(completeTripResponse.tripId);
    expect(String(fetchMock.mock.calls[0][0])).toMatch(
      /\/api\/v1\/trips\/550e8400-e29b-41d4-a716-446655440000$/,
    );

    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          code: 'NOT_FOUND',
          message: 'Trip not found.',
          details: [],
          timestamp: '2026-12-10T08:00:00Z',
          correlationId: 'corr-404',
        }),
        { status: 404 },
      ),
    );
    await expect(getTripById('missing-id')).rejects.toMatchObject({
      name: 'ApiError',
      status: 404,
      code: 'NOT_FOUND',
    });
  });

  it('saveTrip sends POST /api/v1/trips/save and returns saved response with shortCode', async () => {
    const savedResponse: TripPlanResponse = {
      ...completeTripResponse,
      saved: true,
      shortCode: 'TP-7K4M2X',
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(savedResponse), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const result = await saveTrip(completeTripResponse);

    expect(result.saved).toBe(true);
    expect(result.shortCode).toBe('TP-7K4M2X');
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/v1\/trips\/save$/);
    expect(init?.method).toBe('POST');
    const sent = JSON.parse(String(init?.body));
    expect(sent.origin).toBe('Hildesheim');
    expect(sent.places).toHaveLength(1);
    expect(sent.itinerary.budgetEur).toBe(45);
  });

  it('getTripByCode calls GET /api/v1/trips/code/{shortCode} with trimmed code', async () => {
    const savedResponse: TripPlanResponse = {
      ...completeTripResponse,
      saved: true,
      shortCode: 'TP-7K4M2X',
    };
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify(savedResponse), { status: 200 }),
    );

    const found = await getTripByCode(' TP-7K4M2X ');
    expect(found.saved).toBe(true);
    expect(found.shortCode).toBe('TP-7K4M2X');
    expect(String(fetchMock.mock.calls[0][0])).toMatch(
      /\/api\/v1\/trips\/code\/TP-7K4M2X$/,
    );
  });

  it('deleteTrip calls DELETE /api/v1/trips/{tripId}, resolves on 204, and throws ApiError on 404', async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));

    await expect(deleteTrip('550e8400-e29b-41d4-a716-446655440000')).resolves.toBeUndefined();
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/v1\/trips\/550e8400-e29b-41d4-a716-446655440000$/);
    expect(init?.method).toBe('DELETE');

    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          code: 'GATEWAY_NOT_FOUND',
          message: 'Trip not found.',
          details: [],
          timestamp: '2026-12-10T08:00:00Z',
          correlationId: 'corr-del-404',
        }),
        { status: 404 },
      ),
    );
    await expect(deleteTrip('missing-id')).rejects.toMatchObject({
      name: 'ApiError',
      status: 404,
      code: 'GATEWAY_NOT_FOUND',
    });
  });
});
