import { useState, type FormEvent } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Clock,
  Euro,
  Loader2,
  Sparkles,
  Umbrella,
  X,
} from 'lucide-react';
import type { ItinerarySummary, PlaceCategory } from '../api/schemas';
import { formatEur } from '../utils/format';

interface ItineraryPanelProps {
  itinerary: ItinerarySummary;
  selectedPlaceId?: string | null;
  onSelectPlaceId: (placeId: string) => void;
  onRemoveItem?: (placeId: string) => void;
  onMoveItem?: (index: number, direction: 'up' | 'down') => void;
  onRefineWithAi?: (instruction: string) => void;
  isRefining?: boolean;
}

const AI_QUICK_CHIPS = ['More museums', 'Only 1 food stop', 'Under €20'];

const CATEGORY_DOT_COLORS: Record<PlaceCategory, string> = {
  SIGHT: 'bg-[#C2410C]',
  MUSEUM: 'bg-[#0F766E]',
  RESTAURANT: 'bg-[#B45309]',
  CAFE: 'bg-[#B45309]',
};

const CATEGORY_LABELS: Record<PlaceCategory, string> = {
  SIGHT: 'Sight',
  MUSEUM: 'Museum',
  RESTAURANT: 'Restaurant',
  CAFE: 'Café',
};

