# TripPulse — Architecture Cache

## 1. Service Map

| Component | Port | Tech | Bounded Context | DB / Cache | External APIs |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `frontend` | `5173`/`3000` | React 19, Vite, TS, Tailwind, Leaflet | EU trip planner SPA, categorized map & Spot Story drawer | `localStorage` | OSM Map Tiles (+ browser TTS) |
| `api-gateway` | `8080` | Spring Boot 3.4, Java 21 | BFF orchestrator, parallel fan-out, Spot Story routing | Stateless | None |
| `mobility-service` | `8081` | Spring Boot 3.4, Java 21 | EU stations, multimodal (`WALK`/`BIKE`/`CAR`+rail), dynamic TZ | Caffeine (10m) | Transitous / MOTIS (`api.transitous.org`) |
| `context-service` | `8082` | Spring Boot 3.4, Java 21 | Geocoding, `timezone=auto` weather, multilingual POIs & dining, EU public holidays | Caffeine (30m/24h) | Open-Meteo, `{lang}.wikipedia.org`, optional Places/Overpass, Nager.Date |
| `itinerary-ai-service` | `8083` | Spring Boot 3.4, Java 21, JPA | LLM itinerary & grounded Spot Story, guardrails, CRUD | PostgreSQL 16 | OpenAI-compatible LLM |

## 2. System Architecture Diagram

```mermaid
flowchart TD
    subgraph Internal["Internal System (Docker Compose)"]
        subgraph Frontend["Frontend Layer"]
            UI["TripPulse Web App<br/>Type: Frontend<br/>Technology: React + TypeScript + Leaflet"]
        end

        subgraph Backend["Backend Layer (Spring Boot 3 / Java 21)"]
            Gateway["API Gateway & Orchestrator<br/>Type: Gateway / BFF<br/>Technology: Spring Boot 3"]

            Mobility["Mobility Service<br/>Type: Microservice<br/>Technology: Spring Boot 3 + Caffeine"]
            Context["Context Enrichment Service<br/>Type: Microservice<br/>Technology: Spring Boot 3 + Caffeine"]
            Itinerary["Itinerary AI Service<br/>Type: Microservice<br/>Technology: Spring Boot 3 + JPA"]

            DB[("Itinerary Database<br/>Type: Database<br/>Technology: PostgreSQL 16")]
        end
    end

    subgraph External["External Systems (EU-Wide)"]
        DBAPI["Transitous / MOTIS (api.transitous.org)<br/>Type: External API (EU GTFS / DELFI)<br/>Protocol: REST / HTTPS"]
        WeatherAPI["Open-Meteo Forecast & Geocoding API<br/>Type: External API (timezone=auto)<br/>Protocol: REST / HTTPS"]
        PoiAPI["Wikipedia ({lang}.wikipedia.org) + Places / Overpass<br/>Type: External API (POIs, Photos, Reviews)<br/>Protocol: REST / HTTPS"]
        HolidayAPI["Nager.Date Public Holidays API (date.nager.at)<br/>Type: External API (EU Holidays)<br/>Protocol: REST / HTTPS"]
        LLMAPI["LLM Provider API (OpenAI-Compatible)<br/>Type: External AI API (Itinerary + Spot Story)<br/>Protocol: REST / HTTPS"]
    end

    User["Traveler / Student<br/>Type: Client"]

    User -->|"HTTPS"| UI
    UI -->|"REST / JSON"| Gateway

    Gateway -->|"REST / HTTP (Parallel)"| Mobility
    Gateway -->|"REST / HTTP (Parallel)"| Context
    Gateway -->|"REST / HTTP"| Itinerary

    Itinerary -->|"JDBC / SQL"| DB

    Mobility -->|"REST / HTTPS"| DBAPI
    Context -->|"REST / HTTPS"| WeatherAPI
    Context -->|"REST / HTTPS"| PoiAPI
    Context -->|"REST / HTTPS"| HolidayAPI
    Itinerary -->|"REST / HTTPS"| LLMAPI

    classDef frontend fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef service fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef gateway fill:#fef3c7,stroke:#d97706,color:#78350f
    classDef database fill:#f3e8ff,stroke:#9333ea,color:#581c87
    classDef external fill:#fee2e2,stroke:#dc2626,color:#7f1d1d
    classDef client fill:#f1f5f9,stroke:#64748b,color:#334155

    class UI frontend
    class Mobility,Context,Itinerary service
    class Gateway gateway
    class DB database
    class DBAPI,WeatherAPI,PoiAPI,HolidayAPI,LLMAPI external
    class User client
```

## 3. OpenAPI Contracts, Error / Partial-Failure Contract & Build Commands
- **Specs:** `specs/api-gateway.yaml` (incl. `POST /api/v1/trips/refine`, `POST /api/v1/trips/save`, `GET /api/v1/trips/code/{shortCode}`, `DELETE /api/v1/trips/{tripId}`), `specs/mobility-service.yaml`, `specs/context-service.yaml`, `specs/itinerary-ai-service.yaml` (incl. `POST /api/v1/itineraries/save`, `GET /api/v1/itineraries/code/{shortCode}`, `DELETE /api/v1/itineraries/{tripId}`).
- **Error Envelope (`@RestControllerAdvice`):** `{ code, message, details, timestamp, correlationId }` with HTTP `400`, `404`, `500`, `502`, `503`, `504` (never HTTP `200` on error).
- **Partial Failure:** `api-gateway` marks `mobility-service` (incl. sparse EU transit feeds) and `context-service` (incl. optional Places/Overpass → Wikipedia fallback & open circuit breakers) as degradable, returning `status: PARTIAL` and structured `warnings[]`; `itinerary-ai-service` falls back deterministically (or to raw Wikipedia extract for Spot Story) if the LLM fails.
- **Backend Build & Test (`services/pom.xml`, Java 21):** `JAVA_HOME=$(/usr/libexec/java_home -v 21.0) mvn -f services/pom.xml test -B --no-transfer-progress` (uses H2 PostgreSQL mode + Flyway `V1`–`V3` migrations in test profile; `docker-compose.yml` wires PostgreSQL 16 + all 4 Spring Boot services).
- **Frontend Build & Test (`frontend/`, Node 22, 31 Vitest tests):** `cd frontend && npm ci && npm run build && npm test -- --run` (multi-stage Nginx container served on port `3000:80` in `docker-compose.yml`, Vite dev server on `5173`).
