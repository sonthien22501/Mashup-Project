# TripPulse

**TripPulse** is a weather-, transit-, and POI-aware European day-trip composer built with four Spring Boot 3.4 microservices (Java 21) and a React 19 + TypeScript + Tailwind CSS v4 + React-Leaflet web application.

## Key Capabilities

- **EU-Wide Multimodal Rail Routing:** Plan trips across Europe (`DE`, `NL`, `AT`, `CH`, `CZ`, `FR`, etc.) with `WALK_TRANSIT`, `BIKE_TRANSIT`, or `CAR_TRANSIT` via Transitous / MOTIS (`api.transitous.org`), respecting each destination station's local timezone.
- **Weather-Aware Planning & Cyclist Safety:** Hourly forecasts from Open-Meteo (`timezone=auto`) trigger indoor recommendations and prominent cyclist safety advisories when rain risk exceeds 60% on `BIKE_TRANSIT` routes.
- **Live Categorized Map:** Filterable React-Leaflet map covering **Sights**, **Museums**, and **Dining** (`RESTAURANT` + `CAFE`) with distance, price level, opening hours, ratings, and review snippets (Wikipedia primary + optional Overpass/Geoapify Places enrichment).
- **Multilingual Spot Story Drawer:** Click any Wikipedia-linked place to read a grounded *Why It's Famous & History* summary translated into `EN`, `DE`, `VI`, or `FR`, with a Wikipedia source link and optional browser Web Speech API narration. Non-Wikipedia dining venues degrade cleanly to local details.
- **Partial-Failure Resilience:** `api-gateway` fans out to `mobility-service` and `context-service` in parallel, propagates `X-Correlation-ID`, and returns `status: PARTIAL` with structured `warnings[]` instead of crashing when an upstream dependency degrades.

## Service & Port Architecture

| Service / Component | Port(s) | Tech Stack | Role |
| :--- | :--- | :--- | :--- |
| `frontend` | `3000` (Docker) / `5173` (Vite) | React 19, Vite 6, TS, Tailwind v4, Leaflet, Zod | EU trip planner SPA, categorized map & Spot Story drawer |
| `api-gateway` | `8080` | Spring Boot 3.4, Java 21, Resilience4j | Single BFF entry point, parallel fan-out, `X-Correlation-ID` |
| `mobility-service` | `8081` | Spring Boot 3.4, Java 21, Caffeine | EU station autocomplete & multimodal journeys (Transitous) |
| `context-service` | `8082` | Spring Boot 3.4, Java 21, Caffeine | Geocoding, weather (Open-Meteo), multilingual POIs & dining |
| `itinerary-ai-service` | `8083` | Spring Boot 3.4, Java 21, JPA, Flyway | LLM itinerary & Spot Story composition, guardrails, saved trips |
| `postgres` | `5432` | PostgreSQL 16 Alpine | Persists `itinerary_db` (owned exclusively by `itinerary-ai-service`) |

OpenAPI 3.0 contracts live in `specs/*.yaml` (`api-gateway.yaml`, `mobility-service.yaml`, `context-service.yaml`, `itinerary-ai-service.yaml`).

## Quickstart with Docker Compose

1. Copy `.env.example` to `.env` and fill in your LLM API key (leave `LLM_API_KEY` empty to run deterministic fallback mode):
   ```bash
   cp .env.example .env
   ```
2. Build and start the full stack:
   ```bash
   docker compose up --build
   ```
3. Open the services:
   - **Frontend SPA:** <http://localhost:3000>
   - **API Gateway Swagger UI:** <http://localhost:8080/swagger-ui.html>
   - **Service health checks:** `http://localhost:{8080,8081,8082,8083}/actuator/health`

## Local Development & Verification

### Frontend (`frontend/`)
```bash
cd frontend
npm ci
npm run dev          # Vite dev server at http://localhost:5173 (proxies /api -> :8080)
npm run build        # TypeScript check + production bundle
npm test -- --run    # Vitest + React Testing Library suite
```

### Backend (`services/`, Java 21)
```bash
mvn -f services/pom.xml test -B --no-transfer-progress
```

### OpenAPI Contracts & Helper Scripts
```bash
python3 scripts/validate_openapi.py
python3 -m unittest discover -s specs -p "test_*.py" -v
python3 -m unittest discover -s scripts -p "test_*.py" -v
```

## Example Live API Requests

### 1. Domestic Germany — `Hildesheim -> Goslar` (`BIKE_TRANSIT`)
```bash
curl -sS -X POST http://localhost:8080/api/v1/trips/plan \
  -H "Content-Type: application/json" \
  -d '{
    "origin": "Hildesheim",
    "destination": "Goslar",
    "date": "2026-12-23",
    "startTime": "08:00",
    "endTime": "18:00",
    "travelMode": "BIKE_TRANSIT",
    "targetLang": "en",
    "budgetEur": 45,
    "interests": ["history", "museum", "cafe"]
  }' | jq '{status, destinationTimezone, countryCode, warnings, tripId}'
```

### 2. Cross-Border EU — `Wien -> Salzburg` (`WALK_TRANSIT`)
```bash
curl -sS -X POST http://localhost:8080/api/v1/trips/plan \
  -H "Content-Type: application/json" \
  -d '{
    "origin": "Wien",
    "destination": "Salzburg",
    "date": "2026-12-23",
    "startTime": "08:00",
    "endTime": "19:00",
    "travelMode": "WALK_TRANSIT",
    "targetLang": "en",
    "budgetEur": 60,
    "interests": ["music", "architecture"]
  }' | jq '{status, destinationTimezone, countryCode, warnings, places: (.places | length)}'
```

### 3. Station Autocomplete & Grounded Spot Story
```bash
curl -sS "http://localhost:8080/api/v1/trips/stations?query=Hildesheim&limit=5" | jq '.stations[0]'
curl -sS "http://localhost:8080/api/v1/trips/spots/3031865/story?wikiLang=de&targetLang=en&placeName=Kaiserpfalz" | jq '{title, whyFamous, groundedSource, fallbackUsed}'
```
