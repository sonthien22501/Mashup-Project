import { useEffect, useRef, useState, type FormEvent } from 'react';
import {
  Bike,
  Car,
  Footprints,
  Globe,
  Loader2,
  MapPin,
  Search,
} from 'lucide-react';
import { autocompleteStations } from '../api/client';
import type { Station, TransitFilter, TravelMode, TripPlanRequest } from '../api/schemas';
import { getDefaultTripDate } from '../utils/format';

interface SearchBarProps {
  isLoading: boolean;
  onSubmit: (request: TripPlanRequest) => void;
  initialRequest?: Partial<TripPlanRequest>;
}

const TRAVEL_MODES: { value: TravelMode; label: string; icon: typeof Footprints }[] = [
  { value: 'WALK_TRANSIT', label: 'On foot', icon: Footprints },
  { value: 'BIKE_TRANSIT', label: 'By bike', icon: Bike },
  { value: 'CAR_TRANSIT', label: 'By car', icon: Car },
];

const TRANSIT_FILTERS: { value: TransitFilter; label: string }[] = [
  { value: 'REGIONAL_ONLY', label: 'Regional / D-Ticket' },
  { value: 'ALL', label: 'All trains (ICE/IC)' },
];

const LANGUAGES = [
  { code: 'en', label: 'EN' },
  { code: 'de', label: 'DE' },
  { code: 'vi', label: 'VI' },
  { code: 'fr', label: 'FR' },
];

const PRESETS: { label: string; origin: string; destination: string; travelMode: TravelMode }[] = [
  {
    label: 'Hildesheim → Goslar',
    origin: 'Hildesheim',
    destination: 'Goslar',
    travelMode: 'BIKE_TRANSIT',
  },
  {
    label: 'Wien → Salzburg',
    origin: 'Wien',
    destination: 'Salzburg',
    travelMode: 'WALK_TRANSIT',
  },
  {
    label: 'Amsterdam → Utrecht',
    origin: 'Amsterdam',
    destination: 'Utrecht',
    travelMode: 'WALK_TRANSIT',
  },
];

interface StationInputProps {
  id: string;
  label: string;
  placeholder: string;
  value: string;
  onChange: (value: string) => void;
  onSelectPlace?: (station: Station | null) => void;
}

function formatSuggestionLabel(station: Station): string {
  if (station.area && !station.name.toLowerCase().includes(station.area.toLowerCase())) {
    return `${station.name}, ${station.area}`;
  }
  return station.name;
}

