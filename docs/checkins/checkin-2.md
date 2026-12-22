# Check-In II — Slide Outline & Live Demo Guide

- **Course Gate:** Check-In II (System Architecture & API Orchestration)
- **Deadlines:** Slides due **Sun 03.01.** on Learnweb | Remote presentation **Tue 05.01.**
- **Template:** `Template/CoCo - CheckIn - Template.pptx`
- **Hard Time-Box:** **5:00 min** max (planned **4:30 min** + **0:30 min** buffer)

## Pacing Budget (5:00 Hard Cutoff)

| Slide | Section | Target Time | Cumulative |
| :--- | :--- | :--- | :--- |
| Title | Title Slide | `0:15` | `0:15` |
| Slide 1 | System Architecture & Microservice Decomposition | `1:05` | `1:20` |
| Slide 2 | Parallel Fan-Out Orchestration & Partial-Failure Design | `1:05` | `2:25` |
| Slide 3 | Live End-to-End Demo (DE + EU + Swagger UI) | `1:50` | `4:15` |
| Slide 4 | Q&A / Next Gate (Check-In III) | `0:15` | `4:30` |

---

## Title Slide

- **Title:** `TripPulse`
- **Subtitle:** `Check-In II: System Architecture & API Orchestration`
- **Presenter:** `[Your Name]`

---

## Slide 1 — System Architecture & Microservice Decomposition

- **Contract-First OpenAPI 3.0:** Four specs under `specs/*.yaml` validated in CI before implementation.
- **Bounded Contexts (4 Spring Boot 3.4 / Java 21 Services + React 19 SPA):**

| Component | Port | Responsibility | State / Cache |
| :--- | :--- | :--- | :--- |
| `frontend` | `3000` | React 19, Tailwind v4, React-Leaflet, Zod DTO checks | `localStorage` saved trip IDs |
| `api-gateway` | `8080` | BFF entry point, parallel fan-out, `X-Correlation-ID` | Stateless |
| `mobility-service` | `8081` | EU stations & `WALK`/`BIKE`/`CAR`+rail (Transitous) | Caffeine (10m) |
| `context-service` | `8082` | Open-Meteo `timezone=auto`, `{lang}.wikipedia.org`, dining | Caffeine (30m) |
| `itinerary-ai-service` | `8083` | LLM itinerary & Spot Story, guardrails, Flyway CRUD | PostgreSQL 16 |

- **Database-per-Service:** Only `itinerary-ai-service` connects to PostgreSQL (`itinerary_db`).

---

## Slide 2 — Parallel Fan-Out Orchestration & Partial-Failure Design

- **Parallel Fan-Out:** `POST /api/v1/trips/plan` calls `mobility-service` and `context-service` concurrently via `CompletableFuture`, then passes combined context to `itinerary-ai-service`.
- **Resilience4j Policies:** Outbound timeouts, retries, and circuit breakers isolate slow external APIs.
- **Degradable Partial Contract:** If transit, weather, or Places fails, `api-gateway` still returns HTTP `200` with `status: PARTIAL` and structured `warnings[]` (`{ service, code, message, fallbackUsed }`).
- **Standardized Errors:** `@RestControllerAdvice` returns `{ code, message, details, timestamp, correlationId }` with proper `400`/`404`/`502`/`503`/`504` statuses.
- **Correlation Tracking:** Every request gets an `X-Correlation-ID` generated at the gateway (or client) and displayed in the UI.

---

## Slide 3 — Live End-to-End Demo Plan (`~1:50`)

1. **DE Domestic (`Hildesheim -> Goslar`, `BIKE_TRANSIT`):**
   - Click quick preset `Hildesheim → Goslar`, verify `Bike + Transit` toggle, submit.
   - Highlight outbound `RE10` leg, local timezone (`Europe/Berlin`), weather + cyclist safety advisory if rain > 60%.
   - Filter map pins (`All` -> `Museums` -> `Dining`), click a Wikipedia sight to open the **Spot Story Drawer**, switch language (`EN` -> `DE` -> `VI`).
2. **EU Cross-Border (`Wien -> Salzburg`, `WALK_TRANSIT`):**
   - Switch preset to `Wien → Salzburg`, show dynamic station country code (`AT`) & `Europe/Vienna` timezone.
   - Open a non-Wikipedia dining card to show graceful *Local Place Details* fallback.
3. **Swagger UI & `curl` Verification:**
   - Open `http://localhost:8080/swagger-ui.html` and run the quick `curl` checks below.