export function ItineraryPanel({
  itinerary,
  selectedPlaceId,
  onSelectPlaceId,
  onRemoveItem,
  onMoveItem,
  onRefineWithAi,
  isRefining = false,
}: ItineraryPanelProps) {
  const [instruction, setInstruction] = useState('');

  const stopCount = itinerary.items.length;
  const budgetRatio =
    itinerary.budgetEur > 0
      ? Math.min(100, Math.round((itinerary.totalEstimatedCostEur / itinerary.budgetEur) * 100))
      : 0;
  const overBudget = itinerary.totalEstimatedCostEur > itinerary.budgetEur;

  function handleRefineSubmit(event: FormEvent) {
    event.preventDefault();
    const trimmed = instruction.trim();
    if (!trimmed || !onRefineWithAi || isRefining) return;
    onRefineWithAi(trimmed);
    setInstruction('');
  }

  return (
    <section className="tp-card p-4 sm:p-5">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Clock className="h-4 w-4 text-[#C2410C]" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-[#1C1917]">Day-Trip Timeline</h2>
        </div>
        <span className="text-xs font-medium text-[#57534E] tabular-nums">
          {stopCount} {stopCount === 1 ? 'stop' : 'stops'}
        </span>
      </div>

      {itinerary.summary && (
        <p className="mb-3 text-xs leading-relaxed text-[#57534E]">{itinerary.summary}</p>
      )}

      <div className="mb-4 rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3">
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
          <span className="inline-flex items-center gap-1 font-medium text-[#57534E]">
            <Euro className="h-3.5 w-3.5" aria-hidden="true" />
            Estimated spend
          </span>
          <span
            className={`font-semibold tabular-nums ${
              overBudget ? 'text-[#B91C1C]' : 'text-[#1C1917]'
            }`}
          >
            {formatEur(itinerary.totalEstimatedCostEur)} / {formatEur(itinerary.budgetEur)}
          </span>
        </div>
        <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-[#E5DFD3]">
          <div
            className={`h-full rounded-full transition-all ${
              overBudget ? 'bg-[#B91C1C]' : 'bg-[#0F766E]'
            }`}
            style={{ width: `${budgetRatio}%` }}
          />
        </div>
      </div>

      {onRefineWithAi && (
        <div className="mb-4 space-y-2.5 rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#1C1917]">
              <Sparkles className="h-3.5 w-3.5 text-[#0F766E]" aria-hidden="true" />
              Customize with AI
            </span>
            <div className="flex flex-wrap gap-1.5">
              {AI_QUICK_CHIPS.map((chip) => (
                <button
                  key={chip}
                  type="button"
                  disabled={isRefining}
                  className="shrink-0 cursor-pointer whitespace-nowrap rounded-full border border-[#D6CFC2] bg-white px-2.5 py-0.5 text-[11px] font-medium text-[#1C1917] transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-60"
                  onClick={() => onRefineWithAi(chip)}
                >
                  {chip}
                </button>
              ))}
            </div>
          </div>
          <form onSubmit={handleRefineSubmit} className="flex items-center gap-2">
            <label htmlFor="ai-refine-input" className="sr-only">
              Customize itinerary with AI
            </label>
            <input
              id="ai-refine-input"
              type="text"
              maxLength={300}
              value={instruction}
              onChange={(e) => setInstruction(e.target.value)}
              disabled={isRefining}
              placeholder="Ask AI to adjust (e.g. add Sprengel Museum, fewer cafes)..."
              className="min-w-0 flex-1 rounded-lg border border-[#D6CFC2] bg-white px-2.5 py-1.5 text-xs text-[#1C1917] placeholder:text-[#57534E]/80 focus-visible:border-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#0F766E]/25 disabled:opacity-60"
            />
            <button
              type="submit"
              disabled={isRefining || instruction.trim().length === 0}
              className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#0F766E] px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-[#115E59] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#0F766E]/40 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {isRefining && (
                <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
              )}
              Adjust
            </button>
          </form>
        </div>
      )}

      {itinerary.weatherAdvisory && (
        <p className="mb-3.5 flex items-center gap-1.5 rounded-xl border border-[#F59E0B]/40 bg-[#FFFBEB] px-3 py-2 text-xs text-[#78350F]">
          <Umbrella className="h-3.5 w-3.5 shrink-0 text-[#B45309]" aria-hidden="true" />
          <span>{itinerary.weatherAdvisory}</span>
        </p>
      )}

      <ol className="space-y-0">
        {itinerary.items.map((item, idx) => {
          const isSelected = selectedPlaceId === item.placeId;
          const isLast = idx === itinerary.items.length - 1;
          const hasActions = Boolean(onMoveItem || onRemoveItem);
          return (
            <li
              key={`${item.placeId}-${item.startTime}-${idx}`}
              className="flex items-stretch gap-3"
            >
              <div className="flex w-3 shrink-0 flex-col items-center pt-4">
                <span
                  className={`h-2.5 w-2.5 shrink-0 rounded-full ring-2 ring-white ${CATEGORY_DOT_COLORS[item.category]}`}
                  aria-hidden="true"
                />
                {!isLast && (
                  <span
                    className="mt-1 w-px flex-1 bg-[#E5DFD3]"
                    aria-hidden="true"
                  />
                )}
              </div>

              <div className={`min-w-0 flex-1 ${isLast ? '' : 'pb-2.5'}`}>
                <div
                  className={`flex items-start gap-2 rounded-xl border p-3 transition-colors ${
                    isSelected
                      ? 'border-[#C2410C] bg-[#FFF7ED]/70'
                      : 'border-[#E5DFD3] bg-[#FAF8F4]/70 hover:border-[#D6CFC2] hover:bg-white'
                  }`}
                >
                  <button
                    type="button"
                    className="min-w-0 flex-1 shrink-0 cursor-pointer whitespace-nowrap text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
                    onClick={() => onSelectPlaceId(item.placeId)}
                  >
                    <div className="whitespace-normal">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="font-mono text-xs font-semibold text-[#0F766E] tabular-nums">
                          {item.startTime}–{item.endTime}
                        </span>
                        <div className="flex items-center gap-2 text-xs text-[#57534E]">
                          <span className="font-medium">{CATEGORY_LABELS[item.category]}</span>
                          <span aria-hidden="true">·</span>
                          <span className="font-semibold text-[#1C1917] tabular-nums">
                            {formatEur(item.estimatedCostEur)}
                          </span>
                        </div>
                      </div>
                      <div className="mt-1 text-sm font-semibold text-[#1C1917]">
                        {item.title}
                      </div>
                      {item.rationale && (
                        <p className="mt-1 text-xs leading-relaxed text-[#57534E]">
                          {item.rationale}
                        </p>
                      )}
                    </div>
                  </button>

                  {hasActions && (
                    <div className="flex shrink-0 flex-col gap-1">
                      {onMoveItem && (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            disabled={idx === 0}
                            aria-label={`Move ${item.title} up`}
                            className="shrink-0 cursor-pointer whitespace-nowrap rounded-md border border-[#D6CFC2] bg-white p-1 text-[#57534E] transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-40"
                            onClick={() => onMoveItem(idx, 'up')}
                          >
                            <ArrowUp className="h-3 w-3" aria-hidden="true" />
                          </button>
                          <button
                            type="button"
                            disabled={idx === itinerary.items.length - 1}
                            aria-label={`Move ${item.title} down`}
                            className="shrink-0 cursor-pointer whitespace-nowrap rounded-md border border-[#D6CFC2] bg-white p-1 text-[#57534E] transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-40"
                            onClick={() => onMoveItem(idx, 'down')}
                          >
                            <ArrowDown className="h-3 w-3" aria-hidden="true" />
                          </button>
                        </div>
                      )}
                      {onRemoveItem && (
                        <button
                          type="button"
                          aria-label={`Remove ${item.title}`}
                          className="inline-flex shrink-0 cursor-pointer items-center justify-center whitespace-nowrap rounded-md border border-[#FCA5A5] bg-white p-1 text-[#991B1B] transition-colors hover:bg-[#FEF2F2] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
                          onClick={() => onRemoveItem(item.placeId)}
                        >
                          <X className="h-3 w-3" aria-hidden="true" />
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
