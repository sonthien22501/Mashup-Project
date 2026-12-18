# TripPulse — Project Specification

## 1. Use Case
**TripPulse** is a **Weather-, Multimodal-Transit-, and Culture-Aware EU Day-Trip Composer** tailored to travelers across Europe (with default focus on Germany/DACH and European rail corridors such as *Hildesheim Hbf -> Goslar*, *Wien Hbf -> Salzburg Hbf*, *Amsterdam Centraal -> Utrecht Centraal*, or *Hildesheim Hbf -> Amsterdam Centraal*). Users enter an origin & destination, date, time window, travel mode (`WALK_TRANSIT`, `BIKE_TRANSIT`, or `CAR_TRANSIT`), preferred language (`en`, `de`, `vi`, etc.), budget (EUR), and interests (e.g., *culture, museums, nature, dining*). TripPulse orchestrates live external APIs across dedicated microservices and uses an LLM with strict schema & business-rule validation to compose a realistic, time-blocked day-trip itinerary with multimodal transit/bike legs, hourly weather & cyclist advisories, a live categorized map (museums, sights, rated restaurants), multilingual grounded "Destination Story" cards for local European landmarks, and graceful degradation when external APIs or regional feeds are slow or unavailable.

## 2. Target Group
University students, international residents, and spontaneous weekend travelers in Europe looking for fast, budget-conscious, weather-adapted multimodal day trips—with multilingual historical context for local landmarks where on-site signs are often only in the local language.

