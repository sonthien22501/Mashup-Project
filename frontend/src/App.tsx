import { useEffect, useRef, useState, type FormEvent } from 'react';
import {
  AlertCircle,
  Bookmark,
  Calendar,
  Check,
  Compass,
  Copy,
  History,
  KeyRound,
  Link2,
  Loader2,
  Train,
  Trash2,
  X,
} from 'lucide-react';
import {
  ApiError,
  deleteTrip,
  getTripByCode,
  getTripById,
  planTrip,
  saveTrip,
} from './api/client';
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
  removeTripSummary,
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
  const [isSaving, setIsSaving] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<UiErrorState | null>(null);
  const [selectedPlace, setSelectedPlace] = useState<Place | null>(null);
  const [savedTrips, setSavedTrips] = useState<SavedTripSummary[]>(() => loadSavedTrips());
  const [showHeaderCodeInput, setShowHeaderCodeInput] = useState(false);
  const [codeInput, setCodeInput] = useState('');
  const [copiedTarget, setCopiedTarget] = useState<'code' | 'link' | null>(null);
  const activeRequestRef = useRef<AbortController | null>(null);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const codeParam = params.get('code');
    const tripParam = params.get('trip');
    if (codeParam && codeParam.trim().length > 0) {
      void handleLoadTripByCode(codeParam.trim());
    } else if (tripParam && tripParam.trim().length > 0) {
      void handleLoadSavedTrip(tripParam.trim());
    }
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

  function clearUrlTripParams() {
    if (window.location.search) {
      window.history.replaceState({}, '', window.location.pathname);
    }
  }

  function syncUrlShortCode(shortCode: string | null | undefined) {
    if (shortCode) {
      window.history.replaceState({}, '', `/?code=${encodeURIComponent(shortCode)}`);
    }
  }

  async function handlePlanTrip(request: TripPlanRequest) {
    activeRequestRef.current?.abort();
    const controller = new AbortController();
    activeRequestRef.current = controller;

    clearUrlTripParams();
    setIsLoading(true);
    setError(null);
    setNotice(null);
    setConfirmDelete(false);
    setSelectedPlace(null);
    setCopiedTarget(null);

    try {
      const result = await planTrip(request, controller.signal);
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

  async function handleSaveCurrentTrip() {
    if (!trip || trip.saved || isSaving) return;
    setIsSaving(true);
    setError(null);
    setNotice(null);

    try {
      const saved = await saveTrip(trip);
      setTrip(saved);
      const updated = saveTripSummary({
        tripId: saved.tripId,
        shortCode: saved.shortCode,
        origin: saved.origin,
        destination: saved.destination,
        date: saved.date,
        travelMode: saved.travelMode,
        createdAt: saved.createdAt,
      });
      setSavedTrips(updated);
      syncUrlShortCode(saved.shortCode);
    } catch (err) {
      setError(toErrorState(err));
    } finally {
      setIsSaving(false);
    }
  }

  async function handleDeleteCurrentTrip() {
    if (!trip || !trip.saved || isDeleting) return;
    setIsDeleting(true);
    setError(null);

    try {
      await deleteTrip(trip.tripId);
      const updated = removeTripSummary(trip.tripId);
      setSavedTrips(updated);
      clearUrlTripParams();
      setSelectedPlace(null);
      setConfirmDelete(false);
      setTrip(null);
      setNotice('Saved trip deleted.');
    } catch (err) {
      setError(toErrorState(err));
    } finally {
      setIsDeleting(false);
    }
  }

  async function handleLoadSavedTrip(tripId: string) {
    if (!tripId) return;
    activeRequestRef.current?.abort();
    const controller = new AbortController();
    activeRequestRef.current = controller;

    setIsLoading(true);
    setError(null);
    setNotice(null);
    setConfirmDelete(false);
    setSelectedPlace(null);
    setCopiedTarget(null);

    try {
      const result = await getTripById(tripId, controller.signal);
      if (activeRequestRef.current !== controller || controller.signal.aborted) return;
      setTrip(result);
      syncUrlShortCode(result.shortCode);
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

  async function handleLoadTripByCode(rawCode: string) {
    const trimmed = rawCode.trim();
    if (!trimmed) return;
    activeRequestRef.current?.abort();
    const controller = new AbortController();
    activeRequestRef.current = controller;

    setIsLoading(true);
    setError(null);
    setNotice(null);
    setConfirmDelete(false);
    setSelectedPlace(null);
    setCopiedTarget(null);

    try {
      const result = await getTripByCode(trimmed, controller.signal);
      if (activeRequestRef.current !== controller || controller.signal.aborted) return;
      setTrip(result);
      setCodeInput('');
      setShowHeaderCodeInput(false);
      syncUrlShortCode(result.shortCode);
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

  function handleCodeFormSubmit(event: FormEvent) {
    event.preventDefault();
    void handleLoadTripByCode(codeInput);
  }

  async function handleCopy(target: 'code' | 'link', value: string) {
    try {
      await navigator.clipboard?.writeText(value);
    } catch {
      // shortcut: clipboard API may be unavailable in non-HTTPS contexts
    }
    setCopiedTarget(target);
    window.setTimeout(() => {
      setCopiedTarget((current) => (current === target ? null : current));
    }, 2000);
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
            {showHeaderCodeInput ? (
              <form onSubmit={handleCodeFormSubmit} className="flex items-center gap-1.5">
                <label htmlFor="header-trip-code" className="sr-only">
                  Trip code
                </label>
                <input
                  id="header-trip-code"
                  type="text"
                  value={codeInput}
                  onChange={(e) => setCodeInput(e.target.value)}
                  placeholder="TP-7K4M2X"
                  className="w-32 rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1 text-xs text-[#0F172A] placeholder:text-[#64748B] focus:border-[#C2410C] focus:outline-none"
                />
                <button
                  type="submit"
                  className="shrink-0 cursor-pointer whitespace-nowrap rounded-md bg-[#0E7490] px-2.5 py-1 text-xs font-semibold text-white transition-colors hover:bg-[#155E75]"
                >
                  Open
                </button>
                <button
                  type="button"
                  className="shrink-0 cursor-pointer whitespace-nowrap rounded-md border border-[#CBD5E1] bg-white px-2 py-1 text-xs font-medium text-[#475569] transition-colors hover:bg-[#F1F5F9]"
                  onClick={() => setShowHeaderCodeInput(false)}
                >
                  Cancel
                </button>
              </form>
            ) : (
              <button
                type="button"
                className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1 text-xs font-medium text-[#0F172A] transition-colors hover:border-[#0E7490] hover:text-[#0E7490]"
                onClick={() => setShowHeaderCodeInput(true)}
              >
                <KeyRound className="h-3.5 w-3.5" aria-hidden="true" />
                Open code
              </button>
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
                      {item.shortCode ? `${item.shortCode} · ` : ''}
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

        {notice && (
          <div
            role="status"
            className="flex items-center justify-between gap-2 rounded-xl border border-[#A7F3D0] bg-[#ECFDF5] px-4 py-2.5 text-sm text-[#047857]"
          >
            <span>{notice}</span>
            <button
              type="button"
              aria-label="Dismiss notice"
              className="shrink-0 cursor-pointer whitespace-nowrap rounded p-1 text-[#047857] hover:bg-[#D1FAE5]"
              onClick={() => setNotice(null)}
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        )}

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
                Try Hildesheim → Goslar (By bike)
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
                Try Wien → Salzburg (On foot)
              </button>
            </div>

            <form
              onSubmit={handleCodeFormSubmit}
              className="mt-5 flex flex-wrap items-center justify-center gap-2 border-t border-[#E2E8F0] pt-4 text-xs text-[#475569]"
            >
              <label htmlFor="welcome-trip-code" className="font-medium text-[#334155]">
                Already have a trip code?
              </label>
              <input
                id="welcome-trip-code"
                type="text"
                value={codeInput}
                onChange={(e) => setCodeInput(e.target.value)}
                placeholder="TP-7K4M2X"
                aria-label="Trip code"
                className="w-36 rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1.5 text-xs text-[#0F172A] placeholder:text-[#64748B] focus:border-[#0E7490] focus:outline-none"
              />
              <button
                type="submit"
                className="cursor-pointer rounded-md border border-[#CBD5E1] bg-white px-3 py-1.5 text-xs font-semibold text-[#0F172A] transition-colors hover:border-[#0E7490] hover:text-[#0E7490]"
              >
                Open
              </button>
            </form>
          </section>
        )}

        {!isLoading && trip && (
          <div className="space-y-4">
            <section className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[#E2E8F0] bg-white px-4 py-3 shadow-sm">
              <div className="flex flex-wrap items-center gap-2 text-sm">
                <span className="font-semibold text-[#0F172A]">
                  {trip.origin} → {trip.destination}
                </span>
                <span className="text-xs text-[#475569]">{trip.date}</span>
                {trip.saved ? (
                  <span className="rounded-full bg-[#ECFDF5] px-2.5 py-0.5 text-xs font-semibold text-[#047857] ring-1 ring-[#10B981]/30">
                    Saved · {trip.shortCode}
                  </span>
                ) : (
                  <span className="rounded-full bg-[#F1F5F9] px-2.5 py-0.5 text-xs font-medium text-[#334155]">
                    Draft
                  </span>
                )}
              </div>

              <div className="flex flex-wrap items-center gap-2">
                {!trip.saved ? (
                  <button
                    type="button"
                    disabled={isSaving}
                    className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#0E7490] px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-[#155E75] disabled:cursor-not-allowed disabled:opacity-70"
                    onClick={() => void handleSaveCurrentTrip()}
                  >
                    {isSaving ? (
                      <>
                        <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                        Saving...
                      </>
                    ) : (
                      <>
                        <Bookmark className="h-3.5 w-3.5" aria-hidden="true" />
                        Save trip
                      </>
                    )}
                  </button>
                ) : (
                  <>
                    {trip.shortCode && (
                      <>
                        <button
                          type="button"
                          className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border border-[#CBD5E1] bg-white px-3 py-1.5 text-xs font-medium text-[#0F172A] transition-colors hover:border-[#0E7490] hover:text-[#0E7490]"
                          onClick={() => void handleCopy('code', trip.shortCode!)}
                        >
                          {copiedTarget === 'code' ? (
                            <Check className="h-3.5 w-3.5 text-[#047857]" aria-hidden="true" />
                          ) : (
                            <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                          )}
                          {copiedTarget === 'code' ? 'Copied code' : 'Copy code'}
                        </button>
                        <button
                          type="button"
                          className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border border-[#CBD5E1] bg-white px-3 py-1.5 text-xs font-medium text-[#0F172A] transition-colors hover:border-[#0E7490] hover:text-[#0E7490]"
                          onClick={() =>
                            void handleCopy(
                              'link',
                              `${window.location.origin}/?code=${trip.shortCode}`,
                            )
                          }
                        >
                          {copiedTarget === 'link' ? (
                            <Check className="h-3.5 w-3.5 text-[#047857]" aria-hidden="true" />
                          ) : (
                            <Link2 className="h-3.5 w-3.5" aria-hidden="true" />
                          )}
                          {copiedTarget === 'link' ? 'Copied link' : 'Copy link'}
                        </button>
                      </>
                    )}

                    {confirmDelete ? (
                      <div className="inline-flex items-center gap-1.5 rounded-lg border border-[#FCA5A5] bg-[#FEF2F2] px-2.5 py-1 text-xs">
                        <span className="font-medium text-[#991B1B]">Delete?</span>
                        <button
                          type="button"
                          disabled={isDeleting}
                          className="shrink-0 cursor-pointer whitespace-nowrap rounded bg-[#DC2626] px-2 py-0.5 font-semibold text-white hover:bg-[#B91C1C] disabled:opacity-60"
                          onClick={() => void handleDeleteCurrentTrip()}
                        >
                          {isDeleting ? 'Deleting...' : 'Confirm'}
                        </button>
                        <button
                          type="button"
                          disabled={isDeleting}
                          className="shrink-0 cursor-pointer whitespace-nowrap rounded border border-[#CBD5E1] bg-white px-2 py-0.5 font-medium text-[#334155] hover:bg-[#F1F5F9]"
                          onClick={() => setConfirmDelete(false)}
                        >
                          Cancel
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border border-[#FCA5A5] bg-white px-3 py-1.5 text-xs font-medium text-[#991B1B] transition-colors hover:bg-[#FEF2F2]"
                        onClick={() => setConfirmDelete(true)}
                      >
                        <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                        Delete
                      </button>
                    )}
                  </>
                )}
              </div>
            </section>

            {trip.holiday && (
              <section
                role="note"
                className="flex items-start gap-2.5 rounded-xl border border-[#F59E0B] bg-[#FFFBEB] px-4 py-3 text-xs text-[#78350F]"
              >
                <Calendar className="mt-0.5 h-4 w-4 shrink-0 text-[#B45309]" aria-hidden="true" />
                <div className="space-y-0.5">
                  <div className="font-semibold text-[#78350F]">
                    Public Holiday Notice · {trip.holiday.name}
                    {trip.holiday.localName &&
                    trip.holiday.localName.toLowerCase() !== trip.holiday.name.toLowerCase()
                      ? ` / ${trip.holiday.localName}`
                      : ''}
                  </div>
                  <p>{trip.holiday.advisory}</p>
                </div>
              </section>
            )}

            <PartialWarningBanner status={trip.status} warnings={trip.warnings} />

            <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
              <div className="space-y-4 lg:col-span-5">
                <TransitWeatherPanel
                  transit={trip.transit}
                  weather={trip.weather}
                  travelMode={trip.travelMode}
                  transitFilter={trip.transitFilter}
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
                  tripDate={trip.date}
                  isPublicHoliday={Boolean(trip.holiday)}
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
        destination={trip?.destination}
        tripDate={trip?.date}
        isPublicHoliday={Boolean(trip?.holiday)}
        onClose={() => setSelectedPlace(null)}
      />
    </div>
  );
}
