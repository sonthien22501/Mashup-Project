# MashUp-Engineering: Project Documentation

# Student Info

- Name: ==[Your Name]==
- Student ID: ==[Your Student ID Number]==
___

# 1. Project Description

## 1.1 Project Title
TripPulse

## 1.1 Use Case
**TripPulse** is a **Weather-, Transit-, and POI-Aware Day-Trip Composer** tailored to travelers in Germany (starting from Hildesheim). Instead of manually cross-checking Deutsche Bahn schedules, hourly weather forecasts, Wikipedia/OpenStreetMap attractions, and writing a schedule by hand, a user enters an origin, destination, date, time window, budget (EUR), and interests. TripPulse orchestrates live external APIs across dedicated microservices and uses an LLM with strict schema and business-rule validation to compose a realistic, time-blocked day-trip itinerary with train connections, weather advisories, interactive map pins, and graceful degradation when any external API is slow or unavailable.

## 1.2 Target Group
University students and spontaneous weekend travelers in Germany looking for fast, budget-conscious, weather-adapted public-transit day trips.

## 1.3 Implementation essentials
- IDE(s): Antigravity CLI / Antigravity IDE
- AI Assistant(s): Gemini 4


---

# 2. System Architecture Diagram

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

    subgraph External["External Systems"]
        DBAPI["Transitous / MOTIS (api.transitous.org)<br/>Type: External API (EU GTFS / DELFI)<br/>Protocol: REST / HTTPS"]
        WeatherAPI["Open-Meteo Forecast & Geocoding API<br/>Type: External API<br/>Protocol: REST / HTTPS"]
        PoiAPI["Wikipedia ({lang}.wikipedia.org) + Places / Overpass<br/>Type: External API (POIs, Photos, Reviews)<br/>Protocol: REST / HTTPS"]
        LLMAPI["LLM Provider API (OpenAI-Compatible)<br/>Type: External AI API<br/>Protocol: REST / HTTPS"]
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
    class DBAPI,WeatherAPI,PoiAPI,LLMAPI external
    class User client
```

---

## 2.1 API Overview

| API Name | Purpose | Endpoint(s) Used |
| :--- | :--- | :--- |
| **TripPulse API Gateway** *(Internal)* | Single BFF entry point, parallel fan-out, station proxy & Spot Story routing | `POST /api/v1/trips/plan`, `GET /api/v1/trips/{tripId}`, `GET /api/v1/trips/stations`, `GET /api/v1/trips/spots/{pageId}/story` |
| **Mobility Service** *(Internal)* | EU-wide station lookup & multimodal (`WALK`/`BIKE`/`CAR`+rail) journeys | `GET /api/v1/mobility/stations`, `GET /api/v1/mobility/journeys` |
| **Context Enrichment Service** *(Internal)* | Destination geocoding, `timezone=auto` weather, multilingual POIs/dining & spot details | `GET /api/v1/context/enrichment`, `GET /api/v1/context/spots/{pageId}` |
| **Itinerary AI Service** *(Internal)* | LLM composition, grounded Spot Story generation, business-rule validation & saved trips CRUD | `POST /api/v1/itineraries/compose`, `GET /api/v1/itineraries/{tripId}`, `POST /api/v1/itineraries/spot-story` |
| **Transitous / MOTIS (EU GTFS / DELFI)** *(External)* | Live EU-wide station & multimodal rail/transit schedules | `https://api.transitous.org/api/v1/geocode`, `https://api.transitous.org/api/v1/plan` |
| **Open-Meteo Forecast & Geocoding** *(External)* | Destination coordinates & hourly `timezone=auto` weather forecast | `https://geocoding-api.open-meteo.com/v1/search`, `https://api.open-meteo.com/v1/forecast` |
| **Multilingual Wikipedia + Optional Geoapify/Overpass** *(External)* | Nearby sights, museums, thumbnails, extracts & optional dining/reviews | `https://{lang}.wikipedia.org/w/api.php`, optional `PLACES_API_BASE_URL` / `https://overpass-api.de/api/interpreter` |
| **OpenAI-Compatible LLM API** *(External)* | Structured JSON day-trip itinerary & grounded Spot Story translation | `${LLM_BASE_URL}/chat/completions` |


---

# 3. Developer Diary


## 3.1 Development Milestones

