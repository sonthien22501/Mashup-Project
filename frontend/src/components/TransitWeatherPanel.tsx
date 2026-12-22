import { useEffect, useState } from 'react';
import {
  AlertTriangle,
  ArrowRight,
  Bike,
  Clock,
  CloudRain,
  Sun,
  Train,
  Umbrella,
} from 'lucide-react';
import type {
  Journey,
  JourneySummary,
  TransitFilter,
  TravelMode,
  WeatherSummary,
} from '../api/schemas';
import {
  formatClockTime,
  formatDuration,
  formatStopEndpoint,
  formatTransitFilter,
  formatTransitLegLabel,
  formatTravelMode,
} from '../utils/format';

interface TransitWeatherPanelProps {
  transit: JourneySummary | null | undefined;
  weather: WeatherSummary | null | undefined;
  travelMode: TravelMode;
  transitFilter?: TransitFilter | null;
  countryCode?: string;
  destinationTimezone: string;
  bikeAdvisory?: string | null;
}

const TIMEZONE_OPTIONS = [
  { value: 'destination', label: 'Destination time' },
  { value: 'local', label: 'My local time' },
  { value: 'Europe/London', label: 'Europe/London' },
  { value: 'Europe/Berlin', label: 'Europe/Berlin' },
  { value: 'Europe/Paris', label: 'Europe/Paris' },
  { value: 'Europe/Vienna', label: 'Europe/Vienna' },
  { value: 'Europe/Zurich', label: 'Europe/Zurich' },
  { value: 'Europe/Amsterdam', label: 'Europe/Amsterdam' },
  { value: 'Europe/Prague', label: 'Europe/Prague' },
  { value: 'Europe/Rome', label: 'Europe/Rome' },
  { value: 'Europe/Madrid', label: 'Europe/Madrid' },
  { value: 'Europe/Lisbon', label: 'Europe/Lisbon' },
  { value: 'Europe/Athens', label: 'Europe/Athens' },
  { value: 'UTC', label: 'UTC' },
] as const;

function isActiveLegMode(mode: string): boolean {
  return mode === 'WALK' || mode === 'BIKE' || mode === 'CAR';
}

