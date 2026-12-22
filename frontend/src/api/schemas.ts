import { z } from 'zod';

export const TravelModeSchema = z.enum(['WALK_TRANSIT', 'BIKE_TRANSIT', 'CAR_TRANSIT']);
export type TravelMode = z.infer<typeof TravelModeSchema>;

export const TransitFilterSchema = z.enum(['REGIONAL_ONLY', 'ALL']);
export type TransitFilter = z.infer<typeof TransitFilterSchema>;

export const PlaceCategorySchema = z.enum(['MUSEUM', 'SIGHT', 'RESTAURANT', 'CAFE']);
export type PlaceCategory = z.infer<typeof PlaceCategorySchema>;

export const PlaceSourceSchema = z.enum(['WIKIPEDIA', 'OVERPASS', 'GEOAPIFY', 'PLACES']);
export type PlaceSource = z.infer<typeof PlaceSourceSchema>;

export const ServiceStatusSchema = z.enum(['COMPLETE', 'PARTIAL']);
export type ServiceStatus = z.infer<typeof ServiceStatusSchema>;

export const GenerationModeSchema = z.enum([
  'LLM',
  'LLM_REPAIRED',
  'DETERMINISTIC_FALLBACK',
]);
export type GenerationMode = z.infer<typeof GenerationModeSchema>;

export const TransitLegModeSchema = z.enum([
  'BIKE',
  'WALK',
  'CAR',
  'REGIONAL_RAIL',
  'HIGHSPEED_RAIL',
  'SUBURBAN',
  'BUS',
  'TRAM',
  'SUBWAY',
  'FERRY',
  'OTHER',
]);
export type TransitLegMode = z.infer<typeof TransitLegModeSchema>;

export const ServiceWarningSchema = z.object({
  service: z.string(),
  code: z.string(),
  message: z.string(),
  fallbackUsed: z.boolean(),
});
export type ServiceWarning = z.infer<typeof ServiceWarningSchema>;

export const ErrorResponseSchema = z.object({
  code: z.string(),
  message: z.string(),
  details: z.array(z.string()),
  timestamp: z.string(),
  correlationId: z.string(),
});
export type ErrorResponse = z.infer<typeof ErrorResponseSchema>;

export const TripPlanRequestSchema = z.object({
  origin: z.string().min(2),
  destination: z.string().min(2),
  date: z.string().min(10),
  startTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  endTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  travelMode: TravelModeSchema.optional(),
  transitFilter: TransitFilterSchema.optional(),
  targetLang: z.string().regex(/^[a-z]{2}$/).optional(),
  budgetEur: z.number().min(0),
  interests: z.array(z.string()).optional(),
  originLat: z.number().min(-90).max(90).optional(),
  originLon: z.number().min(-180).max(180).optional(),
  destinationLat: z.number().min(-90).max(90).optional(),
  destinationLon: z.number().min(-180).max(180).optional(),
  destinationCountryCode: z.string().regex(/^[A-Z]{2}$/).optional(),
  destinationTimezone: z.string().optional(),
});
export type TripPlanRequest = z.infer<typeof TripPlanRequestSchema>;

export interface RefineTripRequest {
  origin: string;
  destination: string;
  date: string;
  destinationTimezone: string;
  countryCode: string;
  startTime: string;
  endTime: string;
  travelMode: TravelMode;
  transitFilter?: TransitFilter | null;
  targetLang: string;
  budgetEur: number;
  transit?: JourneySummary | null;
  weather?: WeatherSummary | null;
  holiday?: HolidayInfo | null;
  places: Place[];
  pinnedPlaceIds?: string[];
  customInstruction?: string;
}

export const StationSchema = z.object({
  id: z.string(),
  name: z.string(),
  lat: z.number(),
  lon: z.number(),
  countryCode: z.string().nullable().optional(),
  timezone: z.string(),
  modes: z.array(z.string()).optional(),
  placeType: z.string().nullable().optional(),
  area: z.string().nullable().optional(),
});
export type Station = z.infer<typeof StationSchema>;

export const StationSearchResponseSchema = z.object({
  query: z.string(),
  stations: z.array(StationSchema),
  status: ServiceStatusSchema,
  warnings: z.array(ServiceWarningSchema),
});
export type StationSearchResponse = z.infer<typeof StationSearchResponseSchema>;

export const TransitLegSchema = z.object({
  mode: TransitLegModeSchema,
  lineName: z.string().nullable().optional(),
  operatorName: z.string().nullable().optional(),
  headsign: z.string().nullable().optional(),
  fromName: z.string(),
  toName: z.string(),
  departureTime: z.string(),
  arrivalTime: z.string(),
  platform: z.string().nullable().optional(),
  cancelled: z.boolean().optional(),
});
export type TransitLeg = z.infer<typeof TransitLegSchema>;

export const JourneySchema = z.object({
  departureTime: z.string(),
  arrivalTime: z.string(),
  durationMinutes: z.number().int().min(0),
  transfers: z.number().int().min(0),
  legs: z.array(TransitLegSchema),
});
export type Journey = z.infer<typeof JourneySchema>;

