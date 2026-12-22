import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { SearchBar } from './SearchBar';
import { PartialWarningBanner } from './PartialWarningBanner';
import { TransitWeatherPanel } from './TransitWeatherPanel';
import { ItineraryPanel } from './ItineraryPanel';
import { TripMap } from './TripMap';
import type { ItinerarySummary, JourneySummary, Place, WeatherSummary } from '../api/schemas';
import {
  formatShortPlaceLabel,
  formatStopEndpoint,
  formatTransitLegLabel,
} from '../utils/format';
import * as apiClient from '../api/client';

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
    autocompleteStations: vi.fn(),
  };
});

const mockedAutocomplete = vi.mocked(apiClient.autocompleteStations);

describe('Planner Panels', () => {
  beforeEach(() => {
    mockedAutocomplete.mockReset();
    mockedAutocomplete.mockResolvedValue({
      query: 'Hi',
      stations: [
        {
          id: 'de-1',
          name: 'Hildesheim Hauptbahnhof',
          lat: 52.1606,
          lon: 9.9535,
          countryCode: 'DE',
          timezone: 'Europe/Berlin',
          modes: ['REGIONAL_RAIL'],
        },
      ],
      status: 'COMPLETE',
      warnings: [],
    });
  });

  it('SearchBar renders fields, presets, triggers autocomplete, and submits BIKE_TRANSIT request', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();

    render(<SearchBar isLoading={false} onSubmit={onSubmit} />);

    expect(screen.getByRole('button', { name: /Hildesheim → Goslar/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Wien → Salzburg/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Amsterdam → Utrecht/i })).toBeInTheDocument();

    const originInput = screen.getByLabelText(/Origin/i);
    await user.clear(originInput);
    await user.type(originInput, 'Hil');

    await waitFor(() => {
      expect(mockedAutocomplete).toHaveBeenCalledWith('Hil', 5, expect.any(AbortSignal));
    });
    expect(await screen.findByText('Hildesheim Hauptbahnhof')).toBeInTheDocument();

    await user.click(screen.getByText('Hildesheim Hauptbahnhof'));

    const destinationInput = screen.getByLabelText(/Destination/i);
    await user.clear(destinationInput);
    await user.type(destinationInput, 'Goslar');

    expect(screen.getByRole('button', { name: /On foot/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /By bike/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /By car/i })).toBeInTheDocument();
    expect(screen.queryByText(/WALK_TRANSIT|BIKE_TRANSIT|CAR_TRANSIT/)).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /By bike/i }));
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    expect(onSubmit).toHaveBeenCalledTimes(1);
    expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({
        origin: 'Hildesheim Hauptbahnhof',
        destination: 'Goslar',
        travelMode: 'BIKE_TRANSIT',
        targetLang: 'en',
      }),
    );
  });

  it('PartialWarningBanner renders warnings for PARTIAL and nothing for COMPLETE without warnings', () => {
    const { container, rerender } = render(
      <PartialWarningBanner status="COMPLETE" warnings={[]} />,
    );
    expect(container).toBeEmptyDOMElement();

    rerender(
      <PartialWarningBanner
        status="PARTIAL"
        warnings={[
          {
            service: 'mobility-service',
            code: 'TRANSIT_DEGRADED',
            message: 'Transitous timed out.',
            fallbackUsed: true,
          },
          {
            service: 'context-service',
            code: 'PLACES_UNAVAILABLE',
            message: 'Using Wikipedia POIs only.',
            fallbackUsed: true,
          },
        ]}
      />,
    );

    expect(screen.getByText(/Partial Plan/i)).toBeInTheDocument();
    expect(screen.getByText(/mobility-service/i)).toBeInTheDocument();
    expect(screen.getByText(/TRANSIT_DEGRADED/i)).toBeInTheDocument();
    expect(screen.getByText(/Transitous timed out\./i)).toBeInTheDocument();
    expect(screen.getByText(/Using Wikipedia POIs only\./i)).toBeInTheDocument();
  });

  it('TransitWeatherPanel shows RE10 legs, timezone selector, bike rain advisory, and handles null transit/weather', async () => {
    const user = userEvent.setup();
    const transit: JourneySummary = {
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
        legs: [
          {
            mode: 'REGIONAL_RAIL',
            lineName: 'RE10',
            operatorName: 'erixx',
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
    };

    const weather: WeatherSummary = {
      timezone: 'Europe/Berlin',
      summary: 'Light afternoon rain',
      maxRainProbability: 75,
      avgTempC: 6.2,
      indoorRecommended: true,
      bikeRainAdvisory: 'Rain risk 75% — bring waterproof gear for cycling.',
      hourly: [],
    };

    const { rerender } = render(
      <TransitWeatherPanel
        transit={transit}
        weather={weather}
        travelMode="BIKE_TRANSIT"
        countryCode="DE"
        destinationTimezone="Europe/Berlin"
        bikeAdvisory="Switch longer rides to walking if rain intensifies."
      />,
    );

    expect(screen.getAllByText(/RE10/).length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText(/By bike/i)).toBeInTheDocument();
    expect(screen.queryByText(/BIKE_TRANSIT|WALK_TRANSIT/)).not.toBeInTheDocument();
    expect(screen.queryByText(/DE · Europe\/Berlin/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Local TZ/i)).not.toBeInTheDocument();
    expect(screen.getByText(/Pl\. 3/i)).toBeInTheDocument();
    expect(screen.getByText(/Indoor Recommended/i)).toBeInTheDocument();

    const tzSelect = screen.getByLabelText(/Display timezone/i) as HTMLSelectElement;
    expect(tzSelect.value).toBe('destination');
    expect(screen.getByText('08:12')).toBeInTheDocument();
    expect(screen.getByText('17:08')).toBeInTheDocument();

    await user.selectOptions(tzSelect, 'Europe/London');
    expect(screen.getByText('07:12')).toBeInTheDocument();
    expect(screen.getByText('07:51')).toBeInTheDocument();
    expect(screen.getByText('16:08')).toBeInTheDocument();

    expect(
      screen.getByText(/Rain risk 75% — bring waterproof gear for cycling\./i),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/Switch longer rides to walking if rain intensifies\./i),
    ).toBeInTheDocument();

    rerender(
      <TransitWeatherPanel
        transit={null}
        weather={null}
        travelMode="WALK_TRANSIT"
        countryCode="AT"
        destinationTimezone="Europe/Vienna"
      />,
    );

    expect(screen.getByText(/Transit data unavailable/i)).toBeInTheDocument();
    expect(screen.getByText(/Weather forecast unavailable/i)).toBeInTheDocument();
  });

  it('ItineraryPanel renders items, formatted EUR budget, and emits onSelectPlaceId', async () => {
    const user = userEvent.setup();
    const onSelectPlaceId = vi.fn();
    const itinerary: ItinerarySummary = {
      budgetEur: 45,
      totalEstimatedCostEur: 28.5,
      generationMode: 'LLM',
      summary: 'Balanced medieval walk.',
      weatherAdvisory: 'Stay indoors after 14:00.',
      items: [
        {
          placeId: 'wiki-3031865',
          title: 'Imperial Palace of Goslar',
          category: 'SIGHT',
          startTime: '09:30',
          endTime: '11:00',
          estimatedCostEur: 12,
          indoor: false,
          rationale: 'Dry morning window.',
        },
        {
          placeId: 'osm-99',
          title: 'Café Altstadt',
          category: 'CAFE',
          startTime: '11:15',
          endTime: '12:00',
          estimatedCostEur: 16.5,
          indoor: true,
          rationale: 'Warm lunch break.',
        },
      ],
    };

    const { rerender } = render(
      <ItineraryPanel itinerary={itinerary} onSelectPlaceId={onSelectPlaceId} />,
    );

    expect(screen.getByText(/Imperial Palace of Goslar/)).toBeInTheDocument();
    expect(screen.getByText(/Café Altstadt/)).toBeInTheDocument();
    expect(screen.getByText(/28,50/)).toBeInTheDocument();
    expect(screen.getByText(/45,00/)).toBeInTheDocument();
    expect(screen.getByText('2 stops')).toBeInTheDocument();
    expect(screen.queryByText(/AI Composed|AI Repaired|Rule Fallback/i)).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Imperial Palace of Goslar/i }));
    expect(onSelectPlaceId).toHaveBeenCalledWith('wiki-3031865');

    rerender(
      <ItineraryPanel
        itinerary={{ ...itinerary, generationMode: 'DETERMINISTIC_FALLBACK', items: [itinerary.items[0]] }}
        onSelectPlaceId={onSelectPlaceId}
      />,
    );
    expect(screen.getByText('1 stop')).toBeInTheDocument();
    expect(screen.queryByText(/AI Composed|AI Repaired|Rule Fallback/i)).not.toBeInTheDocument();
  });

  it('TransitWeatherPanel deduplicates identical bikeRainAdvisory and bikeAdvisory messages', () => {
    const identicalMsg = 'High rain probability (80%) — consider going on foot instead of cycling.';
    render(
      <TransitWeatherPanel
        transit={null}
        weather={{
          timezone: 'Europe/Berlin',
          summary: 'Rainy',
          maxRainProbability: 80,
          avgTempC: 5.0,
          indoorRecommended: true,
          bikeRainAdvisory: identicalMsg,
          hourly: [],
        }}
        travelMode="BIKE_TRANSIT"
        countryCode="DE"
        destinationTimezone="Europe/Berlin"
        bikeAdvisory={`  ${identicalMsg.toLowerCase()}  `}
      />,
    );

    expect(screen.getAllByText(/High rain probability \(80%\)/i)).toHaveLength(1);
  });

  it('TripMap renders Details button, clean cuisine, single-day hours, and no GEOAPIFY badge', () => {
    const cafe: Place = {
      id: 'geo-1',
      name: 'Kaffeerösterei Goslar',
      category: 'CAFE',
      lat: 51.906,
      lon: 10.429,
      distanceMeters: 240,
      indoor: true,
      source: 'GEOAPIFY',
      cuisine: 'coffee_shop',
      openingHours: 'We-Th 15:00-21:00; Fr-Sa 12:00-22:00; Mo-Tu off',
    };

    render(
      <TripMap
        places={[cafe]}
        tripDate="2026-12-23"
        isPublicHoliday={false}
        onSelectPlace={vi.fn()}
      />,
    );

    expect(screen.getAllByRole('button', { name: /^Details$/i }).length).toBeGreaterThanOrEqual(1);
    expect(screen.queryByRole('button', { name: /Open Story/i })).not.toBeInTheDocument();
    expect(screen.queryByText('GEOAPIFY')).not.toBeInTheDocument();
    expect(screen.getByText('Coffee Shop')).toBeInTheDocument();
    expect(screen.getByText('Wed: 15:00–21:00')).toBeInTheDocument();
    expect(screen.queryByText(/coffee_shop/)).not.toBeInTheDocument();
  });

  it('SearchBar defaults to REGIONAL_ONLY, toggles ALL, forwards PLACE coords, and clears stale coords on edit', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();

    mockedAutocomplete.mockResolvedValue({
      query: 'Kreuzberg',
      stations: [
        {
          id: 'node/262328235',
          name: 'Kreuzberg',
          lat: 52.4976,
          lon: 13.4119,
          countryCode: 'DE',
          timezone: 'Europe/Berlin',
          modes: [],
          placeType: 'PLACE',
          area: 'Berlin',
        },
      ],
      status: 'COMPLETE',
      warnings: [],
    });

    render(<SearchBar isLoading={false} onSubmit={onSubmit} />);

    const destInput = screen.getByLabelText(/Destination/i);
    await user.clear(destInput);
    await user.type(destInput, 'Kreuzberg');

    const suggestion = await screen.findByRole('button', { name: /Kreuzberg/i });
    expect(suggestion).toHaveTextContent('Berlin');
    expect(suggestion).toHaveTextContent('Place');
    await user.click(suggestion);

    expect(destInput).toHaveValue('Kreuzberg, Berlin');

    // Submit with default Regional / D-Ticket
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    expect(onSubmit).toHaveBeenLastCalledWith(
      expect.objectContaining({
        destination: 'Kreuzberg, Berlin',
        transitFilter: 'REGIONAL_ONLY',
        destinationLat: 52.4976,
        destinationLon: 13.4119,
        destinationCountryCode: 'DE',
        destinationTimezone: 'Europe/Berlin',
      }),
    );

    // Toggle to All trains (ICE/IC), edit destination manually -> stale coords MUST be cleared
    await user.click(screen.getByRole('button', { name: /All trains \(ICE\/IC\)/i }));
    await user.clear(destInput);
    await user.type(destInput, 'Goslar');
    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));

    expect(onSubmit).toHaveBeenLastCalledWith(
      expect.objectContaining({
        destination: 'Goslar',
        transitFilter: 'ALL',
        destinationLat: undefined,
        destinationLon: undefined,
      }),
    );
  });

  it('SearchBar renders Address badge for ADDRESS suggestions and submits origin coordinates', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();

    mockedAutocomplete.mockResolvedValue({
      query: 'Blauer Kamp 40',
      stations: [
        {
          id: 'addr:52.139954,9.971863',
          name: 'Blauer Kamp 40',
          lat: 52.139954,
          lon: 9.971863,
          countryCode: 'DE',
          timezone: 'Europe/Berlin',
          modes: [],
          placeType: 'ADDRESS',
          area: 'Hildesheim',
        },
      ],
      status: 'COMPLETE',
      warnings: [],
    });

    render(<SearchBar isLoading={false} onSubmit={onSubmit} />);

    const originInput = screen.getByLabelText(/Origin/i);
    await user.clear(originInput);
    await user.type(originInput, 'Blauer Kamp 40');

    const suggestion = await screen.findByRole('button', { name: /Blauer Kamp 40/i });
    expect(suggestion).toHaveTextContent('Address');
    expect(suggestion).toHaveTextContent('Hildesheim');
    await user.click(suggestion);

    expect(originInput).toHaveValue('Blauer Kamp 40, Hildesheim');

    await user.click(screen.getByRole('button', { name: /Plan Trip/i }));
    expect(onSubmit).toHaveBeenLastCalledWith(
      expect.objectContaining({
        origin: 'Blauer Kamp 40, Hildesheim',
        originLat: 52.139954,
        originLon: 9.971863,
      }),
    );
  });

  it('TransitWeatherPanel renders active transitFilter pill', () => {
    const { rerender } = render(
      <TransitWeatherPanel
        transit={null}
        weather={null}
        travelMode="WALK_TRANSIT"
        transitFilter="REGIONAL_ONLY"
        countryCode="DE"
        destinationTimezone="Europe/Berlin"
      />,
    );
    expect(screen.getByText(/Regional \/ D-Ticket/i)).toBeInTheDocument();

    rerender(
      <TransitWeatherPanel
        transit={null}
        weather={null}
        travelMode="WALK_TRANSIT"
        transitFilter="ALL"
        countryCode="DE"
        destinationTimezone="Europe/Berlin"
      />,
    );
    expect(screen.getByText(/All trains \(ICE\/IC\)/i)).toBeInTheDocument();
  });

  it('SearchBar visually separates Explore and Trains labeled control groups', () => {
    render(<SearchBar isLoading={false} onSubmit={vi.fn()} />);

    expect(screen.getByText(/^Explore$/i)).toBeInTheDocument();
    expect(screen.getByText(/^Trains$/i)).toBeInTheDocument();
    expect(screen.getByRole('group', { name: /Explore/i })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: /Trains/i })).toBeInTheDocument();
  });

  it('TripMap renders + Add and In plan buttons and calls onTogglePlaceInPlan', async () => {
    const user = userEvent.setup();
    const onTogglePlaceInPlan = vi.fn();
    const museum: Place = {
      id: 'mus-1',
      name: 'Sprengel Museum',
      category: 'MUSEUM',
      lat: 52.3629,
      lon: 9.74,
      distanceMeters: 1200,
      indoor: true,
      source: 'GEOAPIFY',
    };
    const sight: Place = {
      id: 'sight-1',
      name: 'Neues Rathaus',
      category: 'SIGHT',
      lat: 52.367,
      lon: 9.737,
      distanceMeters: 900,
      indoor: true,
      source: 'WIKIPEDIA',
    };

    render(
      <TripMap
        places={[museum, sight]}
        plannedPlaceIds={new Set(['sight-1'])}
        onSelectPlace={vi.fn()}
        onTogglePlaceInPlan={onTogglePlaceInPlan}
      />,
    );

    const addButtons = screen.getAllByRole('button', { name: /\+ Add/i });
    const inPlanButtons = screen.getAllByRole('button', { name: /In plan/i });
    expect(addButtons.length).toBeGreaterThanOrEqual(1);
    expect(inPlanButtons.length).toBeGreaterThanOrEqual(1);

    await user.click(addButtons[0]);
    expect(onTogglePlaceInPlan).toHaveBeenCalledWith(museum);
  });

  it('ItineraryPanel supports move up/down, remove, and Customize with AI prompt and chips', async () => {
    const user = userEvent.setup();
    const onRemoveItem = vi.fn();
    const onMoveItem = vi.fn();
    const onRefineWithAi = vi.fn();
    const itinerary: ItinerarySummary = {
      budgetEur: 45,
      totalEstimatedCostEur: 8,
      generationMode: 'LLM',
      summary: 'Balanced day.',
      items: [
        {
          placeId: 'p1',
          title: 'Stop One',
          category: 'MUSEUM',
          startTime: '10:00',
          endTime: '11:15',
          estimatedCostEur: 8,
          indoor: true,
        },
        {
          placeId: 'p2',
          title: 'Stop Two',
          category: 'SIGHT',
          startTime: '11:30',
          endTime: '12:45',
          estimatedCostEur: 0,
          indoor: false,
        },
      ],
    };

    render(
      <ItineraryPanel
        itinerary={itinerary}
        onSelectPlaceId={vi.fn()}
        onRemoveItem={onRemoveItem}
        onMoveItem={onMoveItem}
        onRefineWithAi={onRefineWithAi}
      />,
    );

    await user.click(screen.getByRole('button', { name: /Move Stop One down/i }));
    expect(onMoveItem).toHaveBeenCalledWith(0, 'down');

    await user.click(screen.getByRole('button', { name: /Move Stop Two up/i }));
    expect(onMoveItem).toHaveBeenCalledWith(1, 'up');

    await user.click(screen.getByRole('button', { name: /Remove Stop One/i }));
    expect(onRemoveItem).toHaveBeenCalledWith('p1');

    await user.click(screen.getByRole('button', { name: /More museums/i }));
    expect(onRefineWithAi).toHaveBeenCalledWith('More museums');

    const input = screen.getByPlaceholderText(/Ask AI to adjust/i);
    await user.type(input, 'Add Sprengel Museum');
    await user.click(screen.getByRole('button', { name: /^Adjust$/i }));
    expect(onRefineWithAi).toHaveBeenCalledWith('Add Sprengel Museum');
  });

  it('formats short place labels, transit leg labels, and stop endpoints', () => {
    expect(formatShortPlaceLabel('Blauer Kamp, Landkreis Hildesheim')).toBe('Blauer Kamp');
    expect(formatShortPlaceLabel('Hannover Hauptbahnhof, Region Hannover')).toBe('Hannover Hbf');
    expect(formatShortPlaceLabel('Hildesheim')).toBe('Hildesheim');

    expect(formatTransitLegLabel('BUS', '4')).toBe('Bus 4');
    expect(formatTransitLegLabel('BUS', 'Bus 104')).toBe('Bus 104');
    expect(formatTransitLegLabel('TRAM', '7')).toBe('Tram 7');
    expect(formatTransitLegLabel('REGIONAL_RAIL', 'RE10')).toBe('RE10');
    expect(formatTransitLegLabel('WALK', null)).toBe('Walk');

    expect(formatStopEndpoint('START')).toBe('Origin');
    expect(formatStopEndpoint('END')).toBe('Destination');
    expect(formatStopEndpoint('Hildesheim Schillstraße')).toBe('Hildesheim Schillstraße');
  });

  it('TransitWeatherPanel prefixes bus lines and humanizes START/END stop endpoints', () => {
    const transit: JourneySummary = {
      originStation: {
        id: 'orig-1',
        name: 'Blauer Kamp',
        lat: 52.14,
        lon: 9.97,
        countryCode: 'DE',
        timezone: 'Europe/Berlin',
      },
      destinationStation: {
        id: 'dest-1',
        name: 'Hannover Hbf',
        lat: 52.37,
        lon: 9.74,
        countryCode: 'DE',
        timezone: 'Europe/Berlin',
      },
      outbound: {
        departureTime: '2026-12-22T09:00:00+01:00',
        arrivalTime: '2026-12-22T09:50:00+01:00',
        durationMinutes: 50,
        transfers: 1,
        legs: [
          {
            mode: 'WALK',
            lineName: null,
            operatorName: null,
            fromName: 'START',
            toName: 'Hildesheim Schillstraße',
            departureTime: '2026-12-22T09:00:00+01:00',
            arrivalTime: '2026-12-22T09:06:00+01:00',
            platform: null,
            cancelled: false,
          },
          {
            mode: 'BUS',
            lineName: '4',
            operatorName: 'SVHI',
            fromName: 'Hildesheim Schillstraße',
            toName: 'Hildesheim Hbf',
            departureTime: '2026-12-22T09:08:00+01:00',
            arrivalTime: '2026-12-22T09:18:00+01:00',
            platform: null,
            cancelled: false,
          },
          {
            mode: 'REGIONAL_RAIL',
            lineName: 'RE10',
            operatorName: 'erixx',
            fromName: 'Hildesheim Hbf',
            toName: 'Hannover Hbf',
            departureTime: '2026-12-22T09:22:00+01:00',
            arrivalTime: '2026-12-22T09:46:00+01:00',
            platform: '3',
            cancelled: false,
          },
          {
            mode: 'WALK',
            lineName: null,
            operatorName: null,
            fromName: 'Hannover Hbf',
            toName: 'END',
            departureTime: '2026-12-22T09:46:00+01:00',
            arrivalTime: '2026-12-22T09:50:00+01:00',
            platform: null,
            cancelled: false,
          },
        ],
      },
      returnJourney: null,
      advisories: [],
    };

    render(
      <TransitWeatherPanel
        transit={transit}
        weather={null}
        travelMode="WALK_TRANSIT"
        destinationTimezone="Europe/Berlin"
      />,
    );

    expect(screen.getAllByText('Bus 4')).toHaveLength(2);
    expect(screen.getAllByText('RE10')).toHaveLength(2);
    expect(screen.getByText(/Origin → Hildesheim Schillstraße/)).toBeInTheDocument();
    expect(screen.getByText(/Hannover Hbf → Destination/)).toBeInTheDocument();
    expect(screen.queryByText(/\bSTART\b/)).not.toBeInTheDocument();
    expect(screen.queryByText(/\bEND\b/)).not.toBeInTheDocument();
  });

  it('TripMap paginates place cards (10 per page), keeps all pins visible, and resets on filter change', async () => {
    const user = userEvent.setup();
    const sights: Place[] = Array.from({ length: 14 }, (_, idx) => ({
      id: `sight-${idx + 1}`,
      name: `Sight ${idx + 1}`,
      category: 'SIGHT',
      lat: 52.37 + idx * 0.001,
      lon: 9.74,
      distanceMeters: 100 * (idx + 1),
      indoor: false,
      source: 'WIKIPEDIA',
    }));
    const museums: Place[] = Array.from({ length: 8 }, (_, idx) => ({
      id: `museum-${idx + 1}`,
      name: `Museum ${idx + 1}`,
      category: 'MUSEUM',
      lat: 52.36 + idx * 0.001,
      lon: 9.75,
      distanceMeters: 200 * (idx + 1),
      indoor: true,
      source: 'GEOAPIFY',
    }));

    render(<TripMap places={[...sights, ...museums]} onSelectPlace={vi.fn()} />);

    // All 22 pins remain mounted on the map
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(22);
    // Only 10 cards rendered on page 1
    expect(screen.getAllByRole('article')).toHaveLength(10);
    expect(screen.getByText('Showing 1–10 of 22')).toBeInTheDocument();

    const nav = screen.getByRole('navigation', { name: /Places pagination/i });
    expect(nav).toHaveTextContent('1');
    expect(nav).toHaveTextContent('2');
    expect(nav).toHaveTextContent('3');

    await user.click(screen.getByRole('button', { name: '2' }));
    expect(screen.getByText('Showing 11–20 of 22')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '2' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getAllByRole('article')).toHaveLength(10);
    expect(screen.getByRole('heading', { name: 'Sight 11' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Museum 6' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Museums/i }));
    expect(screen.getAllByRole('article')).toHaveLength(8);
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(8);
    expect(screen.queryByRole('navigation', { name: /Places pagination/i })).not.toBeInTheDocument();
  });

  it('TripMap hides the embedded POI card grid when showPlacesList is false', () => {
    const place: Place = {
      id: 'sight-only',
      name: 'Market Square',
      category: 'SIGHT',
      lat: 51.906,
      lon: 10.429,
      distanceMeters: 500,
      indoor: false,
      source: 'WIKIPEDIA',
    };

    render(
      <TripMap
        places={[place]}
        destinationStation={{
          id: 'de-2',
          name: 'Goslar Bahnhof',
          lat: 51.91,
          lon: 10.42,
          countryCode: 'DE',
          timezone: 'Europe/Berlin',
        }}
        showPlacesList={false}
        fillHeight
        onSelectPlace={vi.fn()}
      />,
    );

    expect(screen.getByTestId('mock-map')).toBeInTheDocument();
    // 1 place + 1 destination station marker
    expect(screen.getAllByTestId('mock-marker')).toHaveLength(2);
    expect(screen.queryAllByRole('article')).toHaveLength(0);
    expect(screen.queryByRole('navigation', { name: /Places pagination/i })).not.toBeInTheDocument();
  });
});