function StationAutocompleteInput({
  id,
  label,
  placeholder,
  value,
  onChange,
  onSelectPlace,
}: StationInputProps) {
  const [suggestions, setSuggestions] = useState<Station[]>([]);
  const [isOpen, setIsOpen] = useState(false);
  const [hasInteracted, setHasInteracted] = useState(false);
  const skipNextFetchRef = useRef(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!hasInteracted) {
      return;
    }
    const trimmed = value.trim();
    if (skipNextFetchRef.current) {
      skipNextFetchRef.current = false;
      return;
    }
    if (trimmed.length < 2) {
      setSuggestions([]);
      setIsOpen(false);
      return;
    }

    const controller = new AbortController();
    const timer = window.setTimeout(async () => {
      try {
        const res = await autocompleteStations(trimmed, 5, controller.signal);
        if (!controller.signal.aborted) {
          setSuggestions(res.stations);
          setIsOpen(res.stations.length > 0);
        }
      } catch {
        if (!controller.signal.aborted) {
          setSuggestions([]);
          setIsOpen(false);
        }
      }
    }, 200);

    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [value, hasInteracted]);

  useEffect(() => {
    function handleOutsideClick(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  return (
    <div ref={containerRef} className="relative">
      <label
        htmlFor={id}
        className="mb-1.5 block text-xs font-medium text-[#57534E]"
      >
        {label}
      </label>
      <div className="relative">
        <MapPin
          className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#57534E]"
          aria-hidden="true"
        />
        <input
          id={id}
          type="text"
          value={value}
          onChange={(e) => {
            setHasInteracted(true);
            onSelectPlace?.(null);
            onChange(e.target.value);
          }}
          onFocus={() => {
            if (suggestions.length > 0) setIsOpen(true);
          }}
          placeholder={placeholder}
          autoComplete="off"
          required
          minLength={2}
          className="w-full rounded-lg border border-[#D6CFC2] bg-white py-2 pl-9 pr-3 text-sm text-[#1C1917] placeholder:text-[#57534E]/75 transition-colors focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/15"
        />
      </div>
      {isOpen && suggestions.length > 0 && (
        <ul
          role="listbox"
          aria-label={`${label} station suggestions`}
          className="absolute z-30 mt-1.5 max-h-56 w-full overflow-y-auto rounded-xl border border-[#E5DFD3] bg-white py-1 shadow-[0_10px_28px_rgba(28,25,23,0.12),0_2px_6px_rgba(28,25,23,0.06)]"
        >
          {suggestions.map((station) => {
            const placeType = station.placeType?.toUpperCase();
            const placeBadge =
              placeType === 'ADDRESS'
                ? 'Address'
                : placeType === 'PLACE'
                  ? 'Place'
                  : 'Station';
            return (
              <li key={station.id}>
                <button
                  type="button"
                  className="flex w-full shrink-0 cursor-pointer items-center justify-between gap-2 px-3 py-2 text-left text-sm text-[#1C1917] transition-colors hover:bg-[#FAF8F4]"
                  onClick={() => {
                    skipNextFetchRef.current = true;
                    onChange(formatSuggestionLabel(station));
                    onSelectPlace?.(station);
                    setIsOpen(false);
                  }}
                >
                  <span className="min-w-0">
                    <span className="block truncate font-medium">{station.name}</span>
                    {station.area && (
                      <span className="block truncate text-xs text-[#57534E]">{station.area}</span>
                    )}
                  </span>
                  <span className="flex shrink-0 items-center gap-1">
                    <span className="rounded-md bg-[#F0FDFA] px-1.5 py-0.5 text-[11px] font-medium text-[#0F766E]">
                      {placeBadge}
                    </span>
                    {station.countryCode && (
                      <span className="rounded-md bg-[#F3EFE7] px-1.5 py-0.5 text-xs font-medium text-[#57534E]">
                        {station.countryCode}
                      </span>
                    )}
                  </span>
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}

export function SearchBar({ isLoading, onSubmit, initialRequest }: SearchBarProps) {
  const [origin, setOrigin] = useState(initialRequest?.origin ?? 'Hildesheim');
  const [destination, setDestination] = useState(initialRequest?.destination ?? 'Goslar');
  const [date, setDate] = useState(initialRequest?.date ?? getDefaultTripDate());
  const [startTime, setStartTime] = useState(initialRequest?.startTime ?? '08:00');
  const [endTime, setEndTime] = useState(initialRequest?.endTime ?? '18:00');
  const [budgetEur, setBudgetEur] = useState(String(initialRequest?.budgetEur ?? 45));
  const [travelMode, setTravelMode] = useState<TravelMode>(
    initialRequest?.travelMode ?? 'WALK_TRANSIT',
  );
  const [transitFilter, setTransitFilter] = useState<TransitFilter>(
    initialRequest?.transitFilter ?? 'REGIONAL_ONLY',
  );
  const [selectedOrigin, setSelectedOrigin] = useState<Station | null>(null);
  const [selectedDestination, setSelectedDestination] = useState<Station | null>(null);
  const [targetLang, setTargetLang] = useState(initialRequest?.targetLang ?? 'en');
  const [validationError, setValidationError] = useState<string | null>(null);

  function applyPreset(preset: (typeof PRESETS)[number]) {
    setOrigin(preset.origin);
    setDestination(preset.destination);
    setSelectedOrigin(null);
    setSelectedDestination(null);
    setTravelMode(preset.travelMode);
    setValidationError(null);
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    const trimmedOrigin = origin.trim();
    const trimmedDest = destination.trim();
    const parsedBudget = Number(budgetEur);

    if (trimmedOrigin.length < 2 || trimmedDest.length < 2) {
      setValidationError('Enter at least 2 characters for both origin and destination.');
      return;
    }
    if (!Number.isFinite(parsedBudget) || parsedBudget < 0) {
      setValidationError('Budget must be 0 EUR or higher.');
      return;
    }
    if (startTime >= endTime) {
      setValidationError('End time must be later than start time.');
      return;
    }

    setValidationError(null);
    onSubmit({
      origin: trimmedOrigin,
      destination: trimmedDest,
      date,
      startTime,
      endTime,
      travelMode,
      transitFilter,
      targetLang,
      budgetEur: parsedBudget,
      originLat: selectedOrigin?.lat,
      originLon: selectedOrigin?.lon,
      destinationLat: selectedDestination?.lat,
      destinationLon: selectedDestination?.lon,
      destinationCountryCode: selectedDestination?.countryCode ?? undefined,
      destinationTimezone: selectedDestination?.timezone,
    });
  }

  return (
    <form onSubmit={handleSubmit} className="tp-card">
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-t-2xl border-b border-[#E5DFD3] bg-[#FAF8F4] px-4 py-3 sm:px-5">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium text-[#57534E]">Quick EU routes</span>
          {PRESETS.map((preset) => (
            <button
              key={preset.label}
              type="button"
              className="shrink-0 cursor-pointer whitespace-nowrap rounded-full border border-[#D6CFC2] bg-white px-3 py-1 text-xs font-medium text-[#1C1917] transition-colors hover:border-[#C2410C] hover:text-[#C2410C] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
              onClick={() => applyPreset(preset)}
            >
              {preset.label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          <Globe className="h-3.5 w-3.5 text-[#57534E]" aria-hidden="true" />
          <label htmlFor="target-lang" className="sr-only">
            Story language
          </label>
          <select
            id="target-lang"
            value={targetLang}
            onChange={(e) => setTargetLang(e.target.value)}
            className="cursor-pointer rounded-lg border border-[#D6CFC2] bg-white px-2.5 py-1 text-xs font-medium text-[#1C1917] transition-colors hover:border-[#0F766E] focus-visible:border-[#C2410C] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
          >
            {LANGUAGES.map((lang) => (
              <option key={lang.code} value={lang.code}>
                {lang.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="p-4 sm:p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-12">
          <div className="lg:col-span-3">
            <StationAutocompleteInput
              id="trip-origin"
              label="Origin"
              placeholder="e.g. Hildesheim, Wien"
              value={origin}
              onChange={setOrigin}
              onSelectPlace={setSelectedOrigin}
            />
          </div>

          <div className="lg:col-span-3">
            <StationAutocompleteInput
              id="trip-destination"
              label="Destination"
              placeholder="e.g. Goslar, Salzburg, Utrecht"
              value={destination}
              onChange={setDestination}
              onSelectPlace={setSelectedDestination}
            />
          </div>

          <div className="lg:col-span-2">
            <label
              htmlFor="trip-date"
              className="mb-1.5 block text-xs font-medium text-[#57534E]"
            >
              Date
            </label>
            <input
              id="trip-date"
              type="date"
              value={date}
              onChange={(e) => setDate(e.target.value)}
              required
              className="w-full rounded-lg border border-[#D6CFC2] bg-white px-3 py-2 text-sm text-[#1C1917] tabular-nums transition-colors focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/15"
            />
          </div>

          <div className="grid grid-cols-2 gap-2 lg:col-span-2">
            <div>
              <label
                htmlFor="trip-start-time"
                className="mb-1.5 block text-xs font-medium text-[#57534E]"
              >
                Start
              </label>
              <input
                id="trip-start-time"
                type="time"
                value={startTime}
                onChange={(e) => setStartTime(e.target.value)}
                required
                className="w-full rounded-lg border border-[#D6CFC2] bg-white px-2 py-2 text-sm text-[#1C1917] tabular-nums transition-colors focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/15"
              />
            </div>
            <div>
              <label
                htmlFor="trip-end-time"
                className="mb-1.5 block text-xs font-medium text-[#57534E]"
              >
                End
              </label>
              <input
                id="trip-end-time"
                type="time"
                value={endTime}
                onChange={(e) => setEndTime(e.target.value)}
                required
                className="w-full rounded-lg border border-[#D6CFC2] bg-white px-2 py-2 text-sm text-[#1C1917] tabular-nums transition-colors focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/15"
              />
            </div>
          </div>

          <div className="lg:col-span-2">
            <label
              htmlFor="trip-budget"
              className="mb-1.5 block text-xs font-medium text-[#57534E]"
            >
              Budget (EUR)
            </label>
            <input
              id="trip-budget"
              type="number"
              min="0"
              step="1"
              value={budgetEur}
              onChange={(e) => setBudgetEur(e.target.value)}
              required
              className="w-full rounded-lg border border-[#D6CFC2] bg-white px-3 py-2 text-sm text-[#1C1917] tabular-nums transition-colors focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/15"
            />
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E5DFD3] pt-3.5">
          <div className="flex flex-wrap items-center gap-3">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-[#57534E]">Explore</span>
              <div
                className="inline-flex flex-wrap gap-0.5 rounded-xl border border-[#E5DFD3] bg-[#F3EFE7] p-1"
                role="group"
                aria-label="Explore"
              >
                {TRAVEL_MODES.map(({ value, label, icon: Icon }) => {
                  const active = travelMode === value;
                  return (
                    <button
                      key={value}
                      type="button"
                      aria-pressed={active}
                      className={`inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg px-2.5 py-1 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
                        active
                          ? 'bg-[#0F766E] text-white shadow-xs'
                          : 'text-[#57534E] hover:text-[#1C1917]'
                      }`}
                      onClick={() => setTravelMode(value)}
                    >
                      <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                      {label}
                    </button>
                  );
                })}
              </div>
            </div>

            <span className="hidden h-6 w-px bg-[#E5DFD3] sm:block" aria-hidden="true" />

            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-[#57534E]">Trains</span>
              <div
                className="inline-flex flex-wrap gap-0.5 rounded-xl border border-[#E5DFD3] bg-[#F3EFE7] p-1"
                role="group"
                aria-label="Trains"
              >
                {TRANSIT_FILTERS.map(({ value, label }) => {
                  const active = transitFilter === value;
                  return (
                    <button
                      key={value}
                      type="button"
                      aria-pressed={active}
                      className={`inline-flex shrink-0 cursor-pointer items-center whitespace-nowrap rounded-lg px-2.5 py-1 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
                        active
                          ? 'bg-[#1C1917] text-white shadow-xs'
                          : 'text-[#57534E] hover:text-[#1C1917]'
                      }`}
                      onClick={() => setTransitFilter(value)}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          <button
            type="submit"
            disabled={isLoading}
            className="inline-flex shrink-0 cursor-pointer items-center gap-2 whitespace-nowrap rounded-xl bg-[#C2410C] px-5 py-2 text-sm font-semibold text-white shadow-[0_2px_6px_rgba(194,65,12,0.28)] transition-all hover:bg-[#9A3412] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/50 disabled:cursor-not-allowed disabled:opacity-70"
          >
            {isLoading ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Planning...
              </>
            ) : (
              <>
                <Search className="h-4 w-4" aria-hidden="true" />
                Plan Trip
              </>
            )}
          </button>
        </div>

        {validationError && (
          <p role="alert" className="mt-3 text-xs font-medium text-[#B91C1C]">
            {validationError}
          </p>
        )}
      </div>
    </form>
  );
}
