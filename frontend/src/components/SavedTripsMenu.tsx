import { useEffect, useRef, useState } from 'react';
import { ChevronDown, History } from 'lucide-react';
import {
  formatShortPlaceLabel,
  formatTravelMode,
  type SavedTripSummary,
} from '../utils/format';

export interface SavedTripsMenuProps {
  savedTrips: SavedTripSummary[];
  onSelectTrip: (tripId: string) => void;
}

export function SavedTripsMenu({ savedTrips, onSelectTrip }: SavedTripsMenuProps) {
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!isOpen) return;

    function handlePointerDown(event: PointerEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    }

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setIsOpen(false);
        triggerRef.current?.focus();
      }
    }

    document.addEventListener('pointerdown', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen]);

  function handleToggle() {
    setIsOpen((open) => !open);
  }

  function handleSelect(tripId: string) {
    setIsOpen(false);
    onSelectTrip(tripId);
  }

  return (
    <div ref={containerRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        aria-label="Load saved trip"
        aria-haspopup="menu"
        aria-expanded={isOpen}
        className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border border-[#D6CFC2] bg-white px-3 py-1.5 text-xs font-medium text-[#1C1917] shadow-2xs transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
        onClick={handleToggle}
      >
        <History className="h-3.5 w-3.5 shrink-0 text-[#57534E]" aria-hidden="true" />
        <span className="tabular-nums">Saved trips ({savedTrips.length})</span>
        <ChevronDown
          className={`h-3.5 w-3.5 shrink-0 text-[#57534E] transition-transform ${
            isOpen ? 'rotate-180' : ''
          }`}
          aria-hidden="true"
        />
      </button>

      {isOpen && (
        <div
          role="menu"
          aria-label="Saved trips"
          className="absolute right-0 top-full z-40 mt-2 max-h-80 w-80 max-w-[calc(100vw-2rem)] overflow-y-auto rounded-xl border border-[#E5DFD3] bg-white p-1.5 shadow-[0_10px_28px_rgba(28,25,23,0.12),0_2px_6px_rgba(28,25,23,0.06)] sm:w-96"
        >
          {savedTrips.map((item) => {
            const fullRouteLabel = `${item.origin} → ${item.destination}`;
            const shortRouteLabel = `${formatShortPlaceLabel(item.origin)} → ${formatShortPlaceLabel(item.destination)}`;
            return (
              <button
                key={item.tripId}
                type="button"
                role="menuitem"
                className="flex w-full shrink-0 cursor-pointer flex-col gap-1 whitespace-nowrap rounded-lg px-3 py-2 text-left transition-colors hover:bg-[#FAF8F4] focus-visible:bg-[#FAF8F4] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
                onClick={() => handleSelect(item.tripId)}
              >
                <span
                  title={fullRouteLabel}
                  className="block w-full truncate text-sm font-semibold text-[#1C1917]"
                >
                  {shortRouteLabel}
                </span>
                <span className="flex flex-wrap items-center gap-2 text-xs text-[#57534E]">
                  {item.shortCode && (
                    <span className="rounded bg-[#F3EFE7] px-1.5 py-0.5 font-mono text-[11px] font-medium text-[#1C1917]">
                      {item.shortCode}
                    </span>
                  )}
                  <span className="tabular-nums">{item.date}</span>
                  <span aria-hidden="true">·</span>
                  <span>{formatTravelMode(item.travelMode)}</span>
                </span>
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
