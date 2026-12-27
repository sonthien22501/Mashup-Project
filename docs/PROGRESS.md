# TripPulse — Milestone Progress & Session Handoff Checklist

> **How to use across fresh sessions:**
> 1. **Start of a new session:** Open a fresh chat and say `Continue` or paste the **Starter Prompt** for the next unchecked milestone below. `AGENTS.md` instructs the AI to read this file + `docs/ARCHITECTURE.md` first.
> 2. **End of every session (before clearing chat):** Check off completed items here, update **Current Status**, run `scripts/export-prompt-log.py` so the current session's transcript is appended to `docs/milestones/M<N>.md`, and commit locally.

---

## Current Status
- **Last Completed:** `M2.2` — React Frontend + Live Categorized Map + Spot Story Drawer + Root `README.md` + Check-In II Prep (`2026-12-22`)
- **Next Up:** `M3.0a` — DTO Bean Validation (`@Valid`) Across Backend Services
- **Next Hard Deadline:** **Sun 03.01.** (Upload Check-In II slides to Learnweb) → **Tue 05.01.** (Check-In II Presentation, Remote)
- **PR Size / Defect Experiment:** Starting with `M3.0a`, milestones are split into smaller, single-responsibility sub-milestones (~1 layer/service per PR) to test whether smaller scopes reduce `ponytail-review` Must-Fix findings compared to large multi-layer PRs (`M2.1` / `M2.2`: 2–4 findings each).
- **Open Decisions:**
  - **LLM Provider (Resolved `2026-12-18`):** Google AI Studio OpenAI-compatible endpoint (`gemini-3.5-flash-lite` free tier, `200 OK` JSON-mode verified).
  - **Places / Dining Provider (Resolved `2026-12-18`):** Zero-card `Wikipedia + Overpass` primary/fallback with optional no-card `Geoapify Places` (`PLACES_API_BASE_URL` / `PLACES_API_KEY`).
  - **Student Info (Resolved `2026-12-27`):** `docs/PROJECT_DOCUMENTATION.md` now lists `Name: Son Thien Nguyen` / `Student ID: 1751364` (template placeholders removed).

### Planned Differentiators (Added After Check-In I Peer Observations)
- [x] **EU-Wide Rail & Dynamic Timezone/Language Scope (`M2.0`–`M2.2`)** — Support European day trips beyond Germany (live-verified `2026-12-16` on Transitous: `DE`, `NL`, `AT`, `CH`, `CZ`, `FR`, including cross-border `Hildesheim -> Amsterdam` and `Wien -> Salzburg`), using Open-Meteo `timezone=auto`, Transitous station `tz`, and dynamic `en` + `{countryLang}.wikipedia.org` routing, with `PARTIAL` degradation on sparse regional feeds.
- [ ] **Multimodal Bike + Transit Routing (`M2.0`–`M2.2`, `M3.0`)** — Backend & frontend UI delivered in `M2.1`–`M2.2` (`WALK_TRANSIT`, `BIKE_TRANSIT`, `CAR_TRANSIT`, cyclist rain advisory banner); `M3.0` validation guardrails pending.
- [ ] **Live Categorized Map: Museums, Sights & Dining with Real Reviews (`M2.0`–`M2.2`, `M3.1`)** — Interactive React-Leaflet map with `ALL`/`SIGHT`/`MUSEUM`/`DINING` filters, ratings, price level, and review snippets delivered in `M2.2`; `M3.1` WireMock/fault-injection hardening pending.
- [ ] **Multilingual Destination Story & Cultural Deep-Dive (`M2.0`–`M2.2`, `M3.0`, `M4.0`)** — Clickable Spot Story Drawer (`EN`/`DE`/`VI`/`FR`, Wikipedia photo/source link, local-venue fallback, Web Speech API TTS) delivered in `M2.2`; `M3.0` grounded-source guardrails and `M4.0` polish/video pending.

---

## Milestone Checklist

### Core Milestone 1 — Check-In I: Use-Case, APIs & First Experiences *(Slides Sun 13.12. · Present Tue 15.12.)*
- [x] **`M1.0` Foundation & Control Files** — `.gitignore`, `.env.example`, `AGENTS.md`, `docs/PROJECT_SPEC.md`, `docs/ARCHITECTURE.md`, `docs/ADR.md`, `docs/PROJECT_DOCUMENTATION.md`, `scripts/export-prompt-log.py` + unit tests, `docs/milestones/M1.md`.
- [x] **`M1.1` Live External API Verification Spike** — Run live requests against `v6.db.transport.rest`, Open-Meteo (geocoding + forecast), Wikipedia GeoSearch / OSM Overpass (and LLM API if key ready) for *Hildesheim Hbf → Goslar*; save verified sample JSON payloads & quirks in `docs/PROJECT_SPEC.md`.
  - *Starter prompt:* `M1.1: Run a live API verification spike for Hildesheim Hbf -> Goslar against v6.db.transport.rest, Open-Meteo, and Wikipedia GeoSearch/Overpass, record verified sample payloads and quirks in docs/PROJECT_SPEC.md, and update docs/PROJECT_DOCUMENTATION.md + docs/PROGRESS.md.`
