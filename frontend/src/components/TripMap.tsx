import { useEffect, useMemo, useState } from 'react';
import L from 'leaflet';
import { MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet';
import { Check, Clock, Info, MapPin, Star, Utensils } from 'lucide-react';
import type { Place, PlaceCategory, Station } from '../api/schemas';
import {
  formatCuisine,
  formatDistance,
  formatOpeningHoursForDate,
} from '../utils/format';

export type MapFilter = 'ALL' | 'SIGHT' | 'MUSEUM' | 'DINING';

interface TripMapProps {
  places: Place[];
  destinationStation?: Station | null;
  selectedPlaceId?: string | null;
  plannedPlaceIds?: Set<string>;
  tripDate?: string;
  isPublicHoliday?: boolean;
  onSelectPlace: (place: Place) => void;
  onTogglePlaceInPlan?: (place: Place) => void;
}

const PIN_COLORS: Record<PlaceCategory | 'STATION', string> = {
  SIGHT: '#C2410C',
  MUSEUM: '#0E7490',
  RESTAURANT: '#B45309',
  CAFE: '#B45309',
  STATION: '#0F172A',
};

function createPinIcon(kind: PlaceCategory | 'STATION', selected: boolean): L.DivIcon {
  const color = PIN_COLORS[kind];
  const size = selected ? 28 : kind === 'STATION' ? 24 : 20;
  const ring = selected ? '0 0 0 3px rgba(194,65,12,0.35)' : '0 2px 6px rgba(15,23,42,0.3)';
  const label = kind === 'STATION' ? 'S' : kind === 'MUSEUM' ? 'M' : kind === 'SIGHT' ? 'P' : 'D';
  return L.divIcon({
    className: 'trippulse-pin',
    html: `<span style="display:flex;align-items:center;justify-content:center;width:${size}px;height:${size}px;border-radius:9999px;background:${color};color:#fff;font-size:10px;font-weight:700;border:2px solid #fff;box-shadow:${ring};">${label}</span>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -size / 2],
  });
}

function MapBoundsController({ points }: { points: [number, number][] }) {
  const map = useMap();

  useEffect(() => {
    if (points.length === 0) return;
    if (points.length === 1) {
      map.setView(points[0], 14);
      return;
    }
    const bounds = L.latLngBounds(points);
    map.fitBounds(bounds, { padding: [36, 36], maxZoom: 15 });
  }, [map, points]);

  return null;
}

function matchesFilter(place: Place, filter: MapFilter): boolean {
  if (filter === 'ALL') return true;
  if (filter === 'DINING') return place.category === 'RESTAURANT' || place.category === 'CAFE';
  return place.category === filter;
}

export function TripMap({
  places,
  destinationStation,
  selectedPlaceId,
  plannedPlaceIds,
  tripDate,
  isPublicHoliday = false,
  onSelectPlace,
  onTogglePlaceInPlan,
}: TripMapProps) {
  const [filter, setFilter] = useState<MapFilter>('ALL');

  const counts = useMemo(
    () => ({
      ALL: places.length,
      SIGHT: places.filter((p) => p.category === 'SIGHT').length,
      MUSEUM: places.filter((p) => p.category === 'MUSEUM').length,
      DINING: places.filter((p) => p.category === 'RESTAURANT' || p.category === 'CAFE').length,
    }),
    [places],
  );

  const visiblePlaces = useMemo(
    () => places.filter((place) => matchesFilter(place, filter)),
    [places, filter],
  );

  const boundsPoints = useMemo<[number, number][]>(() => {
    const pts: [number, number][] = visiblePlaces.map((p) => [p.lat, p.lon]);
    if (destinationStation) {
      pts.push([destinationStation.lat, destinationStation.lon]);
    }
    return pts;
  }, [visiblePlaces, destinationStation]);

  const initialCenter: [number, number] = destinationStation
    ? [destinationStation.lat, destinationStation.lon]
    : visiblePlaces[0]
      ? [visiblePlaces[0].lat, visiblePlaces[0].lon]
      : [51.906, 10.429];

  const filters: { id: MapFilter; label: string; count: number }[] = [
    { id: 'ALL', label: 'All', count: counts.ALL },
    { id: 'SIGHT', label: 'Sights', count: counts.SIGHT },
    { id: 'MUSEUM', label: 'Museums', count: counts.MUSEUM },
    { id: 'DINING', label: 'Dining', count: counts.DINING },
  ];

  return (
    <section className="rounded-xl border border-[#E2E8F0] bg-white p-4 shadow-sm">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <MapPin className="h-4 w-4 text-[#0E7490]" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-[#0F172A]">Live Categorized Map</h2>
        </div>

        <div
          className="flex flex-wrap gap-2"
          role="group"
          aria-label="Map category filters"
        >
          {filters.map((item) => {
            const active = filter === item.id;
            return (
              <button
                key={item.id}
                type="button"
                aria-pressed={active}
                className={`inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-full border px-3 py-1 text-xs font-medium transition-colors ${
                  active
                    ? 'border-[#0F172A] bg-[#0F172A] text-white'
                    : 'border-[#CBD5E1] bg-white text-[#0F172A] hover:border-[#0F172A]'
                }`}
                onClick={() => setFilter(item.id)}
              >
                <span>{item.label}</span>
                <span
                  className={`rounded-full px-1.5 py-0.5 text-[11px] font-semibold leading-none ${
                    active ? 'bg-white/20 text-white' : 'bg-[#F1F5F9] text-[#475569]'
                  }`}
                >
                  {item.count}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      <div className="h-[360px] w-full rounded-lg border border-[#E2E8F0]">
        <MapContainer
          center={initialCenter}
          zoom={14}
          scrollWheelZoom={false}
          className="h-full w-full rounded-lg"
        >
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <MapBoundsController points={boundsPoints} />

          {destinationStation && (
            <Marker
              position={[destinationStation.lat, destinationStation.lon]}
              icon={createPinIcon('STATION', false)}
            >
              <Popup>
                <div className="space-y-1 text-xs">
                  <div className="font-semibold text-[#0F172A]">
                    {destinationStation.name}
                  </div>
                  <div className="text-[#475569]">Destination station</div>
                </div>
              </Popup>
            </Marker>
          )}

          {visiblePlaces.map((place) => (
            <Marker
              key={place.id}
              position={[place.lat, place.lon]}
              icon={createPinIcon(place.category, selectedPlaceId === place.id)}
            >
              <Popup>
                <div className="min-w-[180px] space-y-1.5 text-xs">
                  <div className="font-semibold text-[#0F172A]">{place.name}</div>
                  <div className="flex flex-wrap items-center gap-2 text-[#475569]">
                    <span>{place.category}</span>
                    <span>· {formatDistance(place.distanceMeters)}</span>
                    {place.rating != null && (
                      <span className="inline-flex items-center gap-0.5 font-medium text-[#B45309]">
                        ★ {place.rating.toFixed(1)}
                      </span>
                    )}
                    {place.priceLevel && <span>· {place.priceLevel}</span>}
                  </div>
                  <div className="mt-1 flex items-center justify-end gap-1.5">
                    {onTogglePlaceInPlan && (
                      <button
                        type="button"
                        className={`inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded border px-2 py-1 text-xs font-medium transition-colors ${
                          plannedPlaceIds?.has(place.id)
                            ? 'border-[#10B981]/40 bg-[#ECFDF5] text-[#047857]'
                            : 'border-[#CBD5E1] bg-white text-[#0F172A] hover:border-[#0E7490] hover:text-[#0E7490]'
                        }`}
                        onClick={() => onTogglePlaceInPlan(place)}
                      >
                        {plannedPlaceIds?.has(place.id) ? (
                          <>
                            <Check className="h-3 w-3" aria-hidden="true" />
                            In plan
                          </>
                        ) : (
                          '+ Add'
                        )}
                      </button>
                    )}
                    <button
                      type="button"
                      className="inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded bg-[#C2410C] px-2.5 py-1 text-xs font-medium text-white hover:bg-[#9A3412]"
                      onClick={() => onSelectPlace(place)}
                    >
                      Details
                    </button>
                  </div>
                </div>
              </Popup>
            </Marker>
          ))}
        </MapContainer>
      </div>

      <div className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-2">
        {visiblePlaces.map((place) => {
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
              className={`flex flex-col justify-between rounded-lg border p-3 transition-colors ${
                isSelected
                  ? 'border-[#C2410C] bg-[#FFF7ED]/50'
                  : 'border-[#E2E8F0] bg-[#FAFAF8]'
              }`}
            >
              <div className="space-y-1">
                <div className="flex flex-wrap items-center justify-between gap-1.5">
                  <span className="text-[11px] font-semibold uppercase tracking-wide text-[#0E7490]">
                    {place.category}
                  </span>
                  <span className="text-xs text-[#475569]">
                    {formatDistance(place.distanceMeters)}
                  </span>
                </div>

                <h3 className="text-sm font-semibold text-[#0F172A]">{place.name}</h3>

                <div className="flex flex-wrap items-center gap-2 text-xs text-[#475569]">
                  {place.rating != null && (
                    <span className="inline-flex items-center gap-1 font-medium text-[#B45309]">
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
                          ? 'inline-flex items-center gap-1 rounded-full bg-[#FFFBEB] px-2 py-0.5 font-medium text-[#B45309] ring-1 ring-[#F59E0B]/40'
                          : 'inline-flex items-center gap-1'
                      }
                    >
                      <Clock className="h-3 w-3" aria-hidden="true" />
                      {dayHours.label}
                    </span>
                  )}
                </div>

                {place.reviewSnippets && place.reviewSnippets.length > 0 && (
                  <p className="line-clamp-2 text-xs italic text-[#475569]">
                    &ldquo;{place.reviewSnippets[0]}&rdquo;
                  </p>
                )}
              </div>

              <div className="mt-2.5 flex items-center justify-end gap-1.5 pt-1">
                {onTogglePlaceInPlan && (
                  <button
                    type="button"
                    className={`inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-md border px-2.5 py-1 text-xs font-medium transition-colors ${
                      plannedPlaceIds?.has(place.id)
                        ? 'border-[#10B981]/40 bg-[#ECFDF5] text-[#047857]'
                        : 'border-[#CBD5E1] bg-white text-[#0F172A] hover:border-[#0E7490] hover:text-[#0E7490]'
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
                  className="inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-md bg-[#C2410C] px-2.5 py-1 text-xs font-medium text-white transition-colors hover:bg-[#9A3412]"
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
          <p className="col-span-full rounded-lg border border-dashed border-[#CBD5E1] bg-[#FAFAF8] p-4 text-center text-xs text-[#475569]">
            No places match this category filter.
          </p>
        )}
      </div>
    </section>
  );
}
