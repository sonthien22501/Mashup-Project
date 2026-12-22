import { useEffect, useMemo, useState } from 'react';
import L from 'leaflet';
import { MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet';
import { Check, MapPin } from 'lucide-react';
import type { Place, PlaceCategory, Station } from '../api/schemas';
import { formatDistance } from '../utils/format';
import {
  CATEGORY_LABEL,
  CategoryFilterBar,
  PlacesCatalogGrid,
  countPlacesByFilter,
  matchesMapFilter,
  type MapFilter,
} from './PlacesCatalogPanel';

export type { MapFilter };

interface TripMapProps {
  places: Place[];
  destinationStation?: Station | null;
  selectedPlaceId?: string | null;
  plannedPlaceIds?: Set<string>;
  tripDate?: string;
  isPublicHoliday?: boolean;
  filter?: MapFilter;
  onFilterChange?: (filter: MapFilter) => void;
  showPlacesList?: boolean;
  fillHeight?: boolean;
  onSelectPlace: (place: Place) => void;
  onTogglePlaceInPlan?: (place: Place) => void;
}

const PIN_COLORS: Record<PlaceCategory | 'STATION', string> = {
  SIGHT: '#C2410C',
  MUSEUM: '#0F766E',
  RESTAURANT: '#B45309',
  CAFE: '#B45309',
  STATION: '#1C1917',
};

function createPinIcon(kind: PlaceCategory | 'STATION', selected: boolean): L.DivIcon {
  const color = PIN_COLORS[kind];
  const size = selected ? 28 : kind === 'STATION' ? 24 : 20;
  const ring = selected ? '0 0 0 3px rgba(194,65,12,0.35)' : '0 2px 6px rgba(28,25,23,0.28)';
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
    const rafId = window.requestAnimationFrame(() => {
      if (typeof map.invalidateSize === 'function') {
        map.invalidateSize();
      }
    });
    return () => window.cancelAnimationFrame(rafId);
  }, [map]);

  useEffect(() => {
    if (typeof map.invalidateSize === 'function') {
      map.invalidateSize();
    }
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

export function TripMap({
  places,
  destinationStation,
  selectedPlaceId,
  plannedPlaceIds,
  tripDate,
  isPublicHoliday = false,
  filter,
  onFilterChange,
  showPlacesList = true,
  fillHeight = false,
  onSelectPlace,
  onTogglePlaceInPlan,
}: TripMapProps) {
  const [internalFilter, setInternalFilter] = useState<MapFilter>('ALL');
  const activeFilter = filter ?? internalFilter;

  const handleFilterChange = (next: MapFilter) => {
    if (onFilterChange) {
      onFilterChange(next);
    }
    if (filter === undefined) {
      setInternalFilter(next);
    }
  };

  const counts = useMemo(() => countPlacesByFilter(places), [places]);

  const visiblePlaces = useMemo(
    () => places.filter((place) => matchesMapFilter(place, activeFilter)),
    [places, activeFilter],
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

  const sectionClass = fillHeight
    ? 'tp-card flex h-full flex-col p-4 sm:p-5'
    : 'tp-card p-4 sm:p-5';
  const mapWrapperClass = fillHeight
    ? 'min-h-[400px] flex-1 w-full overflow-hidden rounded-xl border border-[#E5DFD3]'
    : 'h-[360px] w-full overflow-hidden rounded-xl border border-[#E5DFD3]';

  return (
    <section className={sectionClass}>
      <div className="mb-3.5 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <MapPin className="h-4 w-4 text-[#0F766E]" aria-hidden="true" />
          <h2 className="text-sm font-semibold text-[#1C1917]">Live Categorized Map</h2>
        </div>

        <CategoryFilterBar
          filter={activeFilter}
          counts={counts}
          ariaLabel="Map category filters"
          onFilterChange={handleFilterChange}
        />
      </div>

      <div className={mapWrapperClass}>
        <MapContainer
          center={initialCenter}
          zoom={14}
          scrollWheelZoom={false}
          className="h-full w-full"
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
                  <div className="font-semibold text-[#1C1917]">
                    {destinationStation.name}
                  </div>
                  <div className="text-[#57534E]">Destination station</div>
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
                  <div className="font-semibold text-[#1C1917]">{place.name}</div>
                  <div className="flex flex-wrap items-center gap-2 text-[#57534E]">
                    <span>{CATEGORY_LABEL[place.category]}</span>
                    <span className="tabular-nums">· {formatDistance(place.distanceMeters)}</span>
                    {place.rating != null && (
                      <span className="inline-flex items-center gap-0.5 font-medium text-[#92400E] tabular-nums">
                        ★ {place.rating.toFixed(1)}
                      </span>
                    )}
                    {place.priceLevel && <span>· {place.priceLevel}</span>}
                  </div>
                  <div className="mt-1 flex items-center justify-end gap-1.5">
                    {onTogglePlaceInPlan && (
                      <button
                        type="button"
                        className={`inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-md border px-2 py-1 text-xs font-medium transition-colors ${
                          plannedPlaceIds?.has(place.id)
                            ? 'border-[#10B981]/40 bg-[#ECFDF5] text-[#047857]'
                            : 'border-[#D6CFC2] bg-white text-[#1C1917] hover:border-[#0F766E] hover:text-[#0F766E]'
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
                      className="inline-flex shrink-0 cursor-pointer items-center gap-1 whitespace-nowrap rounded-md bg-[#C2410C] px-2.5 py-1 text-xs font-medium text-white hover:bg-[#9A3412]"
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

      {showPlacesList && (
        <PlacesCatalogGrid
          places={places}
          filter={activeFilter}
          selectedPlaceId={selectedPlaceId}
          plannedPlaceIds={plannedPlaceIds}
          tripDate={tripDate}
          isPublicHoliday={isPublicHoliday}
          onSelectPlace={onSelectPlace}
          onTogglePlaceInPlan={onTogglePlaceInPlan}
        />
      )}
    </section>
  );
}
