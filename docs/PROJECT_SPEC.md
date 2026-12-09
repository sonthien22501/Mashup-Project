# TripPulse — Project Specification

## 1. Use Case
**TripPulse** is a **Weather-, Transit-, and POI-Aware Day-Trip Composer** tailored to travelers in Germany (starting from Hildesheim). Users enter an origin & destination (e.g., *Hildesheim Hbf -> Goslar* or *Hannover*), date, time window, budget (EUR), and interests (e.g., *culture, nature, food*). TripPulse orchestrates live external APIs across dedicated microservices and uses an LLM with strict schema & business-rule validation to compose a realistic, time-blocked day-trip itinerary with train connections, hourly weather warnings, interactive map pins, and graceful degradation when external APIs are slow or unavailable.

## 2. Target Group
University students and spontaneous weekend travelers in Germany looking for fast, budget-conscious, weather-adapted public-transit day trips.

## 3. Core User Flow
1. User submits origin, destination, date, time window, budget (EUR), and interests in the React UI.
2. `api-gateway` validates input, generates `X-Correlation-ID`, and fans out in parallel to `mobility-service` and `context-service`.
3. `api-gateway` forwards the aggregated context (or partial context + warnings) to `itinerary-ai-service`.
4. `itinerary-ai-service` prompts the configured LLM, validates JSON schema + business rules (budget <= limit, slots within train arrival/departure window, rain > 60% prioritizes indoor POIs), performs at most 1 automatic repair or falls back to a deterministic planner, and persists the trip in PostgreSQL.
5. UI renders the itinerary timeline, train details, weather advisories, interactive Leaflet map pins, and any `PARTIAL` mode warnings.

## 4. Explicit Non-Goals
- Real ticket purchasing, payments, or Deutsche Bahn account integration.
- Complex OAuth2/JWT user management (saved trips use shareable trip IDs / local browser history).
- Kubernetes cluster orchestration (Docker Compose provides 1-command local demos).
- Native mobile applications (responsive web app covers desktop & mobile).

## 5. Bounded Contexts

| Component | Port | Tech Stack | Bounded Context | Persistence / Cache |
| :--- | :--- | :--- | :--- | :--- |
| `frontend` | `5173` / `3000` | React 19 + Vite + TS + Tailwind + Leaflet | Trip planner UI, map pins, degraded banners, saved trips | Browser `localStorage` |
| `api-gateway` | `8080` | Spring Boot 3.4 / Java 21 | Single entry point, BFF orchestrator, parallel fan-out, `PARTIAL` aggregation | Stateless |
| `mobility-service` | `8081` | Spring Boot 3.4 / Java 21 | Station lookup, DB train connections, duration, delays/platforms | Caffeine cache (10 min TTL) |
| `context-service` | `8082` | Spring Boot 3.4 / Java 21 | Geocoding, hourly weather forecast, nearby POIs | Caffeine cache (30 min TTL) |
| `itinerary-ai-service` | `8083` | Spring Boot 3.4 / Java 21 | LLM composition, schema & rule validation, fallback planner, trip CRUD | PostgreSQL 16 (`itinerary_db`) + Flyway |

## 6. External APIs

| API | Purpose | Base Endpoint | Auth |
| :--- | :--- | :--- | :--- |
| **Transitous / MOTIS (DELFI)** | Station search & regional/long-distance German rail journeys (replaces retired `v6.db.transport.rest`, which returned `NXDOMAIN` in M1.1) | `https://api.transitous.org` (`MOBILITY_API_BASE_URL`) | None |
| **Open-Meteo Forecast & Geocoding** | Destination coordinates & hourly weather forecast | `https://api.open-meteo.com` / `https://geocoding-api.open-meteo.com` | None |
| **Wikipedia GeoSearch / OSM Overpass** | Nearby points of interest with coordinates & summaries | `https://de.wikipedia.org/w/api.php` / `https://overpass-api.de/api/interpreter` | None |
| **OpenAI-Compatible LLM API** | Structured itinerary generation (GWDG AcademicCloud / Gemini / OpenAI) | Configurable via `LLM_BASE_URL` | Bearer token (`LLM_API_KEY`) |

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
- **Live Status (2026-12-09):** `SKIPPED` (`LLM_API_KEY` and `LLM_BASE_URL` not yet set in `.env`).
- **Target Contract for M2.0:** `POST ${LLM_BASE_URL}/chat/completions` with `Authorization: Bearer ${LLM_API_KEY}`, `model`, `messages[]`, and `response_format: { "type": "json_object" }`.