## 3. Core User Flow
1. User submits origin, destination, date, time window, `travelMode` (`WALK_TRANSIT` | `BIKE_TRANSIT` | `CAR_TRANSIT`), `targetLang` (`en`, `de`, `vi`, etc.), budget (EUR), and interests in the React UI.
2. `api-gateway` validates input, generates `X-Correlation-ID`, and fans out in parallel to `mobility-service` (Transitous multimodal routing + destination `tz`) and `context-service` (Open-Meteo `timezone=auto` forecast, adaptive POI radius ~2 km walk / ~6 km bike, multilingual Wikipedia landmarks + optional rated Places/Dining).
3. `api-gateway` forwards the aggregated context (or partial context + warnings) to `itinerary-ai-service`.
4. `itinerary-ai-service` prompts the configured LLM, validates JSON schema + business rules (budget <= limit, slots within transit arrival/departure window in the destination's local timezone, rain > 60% prioritizes indoor POIs and attaches a cyclist safety advisory when `BIKE_TRANSIT` is chosen), performs at most 1 automatic repair or falls back to a deterministic planner, and persists the trip in PostgreSQL.
5. UI renders the itinerary timeline, multimodal transit/bike legs, weather advisories, an interactive categorized Leaflet map (Museums, Sights, Restaurants with ratings/reviews), and any `PARTIAL` mode warnings.
6. Clicking any spot on the map or itinerary opens a **Destination Story Drawer** (`GET /api/v1/trips/spots/{pageId}/story?lang=...`) displaying a Wikimedia photo, ratings/reviews, a grounded "Why It's Famous & History" story translated/distilled into `targetLang`, the Wikipedia source link, and an optional browser Web Speech API "Listen" audio-guide button.

## 4. Explicit Non-Goals
- Real ticket purchasing, payments, or Deutsche Bahn account integration.
- Complex OAuth2/JWT user management (saved trips use shareable trip IDs / local browser history).
- Kubernetes cluster orchestration (Docker Compose provides 1-command local demos).
- Native mobile applications (responsive web app covers desktop & mobile).

## 5. Bounded Contexts

| Component | Port | Tech Stack | Bounded Context | Persistence / Cache |
| :--- | :--- | :--- | :--- | :--- |
| `frontend` | `5173` / `3000` | React 19 + Vite + TS + Tailwind + Leaflet | Trip planner UI, transport mode toggle, categorized live map, multilingual Spot Story drawer, degraded banners, saved trips | Browser `localStorage` |
| `api-gateway` | `8080` | Spring Boot 3.4 / Java 21 | Single entry point, BFF orchestrator, parallel fan-out, Spot Story orchestration, `PARTIAL` aggregation | Stateless |
| `mobility-service` | `8081` | Spring Boot 3.4 / Java 21 | EU station lookup, multimodal (`WALK`/`BIKE`/`CAR` + rail) connections, dynamic IANA timezone normalization | Caffeine cache (10 min TTL) |
| `context-service` | `8082` | Spring Boot 3.4 / Java 21 | Geocoding (`country_code`), `timezone=auto` hourly weather, dynamic-language Wikipedia POIs/extracts/photos & optional rated Places/Dining | Caffeine cache (30 min TTL) |
| `itinerary-ai-service` | `8083` | Spring Boot 3.4 / Java 21 | LLM itinerary & grounded multilingual Spot Story composition, schema & rule validation, fallback planner, trip CRUD | PostgreSQL 16 (`itinerary_db`) + Flyway |

## 6. External APIs

| API | Purpose | Base Endpoint | Auth |
| :--- | :--- | :--- | :--- |
| **Transitous / MOTIS (EU / DELFI)** | Pan-European station search & multimodal (`WALK`/`BIKE`/`CAR` + regional/intercity rail) routing (replaces retired `v6.db.transport.rest`, which returned `NXDOMAIN` in M1.1) | `https://api.transitous.org` (`MOBILITY_API_BASE_URL`) | None |
| **Open-Meteo Forecast & Geocoding** | Global destination coordinates (`country_code`) & `timezone=auto` hourly weather forecast | `https://api.open-meteo.com` / `https://geocoding-api.open-meteo.com` | None |
| **Wikipedia API (`{lang}.wikipedia.org`)** | GeoSearch, `extracts`, `langlinks`, `pageimages` thumbnails & source URLs across `en` + local EU language subdomains (`de`, `nl`, `fr`, `cs`, etc.) | `https://{lang}.wikipedia.org/w/api.php` | None (descriptive `User-Agent` required) |
| **Places / Dining & Reviews *(Optional/Configurable)*** | Categorized museums, sights & restaurants with optional ratings, price levels & reviews (no-card `Geoapify Places` vs. zero-key `Wikipedia + Overpass` fallback) | Configurable via `PLACES_API_BASE_URL` | API key (`PLACES_API_KEY`, optional) |
| **OSM Overpass API *(Optional Backup)*** | Supplementary OSM POI metadata behind circuit breaker (unstable under load — `502` observed in M1.1) | `https://overpass-api.de/api/interpreter` | None (descriptive `User-Agent` required) |
| **OpenAI-Compatible LLM API** | Structured itinerary generation & grounded multilingual Spot Story translation/distillation (GWDG AcademicCloud / Gemini / OpenAI) | Configurable via `LLM_BASE_URL` | Bearer token (`LLM_API_KEY`) |

## 7. Verified Sample Payloads (M1.1 Live Spike — 2026-12-09)

- **Verification Date:** `2026-12-09`
- **Test Route:** `Hildesheim Hbf -> Goslar`
- **Reproducible Command:** `python3 scripts/verify_external_apis.py --save-raw /tmp/trippulse-api-spike.json` (macOS SSL auto-falls back to `/etc/ssl/cert.pem` when `SSL_CERT_FILE` is unset)

### Live Verification Summary

| API | Endpoint | HTTP Status | Observed Latency (ms) | Auth / Required Headers | Key Quirks Observed |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Transitous / MOTIS (DELFI) Geocode** | `https://api.transitous.org/api/v1/geocode?text=...&type=STOP` | `200 OK` | `91.3 – 138.0` | None | Returns `type: "STOP"` array with DELFI IDs (`de-DELFI_de:03254:9922`), `lat`/`lon`, `tz: "Europe/Berlin"`, and `modes[]`. |
| **Transitous / MOTIS (DELFI) Plan** | `https://api.transitous.org/api/v1/plan` | `200 OK` | `116.2 – 145.2` | None | Returns `itineraries[]` with `duration` (seconds), UTC `Z` `startTime`/`endTime`, `transfers`, and `legs[]` (`RE10`, `erixx`); platform/track numbers may be absent. |
| **DB Transport REST *(Legacy)*** | `https://v6.db.transport.rest/locations`, `/journeys` | `ERR` (DNS `NXDOMAIN`) | `1.5 – 2.6` | None | Retired/unreachable public mirror (`NXDOMAIN`); replaced by Transitous per ADR-08. |
| **Open-Meteo Geocoding** | `https://geocoding-api.open-meteo.com/v1/search` | `200 OK` | `127.4` | None | `content-type: application/json; charset=utf-8`; fast, clean `results[]` array. |
| **Open-Meteo Forecast** | `https://api.open-meteo.com/v1/forecast` | `200 OK` | `68.6` | None | Returns `X-RateLimit-Limit: 600.0`, `X-RateLimit-Remaining: 594.4`, `X-RateLimit-Reset` headers; `hourly` uses parallel arrays. |
| **Wikipedia GeoSearch** | `https://de.wikipedia.org/w/api.php?action=query&list=geosearch` | `200 OK` | `1990.8` | Descriptive `User-Agent` required | Default `urllib` UA returned **`403 Forbidden`**; first run returned `cirrussearch-too-busy-error`, second run succeeded (`200 OK`). |
| **Wikipedia Extracts** | `https://de.wikipedia.org/w/api.php?action=query&prop=extracts\|coordinates\|info` | `200 OK` | `217.8` | Descriptive `User-Agent` required | `query.pages` is a dynamic JSON object keyed by string `pageid` (e.g., `"3031865"`). |
| **OSM Overpass API** | `https://overpass-api.de/api/interpreter` | `502 Bad Gateway` | `66.1` | `Content-Type: application/x-www-form-urlencoded`, descriptive `User-Agent` | Returned `# 502 Gateway Timeout` ("All query workers are busy and the request queue is full") on initial probe and 3s retry. |
| **OpenAI-Compatible LLM** | `${LLM_BASE_URL}/models` | `SKIPPED` | `0` | Bearer token (`LLM_API_KEY`) | `LLM_API_KEY` / `LLM_BASE_URL` not configured yet; deferred pending `.env` provider choice. |

### 7.1 Transitous / MOTIS (DELFI) (`/api/v1/geocode` & `/api/v1/plan`)
- **Legacy Note (`v6.db.transport.rest`):** Returned DNS `NXDOMAIN` (`nslookup` against `1.1.1.1`: `server can't find v6.db.transport.rest: NXDOMAIN`), so TripPulse adopted Transitous (`https://api.transitous.org`, ADR-08).

**Geocode (`GET /api/v1/geocode?text=Hildesheim+Hbf&type=STOP` — trimmed top result):**
```json
[
  {
    "type": "STOP",
    "name": "Hildesheim Hauptbahnhof",
    "id": "de-DELFI_de:03254:9922",
    "lat": 52.160625,
    "lon": 9.953497000000002,
    "country": "DE",
    "zip": "31137",
    "tz": "Europe/Berlin",
    "modes": ["HIGHSPEED_RAIL", "COACH", "REGIONAL_RAIL", "SUBURBAN", "BUS"]
  }
]
```

**Plan (`GET /api/v1/plan?fromPlace=de-DELFI_de:03254:9922&toPlace=de-DELFI_de:03153:5982&time=2026-12-10T08:00:00Z&numItineraries=2` — trimmed first itinerary):**
```json
{
  "itineraries": [
    {
      "duration": 2340,
      "startTime": "2026-12-10T08:14:00Z",
      "endTime": "2026-12-10T08:53:00Z",
      "transfers": 0,
      "legs": [
        {
          "mode": "REGIONAL_RAIL",
          "startTime": "2026-12-10T08:14:00Z",
          "endTime": "2026-12-10T08:53:00Z",
          "routeShortName": "RE10 (83459)",
          "displayName": "RE10 (83459)",
          "agencyName": "erixx",
          "headsign": "Bad Harzburg Bahnhof",
          "realTime": false,
          "cancelled": false,
          "from": { "name": "Hildesheim Hauptbahnhof", "stopId": "de-DELFI_de:03254:9922" },
          "to": { "name": "Goslar Bahnhof", "stopId": "de-DELFI_de:03153:5982" }
        }
      ]
    }
  ]
}
```

### 7.2 Open-Meteo Geocoding (`/v1/search`) & Forecast (`/v1/forecast`)

**Geocoding (`GET /v1/search?name=Goslar&count=3&language=de&format=json`):**
```json
{
  "results": [
    {
      "id": 2918840,
      "name": "Goslar",
      "latitude": 51.90425,
      "longitude": 10.42766,
      "elevation": 270.0,
      "feature_code": "PPLA3",
      "country_code": "DE",
      "timezone": "Europe/Berlin",
      "population": 43560,
      "country": "Deutschland",
      "admin1": "Niedersachsen",
      "admin3": "Landkreis Goslar",
      "admin4": "Goslar"
    }
  ],
  "generationtime_ms": 0.16057491
}
```

**Forecast (`GET /v1/forecast?latitude=51.90425&longitude=10.42766&hourly=temperature_2m,precipitation_probability,weather_code&timezone=Europe/Berlin&forecast_days=2`):**
```json
{
  "latitude": 51.896214,
  "longitude": 10.425095,
  "timezone": "Europe/Berlin",
  "hourly_units": {
    "time": "iso8601",
    "temperature_2m": "°C",
    "precipitation_probability": "%",
    "weather_code": "wmo code"
  },
  "hourly": {
    "time": ["2026-12-09T00:00", "2026-12-09T01:00", "2026-12-09T02:00"],
    "temperature_2m": [3.4, 3.5, 3.4],
    "precipitation_probability": [78, 73, 88],
    "weather_code": [61, 61, 61]
  }
}
```

### 7.3 Wikipedia GeoSearch & Extracts (`de.wikipedia.org/w/api.php`)

**GeoSearch (`list=geosearch&gscoord=51.90425|10.42766&gsradius=3000&gslimit=10&format=json`):**
```json
{
  "query": {
    "geosearch": [
      {
        "pageid": 13568361,
        "ns": 0,
        "title": "Militärhistorisches Museum der Stadt Goslar",
        "lat": 51.904416666667,
        "lon": 10.427666666667,
        "dist": 18.5,
        "primary": ""
      },
      {
        "pageid": 3031865,
        "ns": 0,
        "title": "Großes Heiliges Kreuz",
        "lat": 51.904416666667,
        "lon": 10.427666666667,
        "dist": 18.5,
        "primary": ""
      }
    ]
  }
}
```

**Extracts (`prop=extracts|coordinates|info&exintro=1&explaintext=1&exsentences=2&inprop=url&pageids=13568361|3031865|...`):**
```json
{
  "query": {
    "pages": {
      "3031865": {
        "pageid": 3031865,
        "ns": 0,
        "title": "Großes Heiliges Kreuz",
        "extract": "Das Bauwerk Großes Heiliges Kreuz in Goslar wurde 1254 als Hospiz errichtet und bot Bedürftigen, Gebrechlichen und Waisen, aber auch Pilgern und anderen Durchreisenden ein Nachtlager und Versorgung mit Nahrung.\nDas Große Heilige Kreuz ist die älteste erhaltene bürgerliche Anlage in Deutschland.",
        "coordinates": [
          { "lat": 51.90441667, "lon": 10.42766667, "primary": "", "globe": "earth" }
        ],
        "pagelanguage": "de",
        "fullurl": "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz"
      }
    }
  }
}
```

### 7.4 OSM Overpass API (`overpass-api.de/api/interpreter`)
- **Live Status (2026-12-09):** Returned `502 Bad Gateway` (`text/plain`: `# 502 Gateway Timeout — This Overpass API server is currently at capacity. All query workers are busy and the request queue is full.`) on both initial request and 3s retry. No POI JSON payload was observed in this run.

### 7.5 OpenAI-Compatible LLM API
- **Live Status (2026-12-18):** Verified `200 OK` JSON-mode (`response_format: { "type": "json_object" }`) via Google AI Studio OpenAI-compatible endpoint (`https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`, model `gemini-3.5-flash-lite`).
- **Contract for M2.0+:** `POST ${LLM_BASE_URL}/chat/completions` with `Authorization: Bearer ${LLM_API_KEY}`, `model`, `messages[]`, and `response_format: { "type": "json_object" }`.

### 7.6 EU-Wide, Multimodal & Spot-Story Live Verification Addendum (2026-12-15 – 2026-12-16)
- **Transitous Multimodal Bike + Train (`2026-12-15`):** Live query with `preTransitModes=BIKE&postTransitModes=BIKE` (`52.1508,9.9511 -> 51.90425,10.42766`) returned a 3-leg itinerary: `BIKE` (`5 min` to Hildesheim Ostbahnhof) → `REGIONAL_RAIL RE10` (`34 min` to Goslar Bahnhof) → `BIKE` (`4 min` to destination). Note: `requireBikeTransport=true` returned `0` itineraries on this DELFI feed (many regional GTFS feeds omit `bikes_allowed`), so `mobility-service` should route with `preTransitModes=BIKE&postTransitModes=BIKE` and surface a "check operator bike-ticket rules" advisory rather than hard-filtering feeds.
- **Transitous EU & Cross-Border Coverage (`2026-12-16`):** Live-verified `200 OK` geocode & routing across Europe:
  - `Amsterdam Centraal -> Utrecht Centraal` (`NL`, `tz=Europe/Amsterdam`): `30 min`, `0` transfers, `NS IC27`.
  - `Wien Hbf -> Salzburg Hbf` (`AT`, `tz=Europe/Vienna`): `145 min`, `0` transfers, `ÖBB RJX 562`.
  - `Hildesheim Hbf -> Amsterdam Centraal` (`DE -> NL`): `346 min`, `2` transfers, `S3 -> ICE 642 -> ICE 126`.
  - `Zürich HB -> Wien Hbf` (`CH -> AT`): `489 min`, `1` transfer, `SBB EC 99 -> DB IC 67`.
  - Also verified station geocoding in `CZ` (`Praha hl.n.`, `Europe/Prague`) and `FR` (`Gare du Nord`, `Europe/Paris`).
- **Wikipedia `extracts|langlinks|pageimages|info` (`2026-12-15`):** Live query on Goslar's *Großes Heiliges Kreuz* (`pageid=3031865`) confirmed `langlinks: None` (no English Wikipedia article), a free Wikimedia Commons thumbnail (`pithumbsize=400`), `fullurl`, and the German historical extract (built 1254) — validating the LLM-grounded multilingual Spot Story use case for local EU landmarks.

### Observed Quirks & M2.0 Design Implications
- **Wikimedia `User-Agent` Policy:** Requests without a descriptive `User-Agent` receive `403 Forbidden` (verified live). `context-service` must always send a dedicated `TripPulse` `User-Agent` header, query `en.wikipedia.org` + the destination's local EU subdomain (derived from Open-Meteo `country_code`), and handle transient `cirrussearch-too-busy-error` (returned with HTTP `200`) via Resilience4j retry/fallback.
- **Wikipedia Dynamic Page Map:** `query.pages` uses stringified `pageid` keys (`"3031865"`), requiring `Map<String, WikiPage>` in Java Jackson DTOs rather than a fixed POJO field.
- **Overpass Capacity & Geometry:** Public `overpass-api.de` frequently returns `502` under load (~66ms fail-fast). `context-service` treats Wikipedia GeoSearch (+ optional Places API for dining/ratings) as primary POI sources and Overpass as optional/cached (`node` uses `lat`/`lon`, `way` uses `center.lat`/`center.lon`), protected by Resilience4j circuit breakers and Caffeine caching.
- **Transitous UTC vs. Dynamic EU Local Timezones & Optional Platforms:** Transitous `/api/v1/plan` expects and returns UTC `Z` ISO-8601 timestamps, while each Transitous station returns its IANA timezone (`tz`: e.g., `Europe/Berlin`, `Europe/Amsterdam`, `Europe/Prague`) and Open-Meteo supports `timezone=auto`. `mobility-service` must normalize timestamps to the destination's IANA timezone (defaulting to `Europe/Berlin` if omitted), treat platform/track numbers as optional, degrade gracefully to `PARTIAL` when a remote EU town has no transit feed, and externalize `MOBILITY_API_BASE_URL` in `.env` (ADR-08).
- **Open-Meteo Rate Limits & Parallel Arrays:** Open-Meteo exposes `X-RateLimit-*` headers (600/min) and returns `hourly` metrics as parallel arrays; `context-service` should cache forecasts in Caffeine (e.g., 30-min TTL) and zip `time`, `temperature_2m`, `precipitation_probability`, and `weather_code` safely by index.

## 8. Milestone Roadmap

| Milestone | Target Window | Key Deliverables | Course Gate |
| :--- | :--- | :--- | :--- |
| **M1.0 – M1.2** | Dec 9 – Dec 13, 2026 | Repo foundation, control docs, TDD prompt logger, live API spike & verified payloads, Check-In I slides | Check-In I (Tue Dec 15) |
| **M2.0 – M2.2** | Dec 16 – Jan 3, 2027 | OpenAPI 3.0 specs (`specs/*.yaml`), 4 Spring Boot services + PostgreSQL + Docker Compose, parallel fan-out, basic React + Leaflet UI | Check-In II (Tue Jan 5) |
| **M3.0 – M3.2** | Jan 6 – Jan 17, 2027 | Bean Validation, business-rule guardrails, `@RestControllerAdvice`, Resilience4j, `X-Correlation-ID`, JUnit 5 + WireMock tests | Check-In III (Tue Jan 19) |
| **M4.0 – M4.2** | Jan 20 – Jan 31, 2027 | UI/UX polish, 5-case LLM prompt eval, 2-min demo video, `M1.md`–`M4.md` audit & Section 4 reflection | Check-In IV (Tue Feb 2) |
| **M5.0** | Feb 3 – Feb 16, 2027 | Doc-to-code 1:1 verification, clean `docker compose up --build`, final `M5.md`, final pitch rehearsal | Submission (Feb 16) / Pitch (Mar 2) |
