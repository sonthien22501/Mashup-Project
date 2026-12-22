import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import App from '../App';
import * as apiClient from '../api/client';
import { ApiError } from '../api/client';
import type { TripPlanResponse } from '../api/schemas';

vi.mock('react-leaflet', () => ({
  MapContainer: ({ children }: { children: ReactNode }) => (
    <div data-testid="mock-map">{children}</div>
  ),
  TileLayer: () => null,
  Marker: ({ children }: { children: ReactNode }) => (
    <div data-testid="mock-marker">{children}</div>
  ),
  Popup: ({ children }: { children: ReactNode }) => <div>{children}</div>,
  useMap: () => ({
    fitBounds: vi.fn(),
    setView: vi.fn(),
  }),
}));

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    planTrip: vi.fn(),
    refineTrip: vi.fn(),
    saveTrip: vi.fn(),
    deleteTrip: vi.fn(),
    getTripById: vi.fn(),
    getTripByCode: vi.fn(),
    autocompleteStations: vi.fn(),
    getSpotStory: vi.fn(),
  };
});

const mockedPlanTrip = vi.mocked(apiClient.planTrip);
const mockedRefineTrip = vi.mocked(apiClient.refineTrip);
const mockedSaveTrip = vi.mocked(apiClient.saveTrip);
const mockedDeleteTrip = vi.mocked(apiClient.deleteTrip);
const mockedGetTripById = vi.mocked(apiClient.getTripById);
const mockedGetTripByCode = vi.mocked(apiClient.getTripByCode);
const mockedAutocomplete = vi.mocked(apiClient.autocompleteStations);
const mockedGetSpotStory = vi.mocked(apiClient.getSpotStory);

const sampleTrip: TripPlanResponse = {
  tripId: '550e8400-e29b-41d4-a716-446655440000',
  saved: false,
  shortCode: null,
  origin: 'Hildesheim',
  destination: 'Goslar',
  date: '2026-12-10',
  status: 'COMPLETE',
  correlationId: 'corr-12345',
  destinationTimezone: 'Europe/Berlin',
  countryCode: 'DE',
  travelMode: 'BIKE_TRANSIT',
  targetLang: 'en',
  transit: {
    originStation: {
      id: 'de-1',
      name: 'Hildesheim Hbf',
      lat: 52.16,
      lon: 9.95,
      countryCode: 'DE',
      timezone: 'Europe/Berlin',
    },
    destinationStation: {
      id: 'de-2',
      name: 'Goslar Bahnhof',
      lat: 51.91,
      lon: 10.42,
      countryCode: 'DE',
      timezone: 'Europe/Berlin',
    },
    outbound: {
      departureTime: '2026-12-10T08:12:00+01:00',
      arrivalTime: '2026-12-10T08:51:00+01:00',
      durationMinutes: 39,
      transfers: 0,
      legs: [],
    },
    returnJourney: null,
    advisories: [],
  },
  weather: {
    timezone: 'Europe/Berlin',
    summary: 'Overcast with light showers',
    maxRainProbability: 65,
    avgTempC: 6.0,
    indoorRecommended: true,
    bikeRainAdvisory: 'Carry a rain jacket.',
    hourly: [],
  },
  holiday: null,
  places: [
    {
      id: 'p-sight',
      name: 'Imperial Palace',
      category: 'SIGHT',
      lat: 51.9026,
      lon: 10.4256,
      distanceMeters: 900,
      indoor: false,
      source: 'WIKIPEDIA',
      pageId: 3031865,
      wikiLang: 'de',
      rating: 4.7,
    },
    {
      id: 'p-museum',
      name: 'Rammelsberg Museum',
      category: 'MUSEUM',
      lat: 51.891,
      lon: 10.417,
      distanceMeters: 2100,
      indoor: true,
      source: 'WIKIPEDIA',
      pageId: 12345,
      wikiLang: 'de',
      rating: 4.8,
    },
    {
      id: 'p-rest',
      name: 'Brauhaus Goslar',
      category: 'RESTAURANT',
      lat: 51.906,
      lon: 10.428,
      distanceMeters: 700,
      indoor: true,
      source: 'OVERPASS',
      pageId: null,
      wikiLang: null,
      cuisine: 'German',
      rating: 4.5,
    },
    {
      id: 'p-cafe',
      name: 'Markt Café',
      category: 'CAFE',
      lat: 51.905,
      lon: 10.429,
      distanceMeters: 680,
      indoor: true,
      source: 'OVERPASS',
      pageId: null,
      wikiLang: null,
      cuisine: 'Bakery',
      rating: 4.6,
    },
  ],
  itinerary: {
    budgetEur: 45,
    totalEstimatedCostEur: 32,
    generationMode: 'LLM',
    summary: 'Historic Goslar route.',
    items: [
      {
        placeId: 'p-sight',
        title: 'Imperial Palace',
        category: 'SIGHT',
        startTime: '09:30',
        endTime: '11:00',
        estimatedCostEur: 12,
        indoor: false,
      },
    ],
  },
  warnings: [],
  createdAt: '2026-12-10T08:00:00Z',
};

