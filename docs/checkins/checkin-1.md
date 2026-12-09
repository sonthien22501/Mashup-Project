# Check-In I — Slide Outline & Speaker Guide

- **Course Gate:** Check-In I (Use-Case, Target Group, Selected APIs & First Experiences)
- **Deadlines:** Slides due **Sun 13.12.** on Learnweb | In-person presentation **Tue 15.12.**
- **Template:** `Template/CoCo - CheckIn - Template.pptx`
- **Hard Time-Box:** **8:00 min** max (planned **7:00 min** + **1:00 min** buffer)

## Pacing Budget

| Slide | Section | Target Time | Cumulative |
| :--- | :--- | :--- | :--- |
| Title | Title Slide | `0:20` | `0:20` |
| Slide 1 | Project Description, Use-Case & Target Group | `1:10` | `1:30` |
| Slide 2 | Planned Microservices & Selected APIs | `1:20` | `2:50` |
| Slide 3 | First Live API Experiences (Hildesheim Hbf -> Goslar) | `1:40` | `4:30` |
| Slide 4 | Live Demo | `2:15` | `6:45` |
| Slide 5 | Thank You / Q&A | `0:15` | `7:00` |

---

## Title Slide

- **Title:** `TripPulse`
- **Subtitle:** `Check-In I: Use-Case, Target Group & Selected APIs`
- **Presenter:** `[Your Name]`

---

## Slide 1 — Project Description, Use-Case & Target Group

- **Problem:** Spontaneous transit day trips require checking separate rail, weather, and POI apps.
- **Use-Case:** Day-trip composer for origin, destination, date, budget (EUR), and interests.
- **Target Group:** University students and weekend travelers in Germany using regional public transit.
- **Output:** Time-blocked itinerary matching train times, budget, and rain risk (>60% indoor POIs).
- **Scope Boundary:** No ticket booking, payment processing, or user accounts.

---

## Slide 2 — Planned Microservices & Selected APIs

| Microservice | Responsibility | External API |
| :--- | :--- | :--- |
| `api-gateway` | Parallel fan-out, correlation IDs, partial degradation | Internal BFF (`POST /api/v1/trips/plan`) |
| `mobility-service` | Station lookup & rail connections (Caffeine cache) | Transitous / MOTIS (`api.transitous.org`, DELFI) |
| `context-service` | Coordinates, hourly weather & POIs (Caffeine cache) | Open-Meteo & Wikipedia GeoSearch (+ optional Overpass) |
| `itinerary-ai-service` | JSON composition, guardrails, PostgreSQL persistence | OpenAI-compatible LLM (`${LLM_BASE_URL}/chat/completions`) |

- **Architecture Note:** Parallel gateway fan-out with partial-failure degradation (`status: PARTIAL` + `warnings[]`).

---

## Slide 3 — First Live API Experiences (`Hildesheim Hbf -> Goslar`)

- **Dead mirror caught early:** `v6.db.transport.rest` returned DNS `NXDOMAIN`; migrated to Transitous (`ADR-08`), verified `erixx RE10` (39 min direct, ~116 ms).
- **Wikimedia policy & schema:** Default `urllib` User-Agent gets `403 Forbidden`; `query.pages` uses dynamic string `pageid` keys (`Map<String, WikiPage>`).
- **Overpass overload:** `overpass-api.de` returned `502 Bad Gateway` ("workers busy"); Wikipedia GeoSearch is primary POI source, Overpass optional.
- **Timestamp alignment:** Transitous returns UTC (`Z`), Open-Meteo returns `Europe/Berlin`; `mobility-service` normalizes all times to `Europe/Berlin`.

---

## Slide 4 — Live Demo

- **Command:** `bash scripts/demo-checkin1.sh` (runs `verify_external_apis.py` at the end)
- **Talking Points (~2 min):**
  1. Show live Transitous `RE10` (`erixx`) itinerary from `Hildesheim Hbf` to `Goslar` in ~116 ms after `v6.db.transport.rest` returned `NXDOMAIN`.
  2. Show Open-Meteo Goslar geocoding + `Europe/Berlin` hourly forecast (`temperature_2m`, `precipitation_probability`, `weather_code`).
  3. Trigger Wikimedia `403 Forbidden` with default `urllib` User-Agent vs `200 OK` + top 3 POIs with `TripPulse-API-Spike/1.0`, then show full probe table (including Overpass `502`).
- **Wi-Fi Fallback:** Keep `docs/PROJECT_SPEC.md` Section 7 open in a browser/editor tab if lecture-hall Wi-Fi drops.

---

## Slide 5 — Thank You / Q&A

**Anticipated Lecturer Questions:**

1. **Why Transitous instead of the official DB API?**
   Transitous exposes Germany's official open DELFI GTFS/NeTEx feed without paid DB Navigator credentials or unstable community mirrors (`v6.db.transport.rest` returned `NXDOMAIN`).
2. **How do you handle Overpass returning `502 Bad Gateway`?**
   `context-service` uses Wikipedia GeoSearch as the primary POI source, treats Overpass as optional/cached behind a Resilience4j circuit breaker, and `api-gateway` returns `PARTIAL` with `warnings[]` if enrichment degrades.
3. **How do you prevent LLM hallucinations or invalid train times?**
   `itinerary-ai-service` enforces deterministic business-rule guardrails (train window, budget cap, rain >60% indoor priority), runs a 1-shot repair prompt on violation, and falls back to a deterministic builder if validation still fails.
4. **Why split into 4 Spring Boot microservices for a day-trip planner?**
   Each external integration has distinct caching, rate-limit, and failure profiles (`mobility-service` and `context-service` are stateless Caffeine wrappers, while `itinerary-ai-service` owns PostgreSQL and LLM orchestration).
