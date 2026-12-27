# MashUp-Engineering: Project Documentation

# Student Info

- Name: Son Thien Nguyen
- Student ID: 1751364
___

# 1. Project Description

## 1.1 Project Title
TripPulse

## 1.1 Use Case
**TripPulse** is a **EU-wide Weather-, Multimodal Transit-, Holiday-, and Cultural Spot-Story Day-Trip Composer** for travelers across Europe (starting from Germany / Hildesheim). The scope has been live-verified across European cross-border and domestic routes such as `DE`, `NL`, `AT`, `CH`, `CZ`, and `FR`, rather than being limited to Germany-only Deutsche Bahn schedules. A user enters an origin (station, street address, or coordinates), a destination, the travel date, a time window, a multimodal access mode (`WALK_TRANSIT`, `BIKE_TRANSIT`, `CAR_TRANSIT`), a rail product filter (`REGIONAL_ONLY` / Deutschlandticket as the default vs. `ALL` including ICE/IC/TGV), a budget in `EUR`, and personal interests. TripPulse then orchestrates live external APIs in parallel across dedicated microservices. This covers door-to-door rail+bus+bike routing on Transitous / MOTIS, Open-Meteo `timezone=auto` hourly weather, Nager.Date national/regional public holiday detection, multilingual `{lang}.wikipedia.org` plus Geoapify/Overpass categorized POIs and dining (`SIGHT`, `MUSEUM`, `RESTAURANT`, `CAFE` with opening hours, dietary tags, and ratings), and an OpenAI-compatible LLM (`gemini-3.5-flash-lite`) guarded by schema and grounding validation. The result is a realistic, time-blocked day-trip itinerary with interactive AI schedule refinement (`POST /api/v1/trips/refine`), clickable multilingual **Spot Story Drawer** cards (grounded Wikipedia cultural summaries with browser Web Speech API text-to-speech), shareable saved trips using `6`-character short codes stored in PostgreSQL, and `status: PARTIAL` graceful degradation when any external API is slow or unavailable.

## 1.2 Target Group
University students (especially Deutschlandticket holders starting in Germany) and spontaneous, budget-conscious day travelers across Europe who want weather-adapted, multimodal (walk/bike/transit) cultural day trips.

## 1.3 Implementation essentials
- IDE(s): Antigravity CLI / Antigravity IDE, Visual Studio Code, Docker Compose
- AI Assistant(s): Google Antigravity (Gemini 4 Carbon / Neon / Helium)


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

    subgraph External["External Systems (EU-Wide)"]
        DBAPI["Transitous / MOTIS (api.transitous.org)<br/>Type: External API (EU GTFS / DELFI)<br/>Protocol: REST / HTTPS"]
        WeatherAPI["Open-Meteo Forecast & Geocoding API<br/>Type: External API<br/>Protocol: REST / HTTPS"]
        PoiAPI["Wikipedia ({lang}.wikipedia.org) + Places / Overpass<br/>Type: External API (POIs, Photos, Reviews)<br/>Protocol: REST / HTTPS"]
        HolidayAPI["Nager.Date Public Holidays API (date.nager.at)<br/>Type: External API (EU Holidays)<br/>Protocol: REST / HTTPS"]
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

---

## 2.1 API Overview

| API Name | Purpose | Endpoint(s) Used |
| :--- | :--- | :--- |
| **TripPulse API Gateway** *(Internal)* | Single BFF entry point, parallel fan-out, AI itinerary refinement, saved-trip short-code sharing/deletion, station/address proxy & Spot Story routing | `POST /api/v1/trips/plan`, `POST /api/v1/trips/refine`, `POST /api/v1/trips/save`, `GET /api/v1/trips/code/{shortCode}`, `GET /api/v1/trips/{tripId}`, `DELETE /api/v1/trips/{tripId}`, `GET /api/v1/trips/stations`, `GET /api/v1/trips/spots/{pageId}/story` |
| **Mobility Service** *(Internal)* | EU-wide station/address/place lookup & multimodal (`WALK`/`BIKE`/`CAR` + regional/long-distance rail & local bus/tram) journeys | `GET /api/v1/mobility/stations`, `GET /api/v1/mobility/journeys` |
| **Context Enrichment Service** *(Internal)* | Destination geocoding, `timezone=auto` hourly weather, EU public holidays, multilingual POIs/dining & spot details | `GET /api/v1/context/enrichment`, `GET /api/v1/context/spots/{pageId}` |
| **Itinerary AI Service** *(Internal)* | LLM composition & refinement, grounded Spot Story generation, business-rule guardrails & PostgreSQL saved-trips CRUD (`shortCode` + `UUID`) | `POST /api/v1/itineraries/compose`, `POST /api/v1/itineraries/save`, `GET /api/v1/itineraries/code/{shortCode}`, `GET /api/v1/itineraries/{tripId}`, `DELETE /api/v1/itineraries/{tripId}`, `POST /api/v1/itineraries/spot-story` |
| **Transitous / MOTIS (EU GTFS / DELFI)** *(External)* | Live EU-wide station/address autocomplete & door-to-door multimodal rail/bus/tram schedules (`transitModes` filter for `REGIONAL_ONLY` vs `ALL`) | `https://api.transitous.org/api/v1/geocode`, `https://api.transitous.org/api/v1/plan` |
| **Open-Meteo Forecast & Geocoding** *(External)* | Destination coordinates, country code & hourly `timezone=auto` weather forecast | `https://geocoding-api.open-meteo.com/v1/search`, `https://api.open-meteo.com/v1/forecast` |
| **Multilingual Wikipedia + Geoapify Places / Overpass** *(External)* | Nearby sights, museums, thumbnails, extracts, `langlinks` & categorized dining/opening-hours/dietary tags | `https://{lang}.wikipedia.org/w/api.php`, `https://api.geoapify.com/v2/places` (`PLACES_API_BASE_URL`) / `https://overpass-api.de/api/interpreter` |
| **Nager.Date Public Holidays API** *(External)* | EU national & federal-state public holiday detection for venue-closure advisories | `https://date.nager.at/api/v3/PublicHolidays/{year}/{countryCode}` |
| **OpenAI-Compatible LLM API (Google AI Studio Gemini)** *(External)* | Structured JSON day-trip itinerary composition, custom refinement & grounded Spot Story translation | `${LLM_BASE_URL}/chat/completions` (`https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`) |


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
| 2.2 | 22.12. | Delivered the full Check-In II state across PRs `#7`–`#10`: React 19 + Vite 6 + TypeScript + Tailwind CSS v4 + React-Leaflet frontend (`frontend/`) with a Zod-validated `api-gateway` client, EU autocomplete search bar, multimodal toggle, `PARTIAL` warnings banner, transit/weather/cyclist safety panels, and a categorized map (`ALL`/`SIGHT`/`MUSEUM`/`DINING`); a sticky parallel planning workspace with manual POI add/remove; Deutschlandticket (`REGIONAL_ONLY` vs `ALL`) and street `ADDRESS` door-to-door bus+rail routing; Nager.Date public holiday advisories; Geoapify dining/opening-hours enrichment; interactive AI itinerary refinement (`POST /api/v1/trips/refine`); shareable `6`-char saved trips (`POST /save`, `GET /code/{shortCode}`, `DELETE /{tripId}`); a multilingual Spot Story Drawer with Web Speech API TTS; full 6-container Docker Compose verification; root `README.md`; and the Check-In II guide (`docs/checkins/checkin-2.md`). | 48 Vitest frontend tests and the backend Maven suites pass in CI; `npm run build`, `ui_audit.py`, and `impeccable detect` pass cleanly. | Live end-to-end Docker Compose demo run to be rehearsed before Tue 05.01. Check-In II. |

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