describe('App integration', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.history.replaceState({}, '', '/');
    mockedPlanTrip.mockReset();
    mockedRefineTrip.mockReset();
    mockedSaveTrip.mockReset();
    mockedDeleteTrip.mockReset();
    mockedGetTripById.mockReset();
    mockedGetTripByCode.mockReset();
    mockedAutocomplete.mockReset();
    mockedGetSpotStory.mockReset();
    mockedAutocomplete.mockResolvedValue({
      query: '',
      stations: [],
      status: 'COMPLETE',
      warnings: [],
    });
    mockedGetSpotStory.mockResolvedValue({
      pageId: 3031865,
      title: 'Imperial Palace',
      wikiLang: 'de',
      targetLang: 'en',
      sourceUrl: 'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
      whyFamous: 'Seat of medieval emperors.',
      historyHighlights: ['Built in 1050.'],
      groundedSource: 'de.wikipedia.org',
      generationMode: 'LLM',
      fallbackUsed: false,
      status: 'COMPLETE',
      warnings: [],
    });
  });

  it('plans a trip, filters map categories (ALL/MUSEUM/DINING), and opens SpotStoryDrawer', async () => {
    const user = userEvent.setup();
    mockedPlanTrip.mockResolvedValueOnce(sampleTrip);

    render(<App />);

    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    expect(await screen.findByTestId('mock-map')).toBeInTheDocument();
    // 4 places + 1 destination station marker
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(5);

    const filterGroup = screen.getByRole('group', { name: /Map category filters/i });
    expect(within(filterGroup).getByRole('button', { name: /All\s*4/i })).toBeInTheDocument();
    expect(within(filterGroup).getByRole('button', { name: /Museums\s*1/i })).toBeInTheDocument();
    expect(within(filterGroup).getByRole('button', { name: /Dining\s*2/i })).toBeInTheDocument();

    await user.click(within(filterGroup).getByRole('button', { name: /Museums/i }));
    // 1 museum + 1 destination station marker
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(2);

    await user.click(within(filterGroup).getByRole('button', { name: /Dining/i }));
    // 2 dining (RESTAURANT + CAFE) + 1 destination station marker
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(3);

    await user.click(within(filterGroup).getByRole('button', { name: /All/i }));
    const detailsBtns = screen.getAllByRole('button', { name: /^Details$/i });
    await user.click(detailsBtns[0]);

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(await screen.findByText(/Seat of medieval emperors/i)).toBeInTheDocument();
  });

  it('displays structured ErrorResponse alert with correlationId when planTrip fails', async () => {
    const user = userEvent.setup();
    mockedPlanTrip.mockRejectedValueOnce(
      new ApiError(503, {
        code: 'SERVICE_UNAVAILABLE',
        message: 'Downstream itinerary service unavailable.',
        details: ['Circuit breaker open for itinerary-ai-service'],
        timestamp: '2026-12-10T08:00:00Z',
        correlationId: 'err-corr-999',
      }),
    );

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Downstream itinerary service unavailable.');
    expect(alert).toHaveTextContent('Circuit breaker open for itinerary-ai-service');
    expect(alert).toHaveTextContent('err-corr-999');
  });

  it('re-selecting the same saved trip calls getTripById twice', async () => {
    const user = userEvent.setup();
    window.localStorage.setItem(
      'trippulse_saved_trips_v1',
      JSON.stringify([
        {
          tripId: sampleTrip.tripId,
          origin: sampleTrip.origin,
          destination: sampleTrip.destination,
          date: sampleTrip.date,
          travelMode: sampleTrip.travelMode,
          createdAt: sampleTrip.createdAt,
        },
      ]),
    );
    mockedGetTripById.mockResolvedValue(sampleTrip);

    render(<App />);
    const trigger = screen.getByLabelText(/Load saved trip/i);
    expect(trigger).toHaveTextContent('Saved trips (1)');

    await user.click(trigger);
    await user.click(screen.getByRole('menuitem', { name: /Hildesheim → Goslar/i }));
    expect(await screen.findByTestId('mock-map')).toBeInTheDocument();
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();

    await user.click(trigger);
    await user.click(screen.getByRole('menuitem', { name: /Hildesheim → Goslar/i }));
    expect(mockedGetTripById).toHaveBeenCalledTimes(2);
    expect(mockedGetTripById).toHaveBeenNthCalledWith(
      1,
      sampleTrip.tripId,
      expect.any(AbortSignal),
    );
    expect(mockedGetTripById).toHaveBeenNthCalledWith(
      2,
      sampleTrip.tripId,
      expect.any(AbortSignal),
    );
  });

  it('aborts an overlapping trip request and ignores its late response', async () => {
    const user = userEvent.setup();
    const newerTrip: TripPlanResponse = {
      ...sampleTrip,
      tripId: '660e8400-e29b-41d4-a716-446655440001',
      destination: 'Salzburg',
      correlationId: 'corr-newer-999',
      itinerary: {
        ...sampleTrip.itinerary,
        summary: 'Fresh Salzburg route.',
      },
    };
    const staleTrip: TripPlanResponse = {
      ...sampleTrip,
      correlationId: 'corr-stale-111',
      itinerary: {
        ...sampleTrip.itinerary,
        summary: 'Stale Goslar route.',
      },
    };

    window.localStorage.setItem(
      'trippulse_saved_trips_v1',
      JSON.stringify([
        {
          tripId: newerTrip.tripId,
          origin: 'Wien',
          destination: 'Salzburg',
          date: newerTrip.date,
          travelMode: newerTrip.travelMode,
          createdAt: newerTrip.createdAt,
        },
      ]),
    );

    let firstSignal: AbortSignal | undefined;
    let resolveFirst!: (value: TripPlanResponse) => void;
    mockedPlanTrip.mockImplementationOnce((_req, signal) => {
      firstSignal = signal;
      return new Promise((resolve) => {
        resolveFirst = resolve;
      });
    });
    mockedGetTripById.mockResolvedValueOnce(newerTrip);

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    expect(mockedPlanTrip).toHaveBeenCalledTimes(1);

    const trigger = screen.getByLabelText(/Load saved trip/i);
    await user.click(trigger);
    await user.click(screen.getByRole('menuitem', { name: /Wien → Salzburg/i }));

    expect(firstSignal).toBeDefined();
    expect(firstSignal?.aborted).toBe(true);
    expect(await screen.findByText(/Fresh Salzburg route/i)).toBeInTheDocument();

    resolveFirst(staleTrip);
    await Promise.resolve();

    expect(screen.getByText(/Fresh Salzburg route/i)).toBeInTheDocument();
    expect(screen.queryByText(/Stale Goslar route/i)).not.toBeInTheDocument();
  });

  it('renders planned trip as Draft without header ID or auto-saving, then persists on explicit Save trip click', async () => {
    const user = userEvent.setup();
    const savedTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-7K4M2X',
    };
    mockedPlanTrip.mockResolvedValueOnce(sampleTrip);
    mockedSaveTrip.mockResolvedValueOnce(savedTrip);

    render(<App />);

    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    expect(await screen.findByText(/Draft/i)).toBeInTheDocument();
    expect(screen.queryByText(/ID:/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/Load saved trip/i)).not.toBeInTheDocument();

    const saveBtn = screen.getByRole('button', { name: /Save trip/i });
    await user.click(saveBtn);

    expect(mockedSaveTrip).toHaveBeenCalledTimes(1);
    expect(await screen.findByText(/Saved · TP-7K4M2X/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Copy code/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Copy link/i })).toBeInTheDocument();
    expect(window.location.search).toBe('?code=TP-7K4M2X');
    expect(screen.getByLabelText(/Load saved trip/i)).toBeInTheDocument();
  });

  it('loads a saved trip by code from the welcome input and from ?code= URL parameter on mount', async () => {
    const user = userEvent.setup();
    const savedTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-7K4M2X',
    };
    mockedGetTripByCode.mockResolvedValue(savedTrip);

    const { unmount } = render(<App />);

    const codeInput = screen.getByLabelText(/Trip code/i);
    await user.type(codeInput, 'tp-7k4m2x');
    await user.click(screen.getByRole('button', { name: /^Open$/i }));

    expect(mockedGetTripByCode).toHaveBeenCalledWith('tp-7k4m2x', expect.any(AbortSignal));
    expect(await screen.findByText(/Saved · TP-7K4M2X/i)).toBeInTheDocument();

    unmount();
    mockedGetTripByCode.mockClear();
    window.history.replaceState({}, '', '/?code=TP-7K4M2X');

    render(<App />);

    expect(await screen.findByText(/Saved · TP-7K4M2X/i)).toBeInTheDocument();
    expect(mockedGetTripByCode).toHaveBeenCalledWith('TP-7K4M2X', expect.any(AbortSignal));
  });

  it('renders Public Holiday banner when holiday is present and deletes saved trip with confirmation', async () => {
    const user = userEvent.setup();
    const holidayTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-XMAS26',
      date: '2026-12-25',
      holiday: {
        date: '2026-12-25',
        localName: 'Erster Weihnachtstag',
        name: 'Christmas Day',
        countryCode: 'DE',
        global: true,
        counties: null,
        advisory:
          'Public holiday in DE (Christmas Day / Erster Weihnachtstag) — many shops, museums, and restaurants may have reduced hours or be closed.',
      },
    };
    window.localStorage.setItem(
      'trippulse_saved_trips_v1',
      JSON.stringify([
        {
          tripId: holidayTrip.tripId,
          shortCode: holidayTrip.shortCode,
          origin: holidayTrip.origin,
          destination: holidayTrip.destination,
          date: holidayTrip.date,
          travelMode: holidayTrip.travelMode,
          createdAt: holidayTrip.createdAt,
        },
      ]),
    );
    window.history.replaceState({}, '', '/?code=TP-XMAS26');
    mockedGetTripByCode.mockResolvedValueOnce(holidayTrip);
    mockedDeleteTrip.mockResolvedValueOnce(undefined);

    render(<App />);

    expect(await screen.findByText(/Public Holiday Notice/i)).toBeInTheDocument();
    expect(
      screen.getAllByText(/Christmas Day \/ Erster Weihnachtstag/i).length,
    ).toBeGreaterThanOrEqual(1);

    await user.click(screen.getByRole('button', { name: /^Delete$/i }));
    expect(screen.getByText(/Delete\?/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /^Confirm$/i }));

    expect(mockedDeleteTrip).toHaveBeenCalledWith(holidayTrip.tripId);
    expect(await screen.findByText(/Saved trip deleted\./i)).toBeInTheDocument();
    expect(window.location.search).toBe('');
    expect(screen.queryByLabelText(/Load saved trip/i)).not.toBeInTheDocument();
  });

  it('adds a museum manually to the timeline, marks saved=false, and calls refineTrip with pinnedPlaceIds', async () => {
    const user = userEvent.setup();
    const savedTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-EDIT01',
    };
    const refinedTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: false,
      shortCode: null,
      itinerary: {
        ...sampleTrip.itinerary,
        summary: 'Refined museum-first itinerary.',
        totalEstimatedCostEur: 8,
        items: [
          {
            placeId: 'p-museum',
            title: 'Rammelsberg Museum',
            category: 'MUSEUM',
            startTime: '09:30',
            endTime: '10:45',
            estimatedCostEur: 8,
            indoor: true,
          },
        ],
      },
    };
    mockedPlanTrip.mockResolvedValueOnce(savedTrip);
    mockedRefineTrip.mockResolvedValueOnce(refinedTrip);

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    expect(await screen.findByText(/Saved · TP-EDIT01/i)).toBeInTheDocument();

    const addButtons = screen.getAllByRole('button', { name: /\+ Add/i });
    await user.click(addButtons[0]);

    // Added stop appears in timeline and trip reverts to Draft
    expect(await screen.findByText(/^Draft$/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Remove Rammelsberg Museum/i })).toBeInTheDocument();
    // Spend updated from 12 (Imperial Palace) -> 12 + 8 (Rammelsberg Museum) = 20,00
    expect(screen.getByText(/20,00/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /More museums/i }));
    expect(mockedRefineTrip).toHaveBeenCalledWith(
      expect.objectContaining({
        pinnedPlaceIds: expect.arrayContaining(['p-museum']),
        customInstruction: 'More museums',
      }),
      expect.any(AbortSignal),
    );
    expect(await screen.findByText(/Refined museum-first itinerary\./i)).toBeInTheDocument();
  });

  it('preserves original first stop start time when moving stop #2 above stop #1', async () => {
    const user = userEvent.setup();
    const twoStopTrip: TripPlanResponse = {
      ...sampleTrip,
      itinerary: {
        ...sampleTrip.itinerary,
        items: [
          {
            placeId: 'p-sight',
            title: 'Imperial Palace',
            category: 'SIGHT',
            startTime: '09:30',
            endTime: '10:45',
            estimatedCostEur: 12,
            indoor: false,
          },
          {
            placeId: 'p-museum',
            title: 'Rammelsberg Museum',
            category: 'MUSEUM',
            startTime: '11:00',
            endTime: '12:15',
            estimatedCostEur: 8,
            indoor: true,
          },
        ],
      },
    };
    mockedPlanTrip.mockResolvedValueOnce(twoStopTrip);

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    expect(await screen.findByText(/09:30–10:45/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Move Rammelsberg Museum up/i }));

    // Reordered first stop should stay anchored at 09:30 (not shift to 11:00)
    expect(await screen.findByText(/09:30–10:45/)).toBeInTheDocument();
    expect(screen.getByText(/11:00–12:15/)).toBeInTheDocument();
    const museumRow = screen.getByRole('button', { name: /Remove Rammelsberg Museum/i }).closest('li');
    expect(museumRow).toHaveTextContent('09:30–10:45');
  });

  it('does not show Copied confirmation when clipboard write fails', async () => {
    const user = userEvent.setup();
    const savedTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-COPY01',
    };
    mockedPlanTrip.mockResolvedValueOnce(savedTrip);

    const writeTextMock = vi.fn().mockRejectedValueOnce(new Error('Permission denied'));
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText: writeTextMock },
      configurable: true,
    });

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    await user.click(await screen.findByRole('button', { name: /Copy code/i }));

    expect(writeTextMock).toHaveBeenCalledWith('TP-COPY01');
    expect(screen.queryByRole('button', { name: /Copied/i })).not.toBeInTheDocument();
  });

  it('keeps Saved trips trigger compact for very long trip names and closes popover on Escape or outside click', async () => {
    const user = userEvent.setup();
    const longOrigin = 'Hildesheim Hbf, Landkreis Hildesheim';
    const longDest = 'Hamburg Hauptbahnhof Süd';
    window.localStorage.setItem(
      'trippulse_saved_trips_v1',
      JSON.stringify([
        {
          tripId: sampleTrip.tripId,
          shortCode: 'TP-LONG01',
          origin: longOrigin,
          destination: longDest,
          date: sampleTrip.date,
          travelMode: sampleTrip.travelMode,
          createdAt: sampleTrip.createdAt,
        },
      ]),
    );

    render(<App />);
    const trigger = screen.getByLabelText(/Load saved trip/i);
    expect(trigger.textContent?.trim()).toBe('Saved trips (1)');
    expect(trigger).toHaveAttribute('aria-haspopup', 'menu');
    expect(trigger).toHaveAttribute('aria-expanded', 'false');

    await user.click(trigger);
    expect(trigger).toHaveAttribute('aria-expanded', 'true');
    const menuItem = screen.getByRole('menuitem', { name: /Hildesheim Hbf/i });
    expect(menuItem.querySelector('[title]')).toHaveAttribute(
      'title',
      `${longOrigin} → ${longDest}`,
    );

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(trigger).toHaveAttribute('aria-expanded', 'false');

    await user.click(trigger);
    expect(screen.getByRole('menu')).toBeInTheDocument();
    await user.click(document.body);
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });

  it('shortens verbose route heading while keeping full origin and destination in tooltip', async () => {
    const verboseOrigin = 'Blauer Kamp, Landkreis Hildesheim';
    const verboseDest = 'Hannover Hauptbahnhof, Region Hannover';
    const verboseTrip: TripPlanResponse = {
      ...sampleTrip,
      saved: true,
      shortCode: 'TP-VERB01',
      origin: verboseOrigin,
      destination: verboseDest,
    };
    window.history.replaceState({}, '', '/?code=TP-VERB01');
    mockedGetTripByCode.mockResolvedValueOnce(verboseTrip);

    render(<App />);

    const heading = await screen.findByRole('heading', {
      level: 2,
      name: 'Blauer Kamp → Hannover Hbf',
    });
    expect(heading).toHaveAttribute('title', `${verboseOrigin} → ${verboseDest}`);
  });

  it('renders two-band parallel workspace with synced map and Explore Places filters', async () => {
    const user = userEvent.setup();
    mockedPlanTrip.mockResolvedValueOnce(sampleTrip);

    render(<App />);
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    expect(await screen.findByTestId('mock-map')).toBeInTheDocument();

    // Row 1 and Row 2 bands are distinct
    const mapFilterGroup = screen.getByRole('group', { name: /Map category filters/i });
    const placesFilterGroup = screen.getByRole('group', { name: /Places category filters/i });
    expect(screen.getByRole('heading', { level: 2, name: /Live Categorized Map/i })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: /Explore Places/i })).toBeInTheDocument();

    // Day-Trip Timeline and Explore Places share the Row 2 planning-workspace wrapper
    const planningWorkspace = screen.getByTestId('planning-workspace');
    expect(within(planningWorkspace).getByRole('heading', { name: /Day-Trip Timeline/i })).toBeInTheDocument();
    expect(within(planningWorkspace).getByRole('heading', { name: /Explore Places/i })).toBeInTheDocument();

    // Clicking Museums in Places category filters syncs the filter to the map above
    await user.click(within(placesFilterGroup).getByRole('button', { name: /Museums/i }));
    expect(within(placesFilterGroup).getByRole('button', { name: /Museums/i })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(within(mapFilterGroup).getByRole('button', { name: /Museums/i })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    // 1 museum + 1 destination station marker
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(2);
    expect(within(planningWorkspace).getAllByRole('article')).toHaveLength(1);
  });
});
