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
| **DB Transport REST** | Station search & regional/long-distance train journeys | `https://v6.db.transport.rest` | None |
| **Open-Meteo Forecast & Geocoding** | Destination coordinates & hourly weather forecast | `https://api.open-meteo.com` / `https://geocoding-api.open-meteo.com` | None |
| **Wikipedia GeoSearch / OSM Overpass** | Nearby points of interest with coordinates & summaries | `https://de.wikipedia.org/w/api.php` / `https://overpass-api.de/api/interpreter` | None |
| **OpenAI-Compatible LLM API** | Structured itinerary generation (GWDG AcademicCloud / Gemini / OpenAI) | Configurable via `LLM_BASE_URL` | Bearer token (`LLM_API_KEY`) |

## 7. Verified Sample Payloads (Populated in M1.1)
*Pending live API spike in Milestone 1.1. No external response fields may be assumed until verified samples are recorded here.*

## 8. Milestone Roadmap

| Milestone | Target Window | Key Deliverables | Course Gate |
| :--- | :--- | :--- | :--- |
| **M1.0 – M1.2** | Dec 9 – Dec 13, 2026 | Repo foundation, control docs, TDD prompt logger, live API spike & verified payloads, Check-In I slides | Check-In I (Tue Dec 15) |
| **M2.0 – M2.2** | Dec 16 – Jan 3, 2027 | OpenAPI 3.0 specs (`specs/*.yaml`), 4 Spring Boot services + PostgreSQL + Docker Compose, parallel fan-out, basic React + Leaflet UI | Check-In II (Tue Jan 5) |
| **M3.0 – M3.2** | Jan 6 – Jan 17, 2027 | Bean Validation, business-rule guardrails, `@RestControllerAdvice`, Resilience4j, `X-Correlation-ID`, JUnit 5 + WireMock tests | Check-In III (Tue Jan 19) |
| **M4.0 – M4.2** | Jan 20 – Jan 31, 2027 | UI/UX polish, 5-case LLM prompt eval, 2-min demo video, `M1.md`–`M4.md` audit & Section 4 reflection | Check-In IV (Tue Feb 2) |
| **M5.0** | Feb 3 – Feb 16, 2027 | Doc-to-code 1:1 verification, clean `docker compose up --build`, final `M5.md`, final pitch rehearsal | Submission (Feb 16) / Pitch (Mar 2) |