function JourneyRow({
  label,
  journey,
  timeZone,
}: {
  label: string;
  journey: Journey;
  timeZone: string;
}) {
  const lineBadges = journey.legs
    .filter((leg) => Boolean(leg.lineName?.trim()))
    .map((leg) => formatTransitLegLabel(leg.mode, leg.lineName));
  const firstPlatform = journey.legs.find((leg) => Boolean(leg.platform))?.platform;

  return (
    <div className="rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="text-xs font-semibold text-[#57534E]">{label}</span>
        <span className="text-xs font-medium text-[#57534E] tabular-nums">
          {formatDuration(journey.durationMinutes)} ·{' '}
          {journey.transfers === 0
            ? 'Direct'
            : `${journey.transfers} transfer${journey.transfers === 1 ? '' : 's'}`}
        </span>
      </div>

      <div className="mt-1.5 flex flex-wrap items-center gap-2">
        <div className="flex items-center gap-1.5 text-base font-bold text-[#1C1917] tabular-nums">
          <span>{formatClockTime(journey.departureTime, timeZone)}</span>
          <ArrowRight className="h-3.5 w-3.5 text-[#57534E]" aria-hidden="true" />
          <span>{formatClockTime(journey.arrivalTime, timeZone)}</span>
        </div>
        {lineBadges.map((line, idx) => (
          <span
            key={`${line}-${idx}`}
            className="rounded-md bg-[#0F766E] px-2 py-0.5 text-xs font-semibold text-white"
          >
            {line}
          </span>
        ))}
        {firstPlatform && (
          <span className="rounded-md border border-[#D6CFC2] bg-white px-2 py-0.5 text-xs font-medium text-[#1C1917] tabular-nums">
            Pl. {firstPlatform}
          </span>
        )}
      </div>

      {journey.legs.length > 0 && (
        <ul className="mt-3 space-y-0">
          {journey.legs.map((leg, idx) => {
            const isLast = idx === journey.legs.length - 1;
            const activeLeg = isActiveLegMode(leg.mode);
            return (
              <li
                key={`${leg.fromName}-${leg.toName}-${idx}`}
                className="flex items-stretch gap-2.5 text-xs"
              >
                <span className="flex w-3 shrink-0 flex-col items-center pt-1.5">
                  <span
                    className={`h-2 w-2 shrink-0 rounded-full ${
                      activeLeg
                        ? 'border border-[#57534E] bg-[#FAF8F4]'
                        : 'bg-[#0F766E]'
                    }`}
                    aria-hidden="true"
                  />
                  {!isLast && (
                    <span
                      className="my-0.5 w-px flex-1 bg-[#D6CFC2]"
                      aria-hidden="true"
                    />
                  )}
                </span>
                <span className={`min-w-0 flex-1 truncate ${isLast ? '' : 'pb-2'} text-[#57534E]`}>
                  <span className="font-semibold text-[#1C1917]">
                    {formatTransitLegLabel(leg.mode, leg.lineName)}
                  </span>{' '}
                  {formatStopEndpoint(leg.fromName)} → {formatStopEndpoint(leg.toName)}
                </span>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}

export function TransitWeatherPanel({
  transit,
  weather,
  travelMode,
  transitFilter,
  destinationTimezone,
  bikeAdvisory,
}: TransitWeatherPanelProps) {
  const [selectedTimeZone, setSelectedTimeZone] = useState<string>('destination');

  useEffect(() => {
    setSelectedTimeZone('destination');
  }, [destinationTimezone]);

  const browserTimeZone =
    typeof Intl !== 'undefined'
      ? Intl.DateTimeFormat().resolvedOptions().timeZone
      : undefined;

  const activeTimeZone =
    selectedTimeZone === 'destination'
      ? destinationTimezone
      : selectedTimeZone === 'local'
        ? browserTimeZone || destinationTimezone
        : selectedTimeZone;

  const bikeMessages: string[] = [];
  const seenBike = new Set<string>();
  for (const msg of [weather?.bikeRainAdvisory, bikeAdvisory]) {
    const trimmed = msg?.trim();
    if (trimmed) {
      const key = trimmed.toLowerCase();
      if (!seenBike.has(key)) {
        seenBike.add(key);
        bikeMessages.push(trimmed);
      }
    }
  }
  const showBikeWarning = travelMode === 'BIKE_TRANSIT' && bikeMessages.length > 0;
  const rainPercent = weather
    ? Math.max(0, Math.min(100, Math.round(weather.maxRainProbability)))
    : 0;

  return (
    <div className="space-y-4">
      <section className="tp-card p-4 sm:p-5">
        <div className="mb-3.5 flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <Train className="h-4 w-4 shrink-0 text-[#0F766E]" aria-hidden="true" />
              <h2 className="text-sm font-semibold text-[#1C1917]">Transit &amp; Mode</h2>
            </div>
            <p className="mt-1 text-xs text-[#57534E]">
              {formatTravelMode(travelMode)}
              {transitFilter ? ` · ${formatTransitFilter(transitFilter)}` : ''}
            </p>
          </div>

          <div className="flex shrink-0 items-center gap-1.5">
            <Clock className="h-3.5 w-3.5 text-[#57534E]" aria-hidden="true" />
            <label htmlFor="transit-timezone-select" className="sr-only">
              Display timezone
            </label>
            <select
              id="transit-timezone-select"
              aria-label="Display timezone"
              value={selectedTimeZone}
              onChange={(e) => setSelectedTimeZone(e.target.value)}
              className="max-w-[165px] cursor-pointer rounded-lg border border-[#D6CFC2] bg-[#FAF8F4] px-2 py-1 text-xs font-medium text-[#1C1917] transition-colors hover:border-[#0F766E] focus-visible:border-[#C2410C] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
            >
              {TIMEZONE_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        {transit ? (
          <div className="space-y-2.5">
            {transit.outbound && (
              <JourneyRow
                label="Outbound"
                journey={transit.outbound}
                timeZone={activeTimeZone}
              />
            )}
            {transit.returnJourney && (
              <JourneyRow
                label="Return"
                journey={transit.returnJourney}
                timeZone={activeTimeZone}
              />
            )}
            {!transit.outbound && !transit.returnJourney && (
              <p className="text-xs text-[#57534E]">
                No direct rail legs returned for this time window.
              </p>
            )}
            {transit.advisories.length > 0 && (
              <ul className="space-y-1 pt-1 text-xs text-[#57534E]">
                {transit.advisories.map((adv, idx) => (
                  <li key={idx}>• {adv}</li>
                ))}
              </ul>
            )}
          </div>
        ) : (
          <p className="rounded-xl border border-dashed border-[#D6CFC2] bg-[#FAF8F4] p-3 text-xs text-[#57534E]">
            Transit data unavailable — itinerary relies on requested time window.
          </p>
        )}
      </section>

      <section className="tp-card p-4 sm:p-5">
        <div className="mb-3.5 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            {weather && weather.maxRainProbability >= 40 ? (
              <CloudRain className="h-4 w-4 text-[#0F766E]" aria-hidden="true" />
            ) : (
              <Sun className="h-4 w-4 text-[#B45309]" aria-hidden="true" />
            )}
            <h2 className="text-sm font-semibold text-[#1C1917]">Weather Outlook</h2>
          </div>
          {weather?.indoorRecommended && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[#FFFBEB] px-2.5 py-0.5 text-xs font-medium text-[#92400E] ring-1 ring-[#F59E0B]/40">
              <Umbrella className="h-3 w-3" aria-hidden="true" />
              Indoor Recommended
            </span>
          )}
        </div>

        {weather ? (
          <div className="space-y-3">
            <div className="grid grid-cols-2 gap-3">
              <div className="rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3">
                <div className="text-2xl font-bold tracking-tight text-[#1C1917] tabular-nums">
                  {weather.avgTempC.toFixed(1)}°C
                </div>
                <div className="mt-0.5 text-xs text-[#57534E]">Avg temperature</div>
              </div>
              <div className="rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3">
                <div className="text-2xl font-bold tracking-tight text-[#1C1917] tabular-nums">
                  {weather.maxRainProbability}%
                </div>
                <div className="mt-0.5 text-xs text-[#57534E]">Rain chance</div>
                <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-[#E5DFD3]">
                  <div
                    className={`h-full rounded-full transition-all ${
                      rainPercent >= 60 ? 'bg-[#0F766E]' : 'bg-[#C2410C]/80'
                    }`}
                    style={{ width: `${rainPercent}%` }}
                  />
                </div>
              </div>
            </div>
            <p className="text-xs leading-relaxed text-[#57534E]">{weather.summary}</p>
          </div>
        ) : (
          <p className="rounded-xl border border-dashed border-[#D6CFC2] bg-[#FAF8F4] p-3 text-xs text-[#57534E]">
            Weather forecast unavailable — balanced indoor and outdoor stops shown.
          </p>
        )}

        {showBikeWarning && (
          <div
            role="note"
            className="mt-3 flex items-start gap-2 rounded-xl border border-[#F59E0B] bg-[#FFFBEB] p-3 text-xs text-[#78350F]"
          >
            <Bike className="mt-0.5 h-4 w-4 shrink-0 text-[#B45309]" aria-hidden="true" />
            <div className="space-y-1">
              <div className="flex items-center gap-1 font-semibold">
                <AlertTriangle className="h-3.5 w-3.5 text-[#B45309]" aria-hidden="true" />
                Cyclist Safety Advisory
              </div>
              {bikeMessages.map((msg, idx) => (
                <p key={idx}>{msg}</p>
              ))}
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
