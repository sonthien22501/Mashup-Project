import {
  AlertTriangle,
  ArrowRight,
  Bike,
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
  formatLegMode,
  formatTransitFilter,
  formatTravelMode,
} from '../utils/format';

interface TransitWeatherPanelProps {
  transit: JourneySummary | null | undefined;
  weather: WeatherSummary | null | undefined;
  travelMode: TravelMode;
  transitFilter?: TransitFilter | null;
  countryCode: string;
  destinationTimezone: string;
  bikeAdvisory?: string | null;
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
  const railLines = journey.legs
    .map((leg) => leg.lineName)
    .filter((name): name is string => Boolean(name));
  const firstPlatform = journey.legs.find((leg) => Boolean(leg.platform))?.platform;

  return (
    <div className="rounded-lg border border-[#E2E8F0] bg-[#FAFAF8] p-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="text-xs font-semibold uppercase tracking-wide text-[#475569]">
          {label}
        </span>
        <span className="text-xs text-[#475569]">
          {formatDuration(journey.durationMinutes)} ·{' '}
          {journey.transfers === 0
            ? 'Direct'
            : `${journey.transfers} transfer${journey.transfers === 1 ? '' : 's'}`}
        </span>
      </div>

      <div className="mt-1.5 flex flex-wrap items-center gap-2 text-sm font-semibold text-[#0F172A]">
        <span>{formatClockTime(journey.departureTime, timeZone)}</span>
        <ArrowRight className="h-3.5 w-3.5 text-[#64748B]" aria-hidden="true" />
        <span>{formatClockTime(journey.arrivalTime, timeZone)}</span>
        {railLines.map((line) => (
          <span
            key={line}
            className="rounded bg-[#0E7490] px-1.5 py-0.5 text-xs font-semibold text-white"
          >
            {line}
          </span>
        ))}
        {firstPlatform && (
          <span className="rounded border border-[#CBD5E1] bg-white px-1.5 py-0.5 text-xs font-medium text-[#334155]">
            Pl. {firstPlatform}
          </span>
        )}
      </div>

      {journey.legs.length > 0 && (
        <ul className="mt-2 space-y-1 text-xs text-[#475569]">
          {journey.legs.map((leg, idx) => (
            <li key={`${leg.fromName}-${leg.toName}-${idx}`} className="truncate">
              <span className="font-medium text-[#0F172A]">
                {leg.lineName ?? formatLegMode(leg.mode)}
              </span>{' '}
              {leg.fromName} → {leg.toName}
            </li>
          ))}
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
  countryCode,
  destinationTimezone,
  bikeAdvisory,
}: TransitWeatherPanelProps) {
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

  return (
    <div className="space-y-4">
      <section className="rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Train className="h-4 w-4 text-[#0E7490]" aria-hidden="true" />
            <h2 className="text-sm font-semibold text-[#0F172A]">Transit &amp; Mode</h2>
          </div>
          <div className="flex flex-wrap items-center gap-1.5">
            {transitFilter && (
              <span className="rounded-full bg-[#ECFEFF] px-2.5 py-0.5 text-xs font-medium text-[#0E7490]">
                {formatTransitFilter(transitFilter)}
              </span>
            )}
            <span className="rounded-full bg-[#F1F5F9] px-2.5 py-0.5 text-xs font-medium text-[#334155]">
              {formatTravelMode(travelMode)}
            </span>
            <span className="rounded-full bg-[#F1F5F9] px-2 py-0.5 text-xs font-medium text-[#334155]">
              {countryCode} · {destinationTimezone}
            </span>
          </div>
        </div>

        {transit ? (
          <div className="space-y-2.5">
            {transit.outbound && (
              <JourneyRow
                label="Outbound"
                journey={transit.outbound}
                timeZone={destinationTimezone}
              />
            )}
            {transit.returnJourney && (
              <JourneyRow
                label="Return"
                journey={transit.returnJourney}
                timeZone={destinationTimezone}
              />
            )}
            {!transit.outbound && !transit.returnJourney && (
              <p className="text-xs text-[#475569]">
                No direct rail legs returned for this time window.
              </p>
            )}
            {transit.advisories.length > 0 && (
              <ul className="space-y-1 text-xs text-[#475569]">
                {transit.advisories.map((adv, idx) => (
                  <li key={idx}>• {adv}</li>
                ))}
              </ul>
            )}
          </div>
        ) : (
          <p className="rounded-lg border border-dashed border-[#CBD5E1] bg-[#FAFAF8] p-3 text-xs text-[#475569]">
            Transit data unavailable — itinerary relies on requested time window.
          </p>
        )}
      </section>

      <section className="rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            {weather && weather.maxRainProbability >= 40 ? (
              <CloudRain className="h-4 w-4 text-[#0E7490]" aria-hidden="true" />
            ) : (
              <Sun className="h-4 w-4 text-[#B45309]" aria-hidden="true" />
            )}
            <h2 className="text-sm font-semibold text-[#0F172A]">Weather Outlook</h2>
          </div>
          {weather?.indoorRecommended && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[#FFFBEB] px-2.5 py-0.5 text-xs font-medium text-[#B45309] ring-1 ring-[#F59E0B]/40">
              <Umbrella className="h-3 w-3" aria-hidden="true" />
              Indoor Recommended
            </span>
          )}
        </div>

        {weather ? (
          <div className="space-y-3">
            <div className="grid grid-cols-3 gap-2 text-center">
              <div className="rounded-lg bg-[#FAFAF8] p-2.5">
                <div className="text-lg font-semibold text-[#0F172A]">
                  {weather.avgTempC.toFixed(1)}°C
                </div>
                <div className="text-xs text-[#475569]">Avg temp</div>
              </div>
              <div className="rounded-lg bg-[#FAFAF8] p-2.5">
                <div className="text-lg font-semibold text-[#0F172A]">
                  {weather.maxRainProbability}%
                </div>
                <div className="text-xs text-[#475569]">Max rain</div>
              </div>
              <div className="rounded-lg bg-[#FAFAF8] p-2.5">
                <div className="truncate text-xs font-semibold text-[#0F172A]">
                  {weather.timezone}
                </div>
                <div className="mt-1 text-xs text-[#475569]">Local TZ</div>
              </div>
            </div>
            <p className="text-xs text-[#334155]">{weather.summary}</p>
          </div>
        ) : (
          <p className="rounded-lg border border-dashed border-[#CBD5E1] bg-[#FAFAF8] p-3 text-xs text-[#475569]">
            Weather forecast unavailable — balanced indoor and outdoor stops shown.
          </p>
        )}

        {showBikeWarning && (
          <div
            role="note"
            className="mt-3 flex items-start gap-2 rounded-lg border border-[#F59E0B] bg-[#FFFBEB] p-3 text-xs text-[#78350F]"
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