- [x] **`M1.2` Check-In I Prep** — Draft 2–3 clean slide bullet points (matching `Template/CoCo - CheckIn - Template.pptx`, no AI slop) + 3-min live API demo commands, update `docs/PROJECT_DOCUMENTATION.md` Section 3.1, export `M1.md`.
  - *Starter prompt:* `M1.2: Prepare a concise 2-3 slide outline for Check-In I (Use-Case, Target Group, Selected APIs, First Experiences) and a 3-minute live curl demo script, then update docs/PROJECT_DOCUMENTATION.md and export M1.md.`

---

### Core Milestone 2 — Check-In II: System Architecture & API Orchestration *(Slides Sun 03.01. · Present Tue 05.01., Remote)*
- [x] **`M2.0` Contract-First OpenAPI 3.0 Specs** — Author `specs/api-gateway.yaml`, `specs/mobility-service.yaml`, `specs/context-service.yaml`, `specs/itinerary-ai-service.yaml` (`/api/v1/...`), including EU-wide `timezone`/`countryCode`, multimodal `travelMode` (`WALK_TRANSIT` | `BIKE_TRANSIT` | `CAR_TRANSIT`), categorized places (`MUSEUM`, `SIGHT`, `RESTAURANT`, `CAFE`) with optional ratings/review snippets, and a multilingual spot-story contract (`GET /api/v1/context/spots/{pageId}` + `POST /api/v1/itineraries/spot-story` with `targetLang`, `wikiLang`, `thumbnailUrl`, `sourceUrl`, `whyFamous`, `historyHighlights`).
  - *Starter prompt:* `M2.0: Author Contract-First OpenAPI 3.0 specifications in specs/*.yaml for all 4 TripPulse microservices based on docs/PROJECT_SPEC.md, docs/ARCHITECTURE.md, and the EU-wide scope + differentiators (Bike+Transit, categorized dining/reviews, multilingual Wikipedia spot-story) in docs/PROGRESS.md.`
- [x] **`M2.1` Spring Boot Microservices & Parallel Orchestration** — Scaffold Maven parent POM + 4 Spring Boot 3.4 services (`api-gateway`, `mobility-service`, `context-service`, `itinerary-ai-service`), PostgreSQL + Flyway migration, parallel fan-out orchestration, EU-wide Transitous multimodal `BIKE`/`WALK` routing with dynamic station `tz`, Open-Meteo `timezone=auto`, Places/Dining + dynamic `{lang}.wikipedia.org` (`geosearch` + `extracts|langlinks|pageimages|info`) enrichment with adaptive bike radius, LLM-grounded spot-story translation/summarization, Swagger UI, and `docker-compose.yml`.
  - *Starter prompt:* `M2.1: Implement the Maven parent POM, all 4 Spring Boot microservices matching specs/*.yaml (including EU-wide Transitous Bike+Transit routing with dynamic timezones, categorized sights/museums/restaurants enrichment, and multilingual Wikipedia langlinks/extracts + LLM spot-story endpoint), PostgreSQL + Flyway for itinerary-ai-service, and docker-compose.yml.`
- [x] **`M2.2` React Frontend + Live Categorized Map + Spot Story Drawer + Root `README.md` + Check-In II Prep** — Build React + Vite + TS + Tailwind + React-Leaflet UI wired to `api-gateway` with EU city search, transport mode selector (*Walk / Bike / Car + Transit*), live map pins filtered by Museums, Sights & Restaurants (with ratings/reviews), and a clickable **Spot Story Drawer** (photo, reviews, multilingual "Why It's Famous" history, Wikipedia source link, optional browser TTS Listen button); add root `README.md` quickstart, verify frontend CI/build/tests + UI audits, prepare Check-In II slide guide (`docs/checkins/checkin-2.md`), update `docs/PROJECT_DOCUMENTATION.md`, and export `docs/milestones/M2.md`. *(Pending: live `docker compose up` demo rehearsal once Docker Desktop is running before Check-In II.)*
  - *Starter prompt:* `M2.2: Build the React + Vite + TypeScript + Leaflet frontend under frontend/ wired to api-gateway with EU route search, multimodal transport toggle, live categorized map (museums, sights, restaurants with ratings), and multilingual Spot Story drawer, add root README.md quickstart, verify docker compose up end-to-end, and prepare Check-In II slide notes.`

