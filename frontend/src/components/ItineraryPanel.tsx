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
  onRemoveItem,
  onMoveItem,
  onRefineWithAi,
  isRefining = false,
}: ItineraryPanelProps) {
  const [instruction, setInstruction] = useState('');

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

      {onRefineWithAi && (
        <div className="mb-4 space-y-2 rounded-lg border border-[#E2E8F0] bg-[#FAFAF8] p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#0F172A]">
              <Sparkles className="h-3.5 w-3.5 text-[#0E7490]" aria-hidden="true" />
              Customize with AI
            </span>
            <div className="flex flex-wrap gap-1.5">
              {AI_QUICK_CHIPS.map((chip) => (
                <button
                  key={chip}
                  type="button"
                  disabled={isRefining}
                  className="shrink-0 cursor-pointer whitespace-nowrap rounded-full border border-[#CBD5E1] bg-white px-2.5 py-0.5 text-[11px] font-medium text-[#334155] transition-colors hover:border-[#0E7490] hover:text-[#0E7490] disabled:cursor-not-allowed disabled:opacity-60"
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
              className="min-w-0 flex-1 rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1.5 text-xs text-[#0F172A] placeholder:text-[#64748B] focus:border-[#0E7490] focus:outline-none disabled:opacity-60"
            />
            <button
              type="submit"
              disabled={isRefining || instruction.trim().length === 0}
              className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-md bg-[#0E7490] px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-[#155E75] disabled:cursor-not-allowed disabled:opacity-60"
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
        <p className="mb-3 flex items-center gap-1.5 rounded-lg bg-[#FFFBEB] px-3 py-2 text-xs text-[#78350F]">
          <Umbrella className="h-3.5 w-3.5 shrink-0 text-[#B45309]" aria-hidden="true" />
          <span>{itinerary.weatherAdvisory}</span>
        </p>
      )}

      <ol className="space-y-2.5">
        {itinerary.items.map((item, idx) => {
          const isSelected = selectedPlaceId === item.placeId;
          const hasActions = Boolean(onMoveItem || onRemoveItem);
          return (
            <li key={`${item.placeId}-${item.startTime}-${idx}`}>
              <div
                className={`flex items-start gap-2 rounded-lg border p-3 transition-colors ${
                  isSelected
                    ? 'border-[#C2410C] bg-[#FFF7ED]/60'
                    : 'border-[#E2E8F0] bg-white hover:border-[#94A3B8] hover:bg-[#FAFAF8]'
                }`}
              >
                <button
                  type="button"
                  className="min-w-0 flex-1 shrink-0 cursor-pointer whitespace-nowrap text-left"
                  onClick={() => onSelectPlaceId(item.placeId)}
                >
                  <div className="whitespace-normal">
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
                          className="shrink-0 cursor-pointer whitespace-nowrap rounded border border-[#CBD5E1] bg-white p-1 text-[#334155] transition-colors hover:border-[#0E7490] hover:text-[#0E7490] disabled:cursor-not-allowed disabled:opacity-40"
                          onClick={() => onMoveItem(idx, 'up')}
                        >
                          <ArrowUp className="h-3 w-3" aria-hidden="true" />
                        </button>
                        <button
                          type="button"
                          disabled={idx === itinerary.items.length - 1}
                          aria-label={`Move ${item.title} down`}
                          className="shrink-0 cursor-pointer whitespace-nowrap rounded border border-[#CBD5E1] bg-white p-1 text-[#334155] transition-colors hover:border-[#0E7490] hover:text-[#0E7490] disabled:cursor-not-allowed disabled:opacity-40"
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
                        className="inline-flex shrink-0 cursor-pointer items-center justify-center whitespace-nowrap rounded border border-[#FCA5A5] bg-white p-1 text-[#991B1B] transition-colors hover:bg-[#FEF2F2]"
                        onClick={() => onRemoveItem(item.placeId)}
                      >
                        <X className="h-3 w-3" aria-hidden="true" />
                      </button>
                    )}
                  </div>
                )}
              </div>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