export const JourneySummarySchema = z.object({
  originStation: StationSchema.nullable().optional(),
  destinationStation: StationSchema.nullable().optional(),
  outbound: JourneySchema.nullable().optional(),
  returnJourney: JourneySchema.nullable().optional(),
  advisories: z.array(z.string()),
});
export type JourneySummary = z.infer<typeof JourneySummarySchema>;

export const HourlyForecastSchema = z.object({
  time: z.string(),
  temperatureC: z.number(),
  precipitationProbability: z.number().int(),
  weatherCode: z.number().int(),
});
export type HourlyForecast = z.infer<typeof HourlyForecastSchema>;

export const WeatherSummarySchema = z.object({
  timezone: z.string(),
  summary: z.string(),
  maxRainProbability: z.number().int(),
  avgTempC: z.number(),
  indoorRecommended: z.boolean(),
  bikeRainAdvisory: z.string().nullable().optional(),
  hourly: z.array(HourlyForecastSchema),
});
export type WeatherSummary = z.infer<typeof WeatherSummarySchema>;

export const PlaceSchema = z.object({
  id: z.string(),
  name: z.string(),
  category: PlaceCategorySchema,
  lat: z.number(),
  lon: z.number(),
  distanceMeters: z.number().int(),
  indoor: z.boolean(),
  source: PlaceSourceSchema,
  pageId: z.number().int().nullable().optional(),
  wikiLang: z.string().nullable().optional(),
  summary: z.string().nullable().optional(),
  thumbnailUrl: z.string().nullable().optional(),
  sourceUrl: z.string().nullable().optional(),
  rating: z.number().nullable().optional(),
  reviewCount: z.number().int().nullable().optional(),
  priceLevel: z.string().nullable().optional(),
  cuisine: z.string().nullable().optional(),
  openingHours: z.string().nullable().optional(),
  reviewSnippets: z.array(z.string()).nullable().optional(),
  address: z.string().nullable().optional(),
  phone: z.string().nullable().optional(),
  dietaryOptions: z.array(z.string()).nullable().optional(),
  facilities: z.array(z.string()).nullable().optional(),
});
export type Place = z.infer<typeof PlaceSchema>;

export const HolidayInfoSchema = z.object({
  date: z.string(),
  localName: z.string(),
  name: z.string(),
  countryCode: z.string(),
  global: z.boolean(),
  counties: z.array(z.string()).nullable().optional(),
  advisory: z.string(),
});
export type HolidayInfo = z.infer<typeof HolidayInfoSchema>;

export const ItineraryItemSchema = z.object({
  placeId: z.string(),
  title: z.string(),
  category: PlaceCategorySchema,
  startTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  endTime: z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/),
  estimatedCostEur: z.number().min(0),
  indoor: z.boolean(),
  rationale: z.string().nullable().optional(),
});
export type ItineraryItem = z.infer<typeof ItineraryItemSchema>;

export const ItinerarySummarySchema = z.object({
  budgetEur: z.number(),
  totalEstimatedCostEur: z.number(),
  generationMode: GenerationModeSchema,
  summary: z.string().nullable().optional(),
  weatherAdvisory: z.string().nullable().optional(),
  bikeAdvisory: z.string().nullable().optional(),
  items: z.array(ItineraryItemSchema),
});
export type ItinerarySummary = z.infer<typeof ItinerarySummarySchema>;

export const TripPlanResponseSchema = z.object({
  tripId: z.string(),
  saved: z.boolean().default(false),
  shortCode: z.string().nullable().optional().default(null),
  origin: z.string(),
  destination: z.string(),
  date: z.string(),
  status: ServiceStatusSchema,
  correlationId: z.string(),
  destinationTimezone: z.string(),
  countryCode: z.string(),
  travelMode: TravelModeSchema,
  transitFilter: TransitFilterSchema.nullable().optional(),
  targetLang: z.string(),
  transit: JourneySummarySchema.nullable().optional(),
  weather: WeatherSummarySchema.nullable().optional(),
  holiday: HolidayInfoSchema.nullable().optional().default(null),
  places: z.array(PlaceSchema),
  itinerary: ItinerarySummarySchema,
  warnings: z.array(ServiceWarningSchema),
  createdAt: z.string(),
});
export type TripPlanResponse = z.infer<typeof TripPlanResponseSchema>;

export const SpotStoryResponseSchema = z.object({
  pageId: z.number().int(),
  title: z.string(),
  wikiLang: z.string(),
  targetLang: z.string(),
  thumbnailUrl: z.string().nullable().optional(),
  sourceUrl: z.string(),
  whyFamous: z.string(),
  historyHighlights: z.array(z.string()),
  visitorTip: z.string().nullable().optional(),
  groundedSource: z.string(),
  generationMode: GenerationModeSchema,
  fallbackUsed: z.boolean(),
  status: ServiceStatusSchema,
  warnings: z.array(ServiceWarningSchema),
});
export type SpotStoryResponse = z.infer<typeof SpotStoryResponseSchema>;
