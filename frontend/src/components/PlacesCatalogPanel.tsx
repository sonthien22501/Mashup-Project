import { useEffect, useMemo, useState } from 'react';
import { Check, ChevronLeft, ChevronRight, Clock, Compass, Info, Star, Utensils } from 'lucide-react';
import type { Place, PlaceCategory } from '../api/schemas';
import {
  formatCuisine,
  formatDistance,
  formatOpeningHoursForDate,
} from '../utils/format';

export type MapFilter = 'ALL' | 'SIGHT' | 'MUSEUM' | 'DINING';

export const PAGE_SIZE = 10;

export const CATEGORY_DOT_CLASS: Record<PlaceCategory, string> = {
  SIGHT: 'bg-[#C2410C]',
  MUSEUM: 'bg-[#0F766E]',
  RESTAURANT: 'bg-[#B45309]',
  CAFE: 'bg-[#B45309]',
};

export const CATEGORY_LABEL: Record<PlaceCategory, string> = {
  SIGHT: 'Sight',
  MUSEUM: 'Museum',
  RESTAURANT: 'Restaurant',
  CAFE: 'Café',
};

export function buildPageNumbers(
  currentPage: number,
  totalPages: number,
): Array<number | 'ellipsis'> {
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, idx) => idx + 1);
  }
  const pages: Array<number | 'ellipsis'> = [1];
  const start = Math.max(2, currentPage - 1);
  const end = Math.min(totalPages - 1, currentPage + 1);
  if (start > 2) pages.push('ellipsis');
  for (let p = start; p <= end; p += 1) {
    pages.push(p);
  }
  if (end < totalPages - 1) pages.push('ellipsis');
  pages.push(totalPages);
  return pages;
}

export function matchesMapFilter(place: Place, filter: MapFilter): boolean {
  if (filter === 'ALL') return true;
  if (filter === 'DINING') return place.category === 'RESTAURANT' || place.category === 'CAFE';
  return place.category === filter;
}

export function countPlacesByFilter(places: Place[]): Record<MapFilter, number> {
  return {
    ALL: places.length,
    SIGHT: places.filter((p) => p.category === 'SIGHT').length,
    MUSEUM: places.filter((p) => p.category === 'MUSEUM').length,
    DINING: places.filter((p) => p.category === 'RESTAURANT' || p.category === 'CAFE').length,
  };
}

interface CategoryFilterBarProps {
  filter: MapFilter;
  counts: Record<MapFilter, number>;
  ariaLabel: string;
  onFilterChange: (filter: MapFilter) => void;
}

export function CategoryFilterBar({
  filter,
  counts,
  ariaLabel,
  onFilterChange,
}: CategoryFilterBarProps) {
  const filters: { id: MapFilter; label: string; count: number }[] = [
    { id: 'ALL', label: 'All', count: counts.ALL },
    { id: 'SIGHT', label: 'Sights', count: counts.SIGHT },
    { id: 'MUSEUM', label: 'Museums', count: counts.MUSEUM },
    { id: 'DINING', label: 'Dining', count: counts.DINING },
  ];

  return (
    <div
      className="inline-flex flex-wrap gap-1 rounded-xl border border-[#E5DFD3] bg-[#F3EFE7] p-1"
      role="group"
      aria-label={ariaLabel}
    >
      {filters.map((item) => {
        const active = filter === item.id;
        return (
          <button
            key={item.id}
            type="button"
            aria-pressed={active}
            className={`inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg px-2.5 py-1 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
              active
                ? 'bg-[#1C1917] text-white shadow-xs'
                : 'text-[#57534E] hover:text-[#1C1917]'
            }`}
            onClick={() => onFilterChange(item.id)}
          >
            <span>{item.label}</span>
            <span
              className={`rounded-full px-1.5 py-0.5 text-[11px] font-semibold leading-none tabular-nums ${
                active ? 'bg-white/20 text-white' : 'bg-white/80 text-[#57534E]'
              }`}
            >
              {item.count}
            </span>
          </button>
        );
      })}
    </div>
  );
}

interface PlacesCatalogGridProps {
  places: Place[];
  filter: MapFilter;
  selectedPlaceId?: string | null;
  plannedPlaceIds?: Set<string>;
  tripDate?: string;
  isPublicHoliday?: boolean;
  onSelectPlace: (place: Place) => void;
  onTogglePlaceInPlan?: (place: Place) => void;
  className?: string;
}