| # | Date | Activity | Result | Issues |
|---|---|---|---|---|
| 1.0 | 09.12. | Initialized TripPulse repository, `.gitignore`, `.env.example`, control docs (`AGENTS.md`, `PROJECT_SPEC.md`, `ARCHITECTURE.md`, `ADR.md`), `PROJECT_DOCUMENTATION.md`, and TDD prompt logger (`scripts/export-prompt-log.py`). | Clean foundation, verified unit tests for prompt logging, and initial `docs/milestones/M1.md` generated. | External API live payloads still to be verified in M1.1. |
| 1.1 | 09.12. | Built `scripts/verify_external_apis.py` + offline `unittest` suite (`scripts/test_verify_external_apis.py`), executed live API verification spike for *Hildesheim Hbf -> Goslar*, and pivoted primary transit API to **Transitous / MOTIS (DELFI)** (`ADR-08`) after `v6.db.transport.rest` returned DNS `NXDOMAIN`. | Verified `200 OK` live payloads for Transitous Geocode (`91.3–138.0 ms`), Transitous Plan (`116.2–145.2 ms`, real `erixx RE10` Hildesheim Hbf ↔ Goslar), Open-Meteo Geocoding & Forecast (`68.6–165.8 ms`), Wikipedia GeoSearch & Extracts; empirically confirmed Wikimedia `403 Forbidden` without custom `User-Agent` and added macOS SSL auto-fallback. | `v6.db.transport.rest` returned DNS `NXDOMAIN` (replaced via ADR-08), `overpass-api.de` returned `502`/timeout under load, and LLM probe was `SKIPPED` pending `.env` key selection. |
| 1.2 | 09.12. | Authored anti-slop Check-In I slide outline & speaker guide (`docs/checkins/checkin-1.md`) mapped to `Template/CoCo - CheckIn - Template.pptx`, and built executable live demo runner (`scripts/demo-checkin1.sh`) with offline `unittest` coverage (`scripts/test_demo_checkin1.py`). | Verified offline tests (`--dry-run`, `bash -n`) and live terminal demo run covering Transitous `RE10`, Open-Meteo Goslar forecast, Wikimedia `403` vs `200` User-Agent quirk, and `verify_external_apis.py` summary table. | Pending slide transfer into `.pptx` and Learnweb upload by Sun 13.12. |
| 2.0 | 16.12. | Authored Contract-First OpenAPI 3.0 specifications in `specs/` (`api-gateway.yaml`, `mobility-service.yaml`, `context-service.yaml`, `itinerary-ai-service.yaml`) with EU-wide `timezone`/`countryCode`, multimodal `travelMode`, categorized places/dining, and multilingual Spot Story endpoints, plus CI validation (`scripts/validate_openapi.py`, `specs/test_*.py`). | All 4 OpenAPI specs and contract tests pass in CI (`PR #5`). | None. |
| 2.1 | 18.12. | Implemented Maven parent POM and 4 Spring Boot 3.4 microservices (`api-gateway`, `mobility-service`, `context-service`, `itinerary-ai-service`) with PostgreSQL/Flyway migration, Caffeine caches, Resilience4j protection, parallel `CompletableFuture` fan-out, Transitous multimodal routing, Open-Meteo `timezone=auto`, multilingual `{lang}.wikipedia.org` + optional Geoapify/Overpass, LLM-grounded Spot Story, Swagger UI, and `docker-compose.yml`. | 42 Java tests passing and Docker Compose wired (`PR #6`). | None. |
| 2.2 | 22.12. | Built React 19 + Vite 6 + TypeScript + Tailwind CSS v4 + React-Leaflet frontend (`frontend/`) with Zod-validated `api-gateway` client, EU autocomplete search bar, multimodal toggle, `PARTIAL` warnings banner, transit/weather/cyclist safety panels, categorized map (`ALL`/`SIGHT`/`MUSEUM`/`DINING`), multilingual Spot Story Drawer with Web Speech API TTS, Docker/Nginx container (`3000:80`), root `README.md`, and Check-In II guide (`docs/checkins/checkin-2.md`). | `npm run build`, `npm test -- --run` (15 Vitest/RTL tests), `ui_audit.py`, and `impeccable detect` pass cleanly. | Live end-to-end Docker Compose demo run to be rehearsed before Tue 05.01. Check-In II. |

---

## 3.2 Prompt Log

| Milestone-ID | Pfad zur .md file |
|---|---|
| 1 | `docs/milestones/M1.md` |
| 2 | `docs/milestones/M2.md` |
| 3 | `docs/milestones/M3.md` |
| 4 | `docs/milestones/M4.md` |
| 5 | `docs/milestones/M5.md` |


---

# 4. AI / API Reflection Report

> *TBD — populated incrementally at Check-In II–IV.*

## 4.1 AI Integration Reflection

TBD — populated incrementally at Check-In II–IV.

---

## 4.2 API Integration Reflection

TBD — populated incrementally at Check-In II–IV.

---

## 4.3 Alignment Between AI and API Contracts

TBD — populated incrementally at Check-In II–IV.


---

# 5. Lessons Learned

> *TBD — populated incrementally at Check-In II–IV.*


---

# 6. Future Work

> *TBD — populated incrementally at Check-In II–IV.*


---

# 7. Evaluation of your Project
Below, you have the opportunity to present arguments in support of the evaluation of your project

# 7.1 Basic Requirements
*TBD — populated incrementally at Check-In II–IV.*

# 7.1 Project Complexity
*TBD — populated incrementally at Check-In II–IV.*

---

# Appendix (Optional)
