import { Clock, Euro, Sparkles, Umbrella } from 'lucide-react';
import type { ItinerarySummary, PlaceCategory } from '../api/schemas';
import { formatEur } from '../utils/format';

interface ItineraryPanelProps {
  itinerary: ItinerarySummary;
  selectedPlaceId?: string | null;
  onSelectPlaceId: (placeId: string) => void;
}

const CATEGORY_STYLES: Record<PlaceCategory, string> = {
  SIGHT: 'bg-[#FFF7ED] text-[#C2410C] ring-[#C2410C]/20',
  MUSEUM: 'bg-[#ECFEFF] text-[#0E7490] ring-[#0E7490]/20',
  RESTAURANT: 'bg-[#FFFBEB] text-[#B45309] ring-[#B45309]/20',
  CAFE: 'bg-[#FFFBEB] text-[#B45309] ring-[#B45309]/20',
};

const GENERATION_LABELS: Record<ItinerarySummary['generationMode'], string> = {
  LLM: 'AI Composed',
  LLM_REPAIRED: 'AI Repaired',
  DETERMINISTIC_FALLBACK: 'Rule Fallback',
};

export function ItineraryPanel({
  itinerary,
  selectedPlaceId,
  onSelectPlaceId,
}: ItineraryPanelProps) {
  const budgetRatio =
    itinerary.budgetEur > 0
      ? Math.min(100, Math.round((itinerary.totalEstimatedCostEur / itinerary.budgetEur) * 100))
      : 0;
  const overBudget = itinerary.totalEstimatedCostEur > itinerary.budgetEur;

  return (
    <section className="rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-sm">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Clock className="h-4 w-4 text-[#C2410C]" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-[#0F172A]">Day-Trip Timeline</h2>
        </div>
        <span className="inline-flex items-center gap-1 rounded-full bg-[#F1F5F9] px-2.5 py-0.5 text-xs font-medium text-[#334155]">
          <Sparkles className="h-3 w-3 text-[#C2410C]" aria-hidden="true" />
          {GENERATION_LABELS[itinerary.generationMode]}
        </span>
      </div>

      {itinerary.summary && (
        <p className="mb-3 text-xs leading-relaxed text-[#334155]">{itinerary.summary}</p>
      )}

      <div className="mb-4 rounded-lg bg-[#FAFAF8] p-3">
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
          <span className="inline-flex items-center gap-1 font-medium text-[#475569]">
            <Euro className="h-3.5 w-3.5" aria-hidden="true" />
            Estimated spend
          </span>
          <span
            className={`font-semibold ${overBudget ? 'text-[#B91C1C]' : 'text-[#0F172A]'}`}
          >
            {formatEur(itinerary.totalEstimatedCostEur)} / {formatEur(itinerary.budgetEur)}
          </span>
        </div>
        <div className="mt-2 h-2 w-full rounded-full bg-[#E2E8F0]">
          <div
            className={`h-2 rounded-full transition-all ${
              overBudget ? 'bg-[#B91C1C]' : 'bg-[#0E7490]'
            }`}
            style={{ width: `${budgetRatio}%` }}
          />
        </div>
      </div>

      {itinerary.weatherAdvisory && (
        <p className="mb-3 flex items-center gap-1.5 rounded-lg bg-[#FFFBEB] px-3 py-2 text-xs text-[#78350F]">
          <Umbrella className="h-3.5 w-3.5 shrink-0 text-[#B45309]" aria-hidden="true" />
          <span>{itinerary.weatherAdvisory}</span>
        </p>
      )}

      <ol className="space-y-2.5">
        {itinerary.items.map((item, idx) => {
          const isSelected = selectedPlaceId === item.placeId;
          return (
            <li key={`${item.placeId}-${item.startTime}-${idx}`}>
              <button
                type="button"
                className={`w-full shrink-0 cursor-pointer rounded-lg border p-3 text-left transition-colors ${
                  isSelected
                    ? 'border-[#C2410C] bg-[#FFF7ED]/60'
                    : 'border-[#E2E8F0] bg-white hover:border-[#94A3B8] hover:bg-[#FAFAF8]'
                }`}
                onClick={() => onSelectPlaceId(item.placeId)}
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-mono text-xs font-semibold text-[#0E7490]">
                    {item.startTime}–{item.endTime}
                  </span>
                  <div className="flex items-center gap-1.5">
                    <span
                      className={`rounded-full px-2 py-0.5 text-xs font-medium ring-1 ${CATEGORY_STYLES[item.category]}`}
                    >
                      {item.category}
                    </span>
                    <span className="text-xs font-medium text-[#334155]">
                      {formatEur(item.estimatedCostEur)}
                    </span>
                  </div>
                </div>
                <div className="mt-1 text-sm font-semibold text-[#0F172A]">
                  {item.title}
                </div>
                {item.rationale && (
                  <p className="mt-1 text-xs text-[#475569]">{item.rationale}</p>
                )}
              </button>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