export function PlacesCatalogGrid({
  places,
  filter,
  selectedPlaceId,
  plannedPlaceIds,
  tripDate,
  isPublicHoliday = false,
  onSelectPlace,
  onTogglePlaceInPlan,
  className = 'mt-3.5',
}: PlacesCatalogGridProps) {
  const [currentPage, setCurrentPage] = useState(1);

  useEffect(() => {
    setCurrentPage(1);
  }, [filter, places]);

  const visiblePlaces = useMemo(
    () => places.filter((place) => matchesMapFilter(place, filter)),
    [places, filter],
  );

  const totalPages = Math.max(1, Math.ceil(visiblePlaces.length / PAGE_SIZE));
  const safePage = Math.min(currentPage, totalPages);
  const startIndex = (safePage - 1) * PAGE_SIZE;
  const paginatedPlaces = useMemo(
    () => visiblePlaces.slice(startIndex, startIndex + PAGE_SIZE),
    [visiblePlaces, startIndex],
  );
  const pageItems = useMemo(
    () => buildPageNumbers(safePage, totalPages),
    [safePage, totalPages],
  );

  return (
    <>
      <div className={`${className} grid grid-cols-1 gap-2.5 sm:grid-cols-2`}>
        {paginatedPlaces.map((place) => {
          const isSelected = selectedPlaceId === place.id;
          const cleanCuisine = formatCuisine(place.cuisine, 2);
          const dayHours = formatOpeningHoursForDate(
            place.openingHours,
            tripDate,
            isPublicHoliday,
          );
          return (
            <article
              key={place.id}
              className={`flex h-full flex-col justify-between rounded-xl border p-3.5 transition-all ${
                isSelected
                  ? 'border-[#C2410C] bg-[#FFF7ED]/60 shadow-sm'
                  : 'border-[#E5DFD3] bg-[#FAF8F4] hover:border-[#C2410C]/40 hover:bg-white hover:shadow-sm'
              }`}
            >
              <div className="space-y-1.5">
                <div className="flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1.5 text-xs font-medium text-[#57534E]">
                    <span
                      className={`h-2 w-2 rounded-full ${CATEGORY_DOT_CLASS[place.category]}`}
                      aria-hidden="true"
                    />
                    {CATEGORY_LABEL[place.category]}
                  </span>
                  <span className="text-xs font-medium text-[#57534E] tabular-nums">
                    {formatDistance(place.distanceMeters)}
                  </span>
                </div>

                <h3 className="text-sm font-semibold leading-snug text-[#1C1917]">
                  {place.name}
                </h3>

                <div className="flex flex-wrap items-center gap-2 text-xs text-[#57534E]">
                  {place.rating != null && (
                    <span className="inline-flex items-center gap-1 font-medium text-[#92400E] tabular-nums">
                      <Star className="h-3.5 w-3.5 fill-[#B45309] text-[#B45309]" aria-hidden="true" />
                      {place.rating.toFixed(1)}
                      {place.reviewCount != null ? ` (${place.reviewCount})` : ''}
                    </span>
                  )}
                  {place.priceLevel && <span>{place.priceLevel}</span>}
                  {cleanCuisine && (
                    <span className="inline-flex items-center gap-1">
                      <Utensils className="h-3 w-3" aria-hidden="true" />
                      {cleanCuisine}
                    </span>
                  )}
                  {dayHours && (
                    <span
                      className={
                        dayHours.isClosed
                          ? 'inline-flex items-center gap-1 rounded-full bg-[#FFFBEB] px-2 py-0.5 font-medium text-[#92400E] ring-1 ring-[#F59E0B]/40'
                          : 'inline-flex items-center gap-1 tabular-nums'
                      }
                    >
                      <Clock className="h-3 w-3" aria-hidden="true" />
                      {dayHours.label}
                    </span>
                  )}
                </div>

                {place.reviewSnippets && place.reviewSnippets.length > 0 && (
                  <p className="line-clamp-2 text-xs italic text-[#57534E]">
                    &ldquo;{place.reviewSnippets[0]}&rdquo;
                  </p>
                )}
              </div>

              <div className="mt-3 flex items-center justify-end gap-1.5 pt-1">
                {onTogglePlaceInPlan && (
                  <button
                    type="button"
                    className={`inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-lg border px-2.5 py-1 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
                      plannedPlaceIds?.has(place.id)
                        ? 'border-[#10B981]/40 bg-[#ECFDF5] text-[#047857]'
                        : 'border-[#D6CFC2] bg-white text-[#1C1917] hover:border-[#0F766E] hover:text-[#0F766E]'
                    }`}
                    onClick={() => onTogglePlaceInPlan(place)}
                  >
                    {plannedPlaceIds?.has(place.id) ? (
                      <>
                        <Check className="h-3.5 w-3.5" aria-hidden="true" />
                        In plan
                      </>
                    ) : (
                      '+ Add'
                    )}
                  </button>
                )}
                <button
                  type="button"
                  className="inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-lg bg-[#C2410C] px-2.5 py-1 text-xs font-medium text-white transition-colors hover:bg-[#9A3412] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
                  onClick={() => onSelectPlace(place)}
                >
                  <Info className="h-3.5 w-3.5" aria-hidden="true" />
                  Details
                </button>
              </div>
            </article>
          );
        })}

        {visiblePlaces.length === 0 && (
          <p className="col-span-full rounded-xl border border-dashed border-[#D6CFC2] bg-[#FAF8F4] p-4 text-center text-xs text-[#57534E]">
            No places match this category filter.
          </p>
        )}
      </div>

      {totalPages > 1 && (
        <nav
          aria-label="Places pagination"
          className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-[#E5DFD3] pt-3"
        >
          <span className="text-xs font-medium text-[#57534E] tabular-nums">
            Showing {startIndex + 1}–{Math.min(startIndex + PAGE_SIZE, visiblePlaces.length)} of{' '}
            {visiblePlaces.length}
          </span>
          <div className="flex items-center gap-1">
            <button
              type="button"
              aria-label="Previous page"
              disabled={safePage <= 1}
              className="inline-flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-[#D6CFC2] bg-white text-[#1C1917] transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-40"
              onClick={() => setCurrentPage((page) => Math.max(1, page - 1))}
            >
              <ChevronLeft className="h-4 w-4" aria-hidden="true" />
            </button>
            {pageItems.map((item, idx) =>
              item === 'ellipsis' ? (
                <span
                  key={`ellipsis-${idx}`}
                  className="px-1.5 text-xs text-[#57534E]"
                  aria-hidden="true"
                >
                  …
                </span>
              ) : (
                <button
                  key={item}
                  type="button"
                  aria-current={item === safePage ? 'page' : undefined}
                  className={`inline-flex h-8 min-w-8 shrink-0 cursor-pointer items-center justify-center rounded-lg px-2 text-xs font-semibold tabular-nums transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
                    item === safePage
                      ? 'bg-[#1C1917] text-white'
                      : 'border border-[#D6CFC2] bg-white text-[#1C1917] hover:border-[#0F766E] hover:text-[#0F766E]'
                  }`}
                  onClick={() => setCurrentPage(item)}
                >
                  {item}
                </button>
              ),
            )}
            <button
              type="button"
              aria-label="Next page"
              disabled={safePage >= totalPages}
              className="inline-flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-[#D6CFC2] bg-white text-[#1C1917] transition-colors hover:border-[#0F766E] hover:text-[#0F766E] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-40"
              onClick={() => setCurrentPage((page) => Math.min(totalPages, page + 1))}
            >
              <ChevronRight className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        </nav>
      )}
    </>
  );
}

interface PlacesCatalogPanelProps {
  places: Place[];
  filter: MapFilter;
  onFilterChange: (filter: MapFilter) => void;
  selectedPlaceId?: string | null;
  plannedPlaceIds?: Set<string>;
  tripDate?: string;
  isPublicHoliday?: boolean;
  onSelectPlace: (place: Place) => void;
  onTogglePlaceInPlan?: (place: Place) => void;
}

export function PlacesCatalogPanel({
  places,
  filter,
  onFilterChange,
  selectedPlaceId,
  plannedPlaceIds,
  tripDate,
  isPublicHoliday = false,
  onSelectPlace,
  onTogglePlaceInPlan,
}: PlacesCatalogPanelProps) {
  const counts = useMemo(() => countPlacesByFilter(places), [places]);

  return (
    <section className="tp-card p-4 sm:p-5">
      <div className="mb-3.5 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Compass className="h-4 w-4 text-[#0F766E]" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-[#1C1917]">Explore Places</h2>
        </div>

        <CategoryFilterBar
          filter={filter}
          counts={counts}
          ariaLabel="Places category filters"
          onFilterChange={onFilterChange}
        />
      </div>

      <PlacesCatalogGrid
        places={places}
        filter={filter}
        selectedPlaceId={selectedPlaceId}
        plannedPlaceIds={plannedPlaceIds}
        tripDate={tripDate}
        isPublicHoliday={isPublicHoliday}
        onSelectPlace={onSelectPlace}
        onTogglePlaceInPlan={onTogglePlaceInPlan}
        className=""
      />
    </section>
  );
}