### Observed Quirks & M2.0 Design Implications
- **Wikimedia `User-Agent` Policy:** Requests without a descriptive `User-Agent` receive `403 Forbidden` (verified live). `context-service` must always send a dedicated `TripPulse` `User-Agent` header, and handle transient `cirrussearch-too-busy-error` (returned with HTTP `200`) via Resilience4j retry/fallback.
- **Wikipedia Dynamic Page Map:** `query.pages` uses stringified `pageid` keys (`"3031865"`), requiring `Map<String, WikiPage>` in Java Jackson DTOs rather than a fixed POJO field.
- **Overpass Capacity & Geometry:** Public `overpass-api.de` frequently returns `502` under load (~66ms fail-fast). `context-service` should treat Wikipedia GeoSearch as primary POI source and Overpass as an optional/cached enrichment (`node` uses `lat`/`lon`, `way` uses `center.lat`/`center.lon`), protected by Resilience4j circuit breakers and Caffeine caching.
- **Transitous UTC vs. `Europe/Berlin` Timestamp Alignment & Optional Platforms:** Transitous `/api/v1/plan` expects and returns UTC `Z` ISO-8601 timestamps (e.g., `2026-12-10T08:14:00Z`), whereas Open-Meteo and user inputs use `Europe/Berlin` local time. `mobility-service` must normalize timestamps to `Europe/Berlin` before returning them to `api-gateway` / `itinerary-ai-service`, treat platform/track numbers as optional (not present in every DELFI feed), and externalize `MOBILITY_API_BASE_URL` in `.env` (ADR-08).
- **Open-Meteo Rate Limits & Parallel Arrays:** Open-Meteo exposes `X-RateLimit-*` headers (600/min) and returns `hourly` metrics as parallel arrays; `context-service` should cache forecasts in Caffeine (e.g., 30-min TTL) and zip `time`, `temperature_2m`, `precipitation_probability`, and `weather_code` safely by index.

## 8. Milestone Roadmap

| Milestone | Target Window | Key Deliverables | Course Gate |
| :--- | :--- | :--- | :--- |
| **M1.0 – M1.2** | Dec 9 – Dec 13, 2026 | Repo foundation, control docs, TDD prompt logger, live API spike & verified payloads, Check-In I slides | Check-In I (Tue Dec 15) |
| **M2.0 – M2.2** | Dec 16 – Jan 3, 2027 | OpenAPI 3.0 specs (`specs/*.yaml`), 4 Spring Boot services + PostgreSQL + Docker Compose, parallel fan-out, basic React + Leaflet UI | Check-In II (Tue Jan 5) |
| **M3.0 – M3.2** | Jan 6 – Jan 17, 2027 | Bean Validation, business-rule guardrails, `@RestControllerAdvice`, Resilience4j, `X-Correlation-ID`, JUnit 5 + WireMock tests | Check-In III (Tue Jan 19) |
| **M4.0 – M4.2** | Jan 20 – Jan 31, 2027 | UI/UX polish, 5-case LLM prompt eval, 2-min demo video, `M1.md`–`M4.md` audit & Section 4 reflection | Check-In IV (Tue Feb 2) |
| **M5.0** | Feb 3 – Feb 16, 2027 | Doc-to-code 1:1 verification, clean `docker compose up --build`, final `M5.md`, final pitch rehearsal | Submission (Feb 16) / Pitch (Mar 2) |