> *Check-In I–II baseline; to be expanded with M3 validation/fault-injection and M4 evaluation metrics.*

## 4.1 AI Integration Reflection

Contract-First OpenAPI authoring (`4` YAML specs plus a contract validator), multi-module Spring Boot 3.4 scaffolding, and React 19 + Leaflet UI wiring were all produced through TDD plans worked task-by-task. The automated `ponytail-review` gate caught several incorrect or risky AI outputs before merge: an M2.0 response-code schema mismatch, an M2.1 LLM path that accepted a hallucinated `placeId` and a too-broad retry predicate, and an M2.2 stale in-flight `AbortController` race plus a UTC-midnight `toISOString()` off-by-one date bug. Runtime LLM hallucinations were mitigated by constraining candidate `placeId` values to real Wikipedia/Places records, grounding Spot Stories strictly to the fetched Wikipedia extracts, and falling back deterministically whenever the LLM times out or returns invalid JSON.

---

## 4.2 API Integration Reflection

Easiest integrations were **Open-Meteo** and **Nager.Date**: both are zero-auth, return fast (`<170 ms`) JSON, and have clean `timezone=auto` and ISO country-code semantics. The hardest quirks came from transit and Wikimedia: **`v6.db.transport.rest` returned DNS `NXDOMAIN`** during the M1.1 live spike (resolved via `ADR-08`, pivoting to **Transitous / MOTIS**, which also unlocked EU-wide GTFS, `BIKE` access mode, `REGIONAL` vs long-distance filtering, and street `ADDRESS` bus+rail routing), the **Wikimedia API returned `403 Forbidden`** unless an explicit descriptive `User-Agent` header was pinned, **Overpass returned `502`/timeouts** under public-instance load (mitigated via Geoapify Places plus a Wikipedia fallback and Caffeine caching), and **Transitous `type` differences** (`STOP` vs `ADDRESS`/`PLACE`) required coordinate `lat,lon` routing in `/api/v1/plan`. Contract-First OpenAPI 3.0 (`specs/*.yaml`) prevented frontend/backend payload drift across all 4 microservices.

---

## 4.3 Alignment Between AI and API Contracts

Alignment was enforced at three layers in M1–M2: (1) static CI validation (`scripts/validate_openapi.py` plus `specs/test_openapi_specs.py`), (2) backend DTO mapping with an `ItineraryComposerService` candidate-ID allowlist and deterministic fallback, and (3) frontend Zod runtime schemas (`frontend/src/api/schemas.ts`) validating every `api-gateway` response.


---

# 5. Lessons Learned

> *Check-In I–II baseline; to be expanded with M3 validation/fault-injection and M4 evaluation metrics.*

- **Technical:** Running a live API spike before coding caught the `v6.db.transport.rest` `NXDOMAIN` outage and the Wikimedia `403` `User-Agent` requirement early; the Alpine Docker healthcheck `127.0.0.1` vs IPv6 `localhost` subtlety was another concrete runtime lesson.
- **Architectural:** Parallel `CompletableFuture` fan-out in `api-gateway` combined with `status: PARTIAL` degradation and Database-per-Service isolation kept a single slow external dependency from crashing the whole trip plan.
- **AI-related:** Large multi-layer PRs in `M2.1`/`M2.2` consistently surfaced 2–6 review defects, which motivated splitting work into smaller single-responsibility sub-milestones starting in `M3.0a`.
- **API-related:** Always pin a custom `User-Agent`, set explicit timeouts, and provide a zero-card fallback for every external dependency.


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
