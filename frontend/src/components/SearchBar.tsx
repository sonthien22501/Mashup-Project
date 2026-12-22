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
import type { Station, TravelMode, TripPlanRequest } from '../api/schemas';

interface SearchBarProps {
  isLoading: boolean;
  onSubmit: (request: TripPlanRequest) => void;
  initialRequest?: Partial<TripPlanRequest>;
}

const TRAVEL_MODES: { value: TravelMode; label: string; icon: typeof Footprints }[] = [
  { value: 'WALK_TRANSIT', label: 'Walk + Transit', icon: Footprints },
  { value: 'BIKE_TRANSIT', label: 'Bike + Transit', icon: Bike },
  { value: 'CAR_TRANSIT', label: 'Car + Transit', icon: Car },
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
];

function defaultDate(): string {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return d.toISOString().slice(0, 10);
}

interface StationInputProps {
  id: string;
  label: string;
  placeholder: string;
  value: string;
  onChange: (value: string) => void;
}

function StationAutocompleteInput({
  id,
  label,
  placeholder,
  value,
  onChange,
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
        className="mb-1 block text-xs font-medium uppercase tracking-wide text-[#475569]"
      >
        {label}
      </label>
      <div className="relative">
        <MapPin
          className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#64748B]"
          aria-hidden="true"
        />
        <input
          id={id}
          type="text"
          value={value}
          onChange={(e) => {
            setHasInteracted(true);
            onChange(e.target.value);
          }}
          onFocus={() => {
            if (suggestions.length > 0) setIsOpen(true);
          }}
          placeholder={placeholder}
          autoComplete="off"
          required
          minLength={2}
          className="w-full rounded-lg border border-[#CBD5E1] bg-white py-2 pl-9 pr-3 text-sm text-[#0F172A] placeholder:text-[#64748B] focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/20"
        />
      </div>
      {isOpen && suggestions.length > 0 && (
        <ul
          role="listbox"
          aria-label={`${label} station suggestions`}
          className="absolute z-30 mt-1 max-h-56 w-full overflow-y-auto rounded-lg border border-[#E2E8F0] bg-white py-1 shadow-lg"
        >
          {suggestions.map((station) => (
            <li key={station.id}>
              <button
                type="button"
                className="flex w-full shrink-0 cursor-pointer items-center justify-between gap-2 px-3 py-2 text-left text-sm text-[#0F172A] transition-colors hover:bg-[#F1F5F9]"
                onClick={() => {
                  skipNextFetchRef.current = true;
                  onChange(station.name);
                  setIsOpen(false);
                }}
              >
                <span className="truncate font-medium">{station.name}</span>
                {station.countryCode && (
                  <span className="shrink-0 rounded bg-[#F1F5F9] px-1.5 py-0.5 text-xs font-medium text-[#475569]">
                    {station.countryCode}
                  </span>
                )}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function SearchBar({ isLoading, onSubmit, initialRequest }: SearchBarProps) {
  const [origin, setOrigin] = useState(initialRequest?.origin ?? 'Hildesheim');
  const [destination, setDestination] = useState(initialRequest?.destination ?? 'Goslar');
  const [date, setDate] = useState(initialRequest?.date ?? defaultDate());
  const [startTime, setStartTime] = useState(initialRequest?.startTime ?? '08:00');
  const [endTime, setEndTime] = useState(initialRequest?.endTime ?? '18:00');
  const [budgetEur, setBudgetEur] = useState(String(initialRequest?.budgetEur ?? 45));
  const [travelMode, setTravelMode] = useState<TravelMode>(
    initialRequest?.travelMode ?? 'WALK_TRANSIT',
  );
  const [targetLang, setTargetLang] = useState(initialRequest?.targetLang ?? 'en');
  const [validationError, setValidationError] = useState<string | null>(null);

  function applyPreset(preset: (typeof PRESETS)[number]) {
    setOrigin(preset.origin);
    setDestination(preset.destination);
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
      targetLang,
      budgetEur: parsedBudget,
    });
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-sm sm:p-5"
    >
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium uppercase tracking-wide text-[#475569]">
            Quick EU routes
          </span>
          {PRESETS.map((preset) => (
            <button
              key={preset.label}
              type="button"
              className="shrink-0 cursor-pointer whitespace-nowrap rounded-full border border-[#CBD5E1] bg-[#FAFAF8] px-3 py-1 text-xs font-medium text-[#0F172A] transition-colors hover:border-[#C2410C] hover:text-[#C2410C]"
              onClick={() => applyPreset(preset)}
            >
              {preset.label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          <Globe className="h-3.5 w-3.5 text-[#475569]" aria-hidden="true" />
          <label htmlFor="target-lang" className="sr-only">
            Story language
          </label>
          <select
            id="target-lang"
            value={targetLang}
            onChange={(e) => setTargetLang(e.target.value)}
            className="cursor-pointer rounded-md border border-[#CBD5E1] bg-white px-2 py-1 text-xs font-medium text-[#0F172A] focus:border-[#C2410C] focus:outline-none"
          >
            {LANGUAGES.map((lang) => (
              <option key={lang.code} value={lang.code}>
                {lang.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-12">
        <div className="lg:col-span-3">
          <StationAutocompleteInput
            id="trip-origin"
            label="Origin"
            placeholder="e.g. Hildesheim, Wien"
            value={origin}
            onChange={setOrigin}
          />
        </div>

        <div className="lg:col-span-3">
          <StationAutocompleteInput
            id="trip-destination"
            label="Destination"
            placeholder="e.g. Goslar, Salzburg"
            value={destination}
            onChange={setDestination}
          />
        </div>

        <div className="lg:col-span-2">
          <label
            htmlFor="trip-date"
            className="mb-1 block text-xs font-medium uppercase tracking-wide text-[#475569]"
          >
            Date
          </label>
          <input
            id="trip-date"
            type="date"
            value={date}
            onChange={(e) => setDate(e.target.value)}
            required
            className="w-full rounded-lg border border-[#CBD5E1] bg-white px-3 py-2 text-sm text-[#0F172A] focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/20"
          />
        </div>

        <div className="grid grid-cols-2 gap-2 lg:col-span-2">
          <div>
            <label
              htmlFor="trip-start-time"
              className="mb-1 block text-xs font-medium uppercase tracking-wide text-[#475569]"
            >
              Start
            </label>
            <input
              id="trip-start-time"
              type="time"
              value={startTime}
              onChange={(e) => setStartTime(e.target.value)}
              required
              className="w-full rounded-lg border border-[#CBD5E1] bg-white px-2 py-2 text-sm text-[#0F172A] focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/20"
            />
          </div>
          <div>
            <label
              htmlFor="trip-end-time"
              className="mb-1 block text-xs font-medium uppercase tracking-wide text-[#475569]"
            >
              End
            </label>
            <input
              id="trip-end-time"
              type="time"
              value={endTime}
              onChange={(e) => setEndTime(e.target.value)}
              required
              className="w-full rounded-lg border border-[#CBD5E1] bg-white px-2 py-2 text-sm text-[#0F172A] focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/20"
            />
          </div>
        </div>

        <div className="lg:col-span-2">
          <label
            htmlFor="trip-budget"
            className="mb-1 block text-xs font-medium uppercase tracking-wide text-[#475569]"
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
            className="w-full rounded-lg border border-[#CBD5E1] bg-white px-3 py-2 text-sm text-[#0F172A] focus:border-[#C2410C] focus:outline-none focus:ring-2 focus:ring-[#C2410C]/20"
          />
        </div>
      </div>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-[#E2E8F0] pt-3">
        <div
          className="flex flex-wrap gap-2"
          role="group"
          aria-label="Transport mode"
        >
          {TRAVEL_MODES.map(({ value, label, icon: Icon }) => {
            const active = travelMode === value;
            return (
              <button
                key={value}
                type="button"
                aria-pressed={active}
                className={`inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border px-3 py-1.5 text-xs font-medium transition-colors ${
                  active
                    ? 'border-[#0E7490] bg-[#0E7490] text-white'
                    : 'border-[#CBD5E1] bg-white text-[#0F172A] hover:border-[#0E7490] hover:text-[#0E7490]'
                }`}
                onClick={() => setTravelMode(value)}
              >
                <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                {label}
              </button>
            );
          })}
        </div>

        <button
          type="submit"
          disabled={isLoading}
          className="inline-flex shrink-0 cursor-pointer items-center gap-2 whitespace-nowrap rounded-lg bg-[#C2410C] px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-[#9A3412] disabled:cursor-not-allowed disabled:opacity-70"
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
    </form>
  );
}