### Copy-Paste Demo Commands
```bash
# 1. Start full stack
docker compose up --build -d

# 2. Verify DE Bike+Transit orchestration
curl -sS -X POST http://localhost:8080/api/v1/trips/plan \
  -H "Content-Type: application/json" \
  -d '{"origin":"Hildesheim","destination":"Goslar","date":"2026-12-23","startTime":"08:00","endTime":"18:00","travelMode":"BIKE_TRANSIT","targetLang":"en","budgetEur":45}' \
  | jq '{status, destinationTimezone, countryCode, warnings, places: (.places | length)}'

# 3. Verify EU Wien -> Salzburg orchestration
curl -sS -X POST http://localhost:8080/api/v1/trips/plan \
  -H "Content-Type: application/json" \
  -d '{"origin":"Wien","destination":"Salzburg","date":"2026-12-23","startTime":"08:00","endTime":"19:00","travelMode":"WALK_TRANSIT","targetLang":"en","budgetEur":60}' \
  | jq '{status, destinationTimezone, countryCode, warnings, items: (.itinerary.items | length)}'

# 4. Verify Spot Story endpoint directly
curl -sS "http://localhost:8080/api/v1/trips/spots/3031865/story?wikiLang=de&targetLang=en&placeName=Kaiserpfalz" \
  | jq '{title, groundedSource, generationMode, fallbackUsed}'
```

- **Wi-Fi / API Fallback:** If an external API or LLM key stalls during the live demo, point out the live `PARTIAL` warning banner in the UI and `DETERMINISTIC_FALLBACK` badge — it demonstrates our resilience design live.

---

## Speaking Script (~4:30 Target, 5:00 Hard Cutoff)

### Title Slide *(~0:15)*
> Hi everyone, welcome back to **TripPulse**. For Check-In II, I'll walk through our contract-first microservice architecture, our parallel orchestration and partial-failure design, and a live end-to-end demo across both German and European routes.

### Slide 1 — System Architecture & Microservice Decomposition *(~1:05)*
> We started contract-first with four OpenAPI 3.0 specifications under `specs/`, validated automatically in GitHub Actions.
>
> Behind our React 19 and Leaflet frontend sit four Spring Boot 3.4 microservices:
> - **`api-gateway`** is the single BFF entry point.
> - **`mobility-service`** wraps Transitous for EU-wide stations and `WALK`, `BIKE`, and `CAR` plus rail journeys with a 10-minute Caffeine cache.
> - **`context-service`** combines Open-Meteo forecasts using `timezone=auto` with multilingual Wikipedia GeoSearch and optional Overpass/Geoapify dining data behind a 30-minute Caffeine cache.
> - **`itinerary-ai-service`** is the only service talking to PostgreSQL 16 via Flyway. It runs LLM itinerary composition and grounded Spot Story translation with deterministic fallbacks.

### Slide 2 — Parallel Fan-Out Orchestration & Partial-Failure Design *(~1:05)*
> When a traveler submits a trip, `api-gateway` generates an `X-Correlation-ID` and fans out to `mobility-service` and `context-service` **in parallel** using `CompletableFuture`.
>
> Both upstream wrappers are explicitly treated as degradable behind Resilience4j timeouts, retries, and circuit breakers. If Transitous or Overpass fails, the gateway doesn't return a 500 — it returns HTTP `200` with `status: PARTIAL` and a structured `warnings[]` list that the frontend renders in an amber banner.
>
> Hard errors always use a consistent `{ code, message, details, timestamp, correlationId }` envelope with real HTTP `4xx`/`5xx` status codes, never `200 OK` on an error.

### Slide 3 — Live End-to-End Demo *(~1:50)*
> `[Share browser at http://localhost:3000]`
>
> 1. Let's click **Hildesheim → Goslar** with **Bike + Transit**. You see the live `RE10` transit legs, weather outlook in `Europe/Berlin`, and any indoor or cyclist rain advisories.
> 2. On the right, our categorized Leaflet map filters **All**, **Museums**, **Sights**, and **Dining** with live counts. Clicking a Wikipedia sight opens our **Spot Story Drawer** — switching between **EN**, **DE**, and **VI** calls `api-gateway` to translate strictly from the grounded Wikipedia extract, with optional browser text-to-speech.
> 3. Next, let's switch to **Wien → Salzburg** — showing our EU-wide scope with `AT` / `Europe/Vienna` metadata and clicking a local dining venue that cleanly shows local place details instead of a broken Wikipedia lookup.
> 4. `[Brief switch to Swagger UI at :8080/swagger-ui.html and terminal]` Here are all gateway endpoints documented from our OpenAPI specs, plus the live `curl` JSON check showing `status`, timezone, and `correlationId`.

### Slide 4 — Q&A & Next Gate *(~0:15)*
> Next for Check-In III, we'll expand automated contract/fault-injection testing with WireMock, tighten validation guardrails, and run live failure-injection demos. Thanks — happy to take questions!
