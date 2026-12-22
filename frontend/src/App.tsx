import { useEffect, useRef, useState } from 'react';
import { AlertCircle, Compass, History, Loader2, Train } from 'lucide-react';
import { ApiError, getTripById, planTrip } from './api/client';
import type { Place, TripPlanRequest, TripPlanResponse } from './api/schemas';
import { SearchBar } from './components/SearchBar';
import { PartialWarningBanner } from './components/PartialWarningBanner';
import { TransitWeatherPanel } from './components/TransitWeatherPanel';
import { ItineraryPanel } from './components/ItineraryPanel';
import { TripMap } from './components/TripMap';
import { SpotStoryDrawer } from './components/SpotStoryDrawer';
import {
  formatTravelMode,
  getDefaultTripDate,
  loadSavedTrips,
  saveTripSummary,
  type SavedTripSummary,
} from './utils/format';

interface UiErrorState {
  message: string;
  code?: string;
  details: string[];
  correlationId?: string;
}

export default function App() {
  const [trip, setTrip] = useState<TripPlanResponse | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<UiErrorState | null>(null);
  const [selectedPlace, setSelectedPlace] = useState<Place | null>(null);
  const [savedTrips, setSavedTrips] = useState<SavedTripSummary[]>(() => loadSavedTrips());
  const activeRequestRef = useRef<AbortController | null>(null);

  useEffect(() => {
    return () => {
      activeRequestRef.current?.abort();
    };
  }, []);

  function toErrorState(err: unknown): UiErrorState {
    if (err instanceof ApiError) {
      return {
        message: err.message,
        code: err.code,
        details: err.details,
        correlationId: err.correlationId,
      };
    }
    return {
      message: err instanceof Error ? err.message : 'Unexpected network error.',
      details: [],
    };
  }

  async function handlePlanTrip(request: TripPlanRequest) {
    activeRequestRef.current?.abort();
    const controller = new AbortController();
    activeRequestRef.current = controller;

    setIsLoading(true);
    setError(null);
    setSelectedPlace(null);

    try {
      const result = await planTrip(request, controller.signal);
      if (activeRequestRef.current !== controller || controller.signal.aborted) return;
      setTrip(result);
      const updated = saveTripSummary({
        tripId: result.tripId,
        origin: result.origin,
        destination: result.destination,
        date: result.date,
        travelMode: result.travelMode,
        createdAt: result.createdAt,
      });
      setSavedTrips(updated);
    } catch (err) {
      if (
        controller.signal.aborted ||
        (err instanceof DOMException && err.name === 'AbortError') ||
        (err instanceof Error && err.name === 'AbortError') ||
        activeRequestRef.current !== controller
      ) {
        return;
      }
      setError(toErrorState(err));
    } finally {
      if (activeRequestRef.current === controller) {
        setIsLoading(false);
      }
    }
  }

  async function handleLoadSavedTrip(tripId: string) {
    if (!tripId) return;
    activeRequestRef.current?.abort();
    const controller = new AbortController();
    activeRequestRef.current = controller;

    setIsLoading(true);
    setError(null);
    setSelectedPlace(null);

    try {
      const result = await getTripById(tripId, controller.signal);
      if (activeRequestRef.current !== controller || controller.signal.aborted) return;
      setTrip(result);
    } catch (err) {
      if (
        controller.signal.aborted ||
        (err instanceof DOMException && err.name === 'AbortError') ||
        (err instanceof Error && err.name === 'AbortError') ||
        activeRequestRef.current !== controller
      ) {
        return;
      }
      setError(toErrorState(err));
    } finally {
      if (activeRequestRef.current === controller) {
        setIsLoading(false);
      }
    }
  }

  function handleSelectPlaceById(placeId: string) {
    if (!trip) return;
    const match = trip.places.find((p) => p.id === placeId);
    if (match) {
      setSelectedPlace(match);
    }
  }

  return (
    <div className="min-h-screen bg-[#FAFAF8] text-[#0F172A]">
      <header className="border-b border-[#E2E8F0] bg-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-2.5">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[#C2410C] text-white">
              <Train className="h-5 w-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="font-serif text-xl font-bold leading-tight text-[#0F172A]">
                TripPulse
              </h1>
              <p className="text-xs text-[#475569]">
                EU weather-, transit-, and story-aware day-trip composer
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {trip && (
              <span className="rounded-md bg-[#F1F5F9] px-2.5 py-1 font-mono text-xs text-[#334155]">
                ID: {trip.correlationId.slice(0, 12)}
              </span>
            )}

            {savedTrips.length > 0 && (
              <div className="flex items-center gap-1.5">
                <History className="h-4 w-4 text-[#475569]" aria-hidden="true" />
                <label htmlFor="saved-trips-select" className="sr-only">
                  Load saved trip
                </label>
                <select
                  id="saved-trips-select"
                  value=""
                  onChange={(e) => handleLoadSavedTrip(e.target.value)}
                  className="cursor-pointer rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1 text-xs font-medium text-[#0F172A] focus:border-[#C2410C] focus:outline-none"
                >
                  <option value="">Saved trips ({savedTrips.length})</option>
                  {savedTrips.map((item) => (
                    <option key={item.tripId} value={item.tripId}>
                      {item.origin} → {item.destination} ({item.date},{' '}
                      {formatTravelMode(item.travelMode)})
                    </option>
                  ))}
                </select>
              </div>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-7xl space-y-5 px-4 py-5 sm:px-6">
        <SearchBar isLoading={isLoading} onSubmit={handlePlanTrip} />

        {error && (
          <section
            role="alert"
            className="rounded-xl border border-[#FCA5A5] bg-[#FEF2F2] p-4 text-[#991B1B]"
          >
            <div className="flex items-start gap-2.5">
              <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
              <div className="space-y-1 text-sm">
                <div className="font-semibold">
                  {error.code ? `${error.code}: ` : ''}
                  {error.message}
                </div>
                {error.details.length > 0 && (
                  <ul className="list-inside list-disc text-xs">
                    {error.details.map((detail, idx) => (
                      <li key={idx}>{detail}</li>
                    ))}
                  </ul>
                )}
                {error.correlationId && (
                  <div className="font-mono text-xs text-[#7F1D1D]">
                    Correlation ID: {error.correlationId}
                  </div>
                )}
              </div>
            </div>
          </section>
        )}

        {isLoading && (
          <div className="flex items-center justify-center gap-2 rounded-xl border border-[#E2E8F0] bg-white p-10 text-sm text-[#475569]">
            <Loader2 className="h-5 w-5 animate-spin text-[#C2410C]" aria-hidden="true" />
            Orchestrating EU rail, weather, POIs, and itinerary...
          </div>
        )}

        {!isLoading && !trip && !error && (
          <section className="rounded-xl border border-[#E2E8F0] bg-white p-8 text-center shadow-sm">
            <Compass className="mx-auto h-9 w-9 text-[#0E7490]" aria-hidden="true" />
            <h2 className="mt-3 font-serif text-xl font-bold text-[#0F172A]">
              Plan a real-time European day trip
            </h2>
            <p className="mx-auto mt-1.5 max-w-xl text-sm text-[#475569]">
              Compare rail legs, local-timezone weather advisories, categorized museums,
              sights, and dining, and open multilingual Wikipedia Spot Stories.
            </p>
            <div className="mt-5 flex flex-wrap justify-center gap-2">
              <button
                type="button"
                className="inline-flex shrink-0 cursor-pointer items-center gap-2 whitespace-nowrap rounded-lg bg-[#C2410C] px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-[#9A3412]"
                onClick={() =>
                  handlePlanTrip({
                    origin: 'Hildesheim',
                    destination: 'Goslar',
                    date: getDefaultTripDate(),
                    startTime: '08:00',
                    endTime: '18:00',
                    travelMode: 'BIKE_TRANSIT',
                    targetLang: 'en',
                    budgetEur: 45,
                  })
                }
              >
                Try Hildesheim → Goslar (Bike + Rail)
              </button>
              <button
                type="button"
                className="inline-flex shrink-0 cursor-pointer items-center gap-2 whitespace-nowrap rounded-lg border border-[#0E7490] bg-white px-4 py-2 text-sm font-semibold text-[#0E7490] transition-colors hover:bg-[#ECFEFF]"
                onClick={() =>
                  handlePlanTrip({
                    origin: 'Wien',
                    destination: 'Salzburg',
                    date: getDefaultTripDate(),
                    startTime: '08:00',
                    endTime: '19:00',
                    travelMode: 'WALK_TRANSIT',
                    targetLang: 'en',
                    budgetEur: 60,
                  })
                }
              >
                Try Wien → Salzburg (Walk + Rail)
              </button>
            </div>
          </section>
        )}

        {!isLoading && trip && (
          <div className="space-y-4">
            <PartialWarningBanner status={trip.status} warnings={trip.warnings} />

            <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
              <div className="space-y-4 lg:col-span-5">
                <TransitWeatherPanel
                  transit={trip.transit}
                  weather={trip.weather}
                  travelMode={trip.travelMode}
                  countryCode={trip.countryCode}
                  destinationTimezone={trip.destinationTimezone}
                  bikeAdvisory={trip.itinerary.bikeAdvisory}
                />
                <ItineraryPanel
                  itinerary={trip.itinerary}
                  selectedPlaceId={selectedPlace?.id}
                  onSelectPlaceId={handleSelectPlaceById}
                />
              </div>

              <div className="lg:col-span-7">
                <TripMap
                  places={trip.places}
                  destinationStation={trip.transit?.destinationStation}
                  selectedPlaceId={selectedPlace?.id}
                  onSelectPlace={setSelectedPlace}
                />
              </div>
            </div>
          </div>
        )}
      </main>

      <SpotStoryDrawer
        place={selectedPlace}
        defaultTargetLang={trip?.targetLang ?? 'en'}
        onClose={() => setSelectedPlace(null)}
      />
    </div>
  );
}