---

### Core Milestone 3 — Check-In III: API Validation & Error Handling *(Slides Sun 17.01. · Present Tue 19.01., In Person)*
*(Split into single-responsibility sub-milestones to keep each PR small and focused.)*

- [ ] **`M3.0a` Backend DTO Bean Validation (`@Valid`)** — Audit & tighten Jakarta Bean Validation (`@NotBlank`, `@Min`, `@Max`, `@Pattern`, `@Valid`, cross-field `startTime < endTime`) across all 4 Spring Boot services + `@WebMvcTest` HTTP `400` validation tests. *(Scope: backend DTOs & controllers only)*
  - *Starter prompt:* `M3.0a: Audit and tighten Jakarta Bean Validation (@Valid, field constraints, startTime < endTime) across all 4 Spring Boot services and add @WebMvcTest 400 validation tests.`
- [ ] **`M3.0b` Itinerary & Spot-Story Business-Rule Guardrails + 1-Shot Repair** — Implement domain guardrails in `itinerary-ai-service` (time-window inside train arrival/departure, budget cap, rain > 60% indoor priority + cyclist rain advisory for `BIKE_TRANSIT`, grounded-source check on Spot Story so LLM cites only the provided Wikipedia extract, 1-shot LLM repair + deterministic fallback) + JUnit 5/Mockito unit tests. *(Scope: `itinerary-ai-service` only)*
  - *Starter prompt:* `M3.0b: Implement business-rule guardrails (train time-window, budget cap, rain > 60% indoor & bike advisory, grounded-source Spot Story check) plus 1-shot LLM repair and deterministic fallback tests in itinerary-ai-service.`
- [ ] **`M3.0c` Frontend Form/Response Validation & M2.2 Follow-ups** — Add client-side Zod form validation before submission + field-level inline errors in `frontend/`, and resolve the two `M2.2` review follow-ups (local-timezone `getDefaultTripDate()` in `format.ts` and shared `runRequest` abort helper in `App.tsx`). *(Scope: `frontend/` only)*
  - *Starter prompt:* `M3.0c: Add client-side Zod form validation with inline field errors in frontend/ and clean up the M2.2 follow-ups (local-timezone getDefaultTripDate and shared runRequest abort helper).`
- [ ] **`M3.1a` Error Envelope, `X-Correlation-ID` & Resilience4j Hardening** — Audit and harden `@RestControllerAdvice` error envelopes (`{code, message, details, timestamp, correlationId}` with `400`/`404`/`502`/`503`/`504`, never `200` on error), `X-Correlation-ID` propagation across all 4 services, and Resilience4j timeout/retry/circuit-breaker configs (incl. Places/Overpass → Wikipedia fallback). *(Scope: backend error handling & resilience only)*
  - *Starter prompt:* `M3.1a: Audit and harden @RestControllerAdvice error envelopes, X-Correlation-ID propagation, and Resilience4j timeout/retry/circuit-breaker policies (including Places -> Wikipedia fallback) across all 4 backend services.`
- [ ] **`M3.1b` WireMock Fault-Injection & Partial-Failure Contract Tests** — Add WireMock fault-injection tests (timeouts, `502`/`503`, malformed JSON, open circuit breaker) verifying `status: PARTIAL` + `warnings[]` end-to-end across `api-gateway`, `mobility-service`, and `context-service`. *(Scope: backend integration tests only)*
  - *Starter prompt:* `M3.1b: Add WireMock fault-injection and partial-failure contract tests across api-gateway, mobility-service, and context-service verifying status: PARTIAL and structured warnings[].`
- [ ] **`M3.2` Smoke Test Script & Check-In III Prep** — Add `scripts/smoke-test.sh` (including live "stop `context-service`" degradation check), author `docs/checkins/checkin-3.md`, update `docs/PROJECT_DOCUMENTATION.md`, and export `docs/milestones/M3.md`. *(Scope: scripts & docs only)*
  - *Starter prompt:* `M3.2: Create scripts/smoke-test.sh (including live stop-context-service partial-failure test), author docs/checkins/checkin-3.md, update docs/PROJECT_DOCUMENTATION.md, and export docs/milestones/M3.md.`

---

