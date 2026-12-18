# Check-In I — Slide Outline & Speaker Guide

- **Course Gate:** Check-In I (Use-Case, Target Group, Selected APIs & First Experiences)
- **Deadlines:** Slides due **Sun 13.12.** on Learnweb | In-person presentation **Tue 15.12.**
- **Template:** `Template/CoCo - CheckIn - Template.pptx`
- **Hard Time-Box:** **5:00 min** max (planned **4:30 min** + **0:30 min** buffer)

## Pacing Budget (5:00 Hard Cutoff)

| Slide | Section | Target Time | Cumulative |
| :--- | :--- | :--- | :--- |
| Title | Title Slide | `0:15` | `0:15` |
| Slide 1 | Use-Case & Target Group | `0:50` | `1:05` |
| Slide 2 | Planned Microservices & Selected APIs | `0:55` | `2:00` |
| Slide 3 | First Live API Experiences (Hildesheim Hbf -> Goslar) | `0:55` | `2:55` |
| Slide 4 | Live Demo (`bash scripts/demo-checkin1.sh`) | `1:20` | `4:15` |
| Slide 5 | Thank You / Q&A | `0:15` | `4:30` |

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

- **Command:** `bash scripts/demo-checkin1.sh` (~9s runtime; runs `verify_external_apis.py` at the end)
- **Talking Points (~1:20):**
  1. Show live Transitous `RE10` (`erixx`) itinerary from `Hildesheim Hbf` to `Goslar` in UTC.
  2. Show Open-Meteo Goslar geocoding + `Europe/Berlin` hourly forecast (highlight rain probability >60% indoor trigger).
  3. Show live Wikimedia `403` (default `Python-urllib`) vs `200` (`TripPulse-API-Spike/1.0`) + top 3 Goslar POIs, then point at the probe summary table (latencies + Overpass `502`).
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

---

## Speaking Script (~4:30 Target, 5:00 Hard Cutoff)

### Title Slide *(~0:15)*
> Good afternoon everyone. My project is **TripPulse** — a weather-, transit-, and POI-aware day-trip composer for Germany. In the next few minutes, I'll cover the use case, the microservices and APIs, my first live findings, and a quick live API demo.

### Slide 1 — Use-Case & Target Group *(~0:50)*
> If you're a student in Hildesheim planning a spontaneous weekend train trip — say to Goslar — you normally have to juggle DB Navigator, a weather app, and Google Maps or Wikipedia separately.
>
> **TripPulse** unifies that for university students and regional-transit travelers in Germany. You enter origin, destination, date, budget in euros, and interests. TripPulse composes a time-blocked itinerary matching your real train arrival and departure times, staying within budget, and automatically prioritizing indoor sights when rain probability exceeds 60 percent.
>
> Ticket booking, payments, and user accounts are intentionally out of scope.

### Slide 2 — Planned Microservices & Selected APIs *(~0:55)*
> Architecturally, TripPulse uses four Spring Boot microservices plus a React and Leaflet frontend, integrating **four external APIs**:
>
> - **`api-gateway`** is the single BFF entry point: it fans out calls in parallel, propagates correlation IDs, and supports graceful partial degradation (`status: PARTIAL` with structured warnings) if an upstream API fails.
> - **`mobility-service`** queries **Transitous** — an open MOTIS routing API backed by Germany's official DELFI transit feed — with a Caffeine cache.
> - **`context-service`** fetches geocoding and hourly weather from **Open-Meteo**, plus nearby sights from **Wikipedia GeoSearch** — with OSM Overpass as an optional cached source.
> - **`itinerary-ai-service`** calls an **OpenAI-compatible LLM** to build the JSON plan, enforces deterministic guardrails, and stores saved trips in PostgreSQL.

### Slide 3 — First Live API Experiences (`Hildesheim Hbf -> Goslar`) *(~0:45)*
> Testing the real APIs early for **Hildesheim to Goslar** caught four practical issues right away:
>
> 1. First, my original DB API was completely offline, so I switched to **Transitous**, which gave me the real direct `RE10` train in about 116 milliseconds.
> 2. Second, **Wikipedia** blocked my first request with a `403` because I didn't send a proper app name in the User-Agent header — adding that fixed it to `200 OK`.
> 3. Third, **OpenStreetMap Overpass** was overloaded and returned `502`, so I made Wikipedia my primary source for attractions and Overpass only an optional backup.
> 4. And fourth, the train API returns **UTC** while the weather API returns **German local time**, so my mobility service will convert everything to `Europe/Berlin` so the schedule matches.

### Slide 4 — Live Demo *(~1:20)*
> `[Switch to terminal — pre-zoomed font, already in repo root]`
>
> Let's run all four checks live with `bash scripts/demo-checkin1.sh`.
>
> `[Press Enter — takes ~9 seconds total; narrate as each block prints]`
>
> 1. **Transitous:** Live DELFI routing from Hildesheim Hbf to Goslar — direct `erixx RE10`, around 40 minutes, zero transfers, timestamps in UTC.
> 2. **Open-Meteo:** Geocodes Goslar and pulls hourly `Europe/Berlin` forecast — temperature, rain probability, and weather code. When rain crosses 60 percent, our AI service prioritizes indoor POIs.
> 3. **Wikipedia quirk:** Same endpoint, two User-Agents — **`HTTP 403`** with default `Python-urllib`, **`HTTP 200`** with `TripPulse-API-Spike/1.0`, returning the top three Goslar POIs with distances and page IDs.
> 4. **Probe table:** Finally, our Python verification runner prints status codes and latencies across every endpoint — including Overpass returning `502 Bad Gateway` live.
>
> *(Wi-Fi fallback: switch to `docs/PROJECT_SPEC.md` Section 7 and point to the saved outputs.)*

### Slide 5 — Thank You / Q&A *(~0:20)*
> `[Switch back to Slide 5]`
>
> Next for Check-In II, I'll finalize the OpenAPI 3.0 contracts and build the four Spring Boot microservices plus the React frontend. To stand out from standard weather-and-trip planners, I also plan to add **multimodal Bike + Train routing** — which Transitous already supports — and a **live categorized map** showing museums, sights, and restaurants with real ratings. Thanks for listening — I'd love your feedback and questions!

### Delivery Tips & Live Demo Commands
- **Pre-stage before your slot:** Open terminal in the repo root, zoom font (`Cmd +`), and run `bash scripts/demo-checkin1.sh` once to verify Wi-Fi and warm up DNS.
- **One-command live demo (~9s):** `bash scripts/demo-checkin1.sh`
- **Dry-run (prints exact `curl` commands without hitting network):** `bash scripts/demo-checkin1.sh --dry-run`
- **Custom date:** `bash scripts/demo-checkin1.sh --date 2026-12-16`
- **Unified probe table only:** `python3 scripts/verify_external_apis.py`
- **Slide order note:** In `docs/checkins/CoCo-CheckIn1-SonThienNguyen.pptx`, check Slide 4 vs Slide 5 order before presenting (`Live Demo` is currently placed before `First Live API Experiences` while footers say `5` and `4`).
- **Time-box safety:** Don't wait silently if Wi-Fi stalls — switch straight to `docs/PROJECT_SPEC.md` Section 7.
- Google Slides logo note: `Template/CoCo - CheckIn - Template.pptx` embeds the EnIA logo as Windows `.emf` (`image1.emf`/`image2.emf`), which Google Slides distorts. Insert `docs/checkins/assets/enia-logo.png` directly instead.