### Core Milestone 4 — Check-In IV: Prompting, Context & Reflexion *(Slides Sun 31.01. · Present Tue 02.02., In Person)*
- [ ] **`M4.0a` Frontend UI/UX Polish & Responsive States** — Polish loading skeletons, degraded/empty states, mobile & tablet responsive layout, live map filters, and Bike+Transit flow; verify `ui_audit.py` + live `impeccable detect`. *(Scope: `frontend/` UI polish only)*
  - *Starter prompt:* `M4.0a: Polish frontend responsive layout, loading skeletons, and degraded/empty states, and verify ui_audit.py and live impeccable detect pass with 0 findings.`
- [ ] **`M4.0b` Screenshots & 2-Min Demo Video Assets (10% Bonus)** — Capture 3–4 UI screenshots in `docs/images/`, draft 2-min demo video script/shotlist covering DE Bike+Transit, EU route, categorized map & Spot Story Drawer. *(Scope: demo assets & docs only)*
  - *Starter prompt:* `M4.0b: Prepare the 2-minute demo video script, shotlist, and screenshot checklist for docs/images/ covering DE Bike+Transit, EU route, categorized map, and Spot Story Drawer.`
- [ ] **`M4.1a` 5-Case LLM Evaluation Harness** — Build and run a repeatable 5-case golden day-trip evaluation script (DE + EU routes, rain > 60%, Bike+Transit, multilingual Spot Story) and record empirical metrics. *(Scope: evaluation script & results only)*
  - *Starter prompt:* `M4.1a: Build and run a 5-case golden day-trip LLM evaluation script and record empirical quality, guardrail-compliance, and fallback metrics.`
- [ ] **`M4.1b` Section 4–5 Reflection & Check-In IV Prep** — Audit `M1.md`–`M4.md` for concrete prompting/context engineering evidence, write Sections 4 & 5 of `docs/PROJECT_DOCUMENTATION.md`, author `docs/checkins/checkin-4.md`, and export `docs/milestones/M4.md`. *(Scope: reflection & slides docs only)*
  - *Starter prompt:* `M4.1b: Audit M1-M4 logs for prompting/context engineering evidence, draft Sections 4-5 of docs/PROJECT_DOCUMENTATION.md, author docs/checkins/checkin-4.md, and export docs/milestones/M4.md.`

---

### Core Milestone 5 — Final Submission & Presentation *(Submit Tue 16.02.27 · Pitch Tue 02.03.27)*
- [ ] **`M5.0a` Final Documentation & 1:1 Codebase Audit** — Verify `docs/PROJECT_DOCUMENTATION.md` matches actual code/APIs 1:1, fill Student Info & Sections 6–7, embed `docs/images/` in Appendix. *(Scope: documentation audit only)*
  - *Starter prompt:* `M5.0a: Audit docs/PROJECT_DOCUMENTATION.md 1:1 against the codebase, complete Student Info and Sections 6-7, and embed docs/images/ in the Appendix.`
- [ ] **`M5.0b` Clean Full-Stack Run, `M5.md` Export & Final Pitch Prep** — Verify fresh `docker compose up --build` + full backend/frontend/smoke suites, export `docs/milestones/M5.md`, and prepare 8-min final presentation notes. *(Scope: verification & presentation prep only)*
  - *Starter prompt:* `M5.0b: Verify fresh docker compose up --build and all automated test suites, export docs/milestones/M5.md, and prepare 8-minute final presentation notes.`

---

## Mandatory End-of-Milestone Documentation & Prompt-Log Gate (Before Opening Any PR — M3.0a–M5.0b)
1. **Branch check** — Ensure all work is on a dedicated milestone/feature branch (never direct commits to `main`).
2. **`specs/*.yaml` + `docs/ARCHITECTURE.md` 1:1 sync** — Reflect every new/changed endpoint, param, DTO field, or external API 1:1 in `specs/*.yaml` and `docs/ARCHITECTURE.md` (Service Map, Mermaid diagram, §3), then run `python3 scripts/validate_openapi.py`.
3. **`docs/PROJECT_DOCUMENTATION.md` Sections 2, 2.1, 3.1, 4–7 sync** — Update architecture/API sections if changed, add the milestone row to Section 3.1, and record concrete empirical observations in Sections 4–7 without fabricating unrun work.
4. **`docs/PROGRESS.md` + `AGENTS.md` Active Milestone ID update** — Check off completed items, update `Current Status`, and bump `Active Milestone ID` when advancing milestones.
5. **Verbatim prompt-log export & verification** — Run `python3 scripts/export-prompt-log.py --transcript <current-main-session-transcript_full.jsonl> --default-mid <MID>` (main-session transcript only), then run `python3 -m unittest discover -s scripts -p "test_*.py" -v` and `python3 -m unittest discover -s specs -p "test_*.py" -v` before opening the PR (verify `.github/workflows/ci.yml` passes before merging).
