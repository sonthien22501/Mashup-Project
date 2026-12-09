# TripPulse — Milestone Progress & Session Handoff Checklist

> **How to use across fresh sessions:**
> 1. **Start of a new session:** Open a fresh chat and say `Continue` or paste the **Starter Prompt** for the next unchecked milestone below. `AGENTS.md` instructs the AI to read this file + `docs/ARCHITECTURE.md` first.
> 2. **End of every session (before clearing chat):** Check off completed items here, update **Current Status**, run `scripts/export-prompt-log.py` so the current session's transcript is appended to `docs/milestones/M<N>.md`, and commit locally.

---

## Current Status
- **Last Completed:** `M1.2` — Check-In I Prep (`2026-12-09`)
- **Next Up:** `M2.0` — Contract-First OpenAPI 3.0 Specs (after uploading Check-In I slides by Sun 13.12.)
- **Next Hard Deadline:** **Sun 13.12.** (Upload Check-In I slides to Learnweb) → **Tue 15.12.** (Check-In I Presentation)
- **Open Decisions:** Confirm runtime LLM API provider in `.env` (e.g. GWDG AcademicCloud, Gemini API, or OpenAI) and fill `[Your Name]` / `[Your Student ID Number]` in `docs/PROJECT_DOCUMENTATION.md`.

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
- [ ] **`M2.0` Contract-First OpenAPI 3.0 Specs** — Author `specs/api-gateway.yaml`, `specs/mobility-service.yaml`, `specs/context-service.yaml`, `specs/itinerary-ai-service.yaml` (`/api/v1/...`).
  - *Starter prompt:* `M2.0: Author Contract-First OpenAPI 3.0 specifications in specs/*.yaml for all 4 TripPulse microservices based on docs/PROJECT_SPEC.md and docs/ARCHITECTURE.md.`
- [ ] **`M2.1` Spring Boot Microservices & Parallel Orchestration** — Scaffold Maven parent POM + 4 Spring Boot 3.4 services (`api-gateway`, `mobility-service`, `context-service`, `itinerary-ai-service`), PostgreSQL + Flyway migration, parallel fan-out orchestration, Swagger UI, and `docker-compose.yml`.
  - *Starter prompt:* `M2.1: Implement the Maven parent POM, all 4 Spring Boot microservices matching specs/*.yaml, PostgreSQL + Flyway for itinerary-ai-service, and docker-compose.yml.`
- [ ] **`M2.2` React Frontend + Root `README.md` + Check-In II Prep** — Build React + Vite + TS + Tailwind + React-Leaflet UI wired to `api-gateway`, add root `README.md` quickstart, verify live end-to-end flow, update `docs/PROJECT_DOCUMENTATION.md`, export `M2.md`.
  - *Starter prompt:* `M2.2: Build the React + Vite + TypeScript + Leaflet frontend under frontend/ wired to api-gateway, add root README.md quickstart, verify docker compose up end-to-end, and prepare Check-In II slide notes.`

---

### Core Milestone 3 — Check-In III: API Validation & Error Handling *(Slides Sun 17.01. · Present Tue 19.01., In Person)*
- [ ] **`M3.0` Schema & Business-Rule Validation** — Add Jakarta Bean Validation (`@Valid`) across DTOs + domain guardrails in `itinerary-ai-service` (time-window inside train arrival/departure, budget cap, rain > 60% indoor priority, 1-shot LLM repair + deterministic fallback) + Zod validation in frontend.
  - *Starter prompt:* `M3.0: Implement Jakarta Bean Validation across all 4 services, business-rule guardrails + repair/fallback in itinerary-ai-service, and Zod response validation in frontend/.`
- [ ] **`M3.1` Standardized Errors, Resilience4j & Partial Failure** — Add `@RestControllerAdvice` error envelopes (`{code, message, details, timestamp, correlationId}`), `X-Correlation-ID` propagation, Resilience4j timeouts/retries/circuit breakers, and degraded `status: PARTIAL` + `warnings[]` UI banners.
  - *Starter prompt:* `M3.1: Add standardized @RestControllerAdvice error envelopes, X-Correlation-ID propagation, Resilience4j policies, and graceful PARTIAL degradation across backend and UI.`
- [ ] **`M3.2` Automated Test Suite & Check-In III Prep** — JUnit 5 + Mockito business-rule tests, `@WebMvcTest` contract/400/503 tests, WireMock fault-injection tests, `scripts/smoke-test.sh`, live "stop `context-service`" demo rehearsal, export `M3.md`.
  - *Starter prompt:* `M3.2: Add JUnit 5, MockMvc, and WireMock fault-injection/resilience tests plus scripts/smoke-test.sh, verify all suites pass, and prepare Check-In III demo notes.`

---

### Core Milestone 4 — Check-In IV: Prompting, Context & Reflexion *(Slides Sun 31.01. · Present Tue 02.02., In Person)*
- [ ] **`M4.0` UI/UX Polish & 2-Min Demo Video (10% Bonus)** — Polish responsive UI, loading skeletons, degraded banners, capture 3–4 screenshots in `docs/images/`, record 2-min demo video.
  - *Starter prompt:* `M4.0: Polish the React UI/UX (responsive layout, loading states, degraded banners) and prepare a 2-minute demo video script + screenshot checklist for docs/images/.`
- [ ] **`M4.1` 5-Case LLM Evaluation & Section 4–5 Reflection** — Run 5 golden day-trip scenarios, audit `M1.md`–`M4.md` for real prompting/context examples, write Sections 4 & 5 of `docs/PROJECT_DOCUMENTATION.md`, prepare Check-In IV slides, export `M4.md`.
  - *Starter prompt:* `M4.1: Run a 5-case LLM evaluation script, audit M1-M4 logs for prompting/context engineering evidence, draft Sections 4-5 of docs/PROJECT_DOCUMENTATION.md, and prep Check-In IV slides.`

---

### Core Milestone 5 — Final Submission & Presentation *(Submit Tue 16.02.27 · Pitch Tue 02.03.27)*
- [ ] **`M5.0` Final Audit, Clean Run & Delivery** — Verify `docs/PROJECT_DOCUMENTATION.md` matches actual code/APIs 1:1, fill Student Info & Sections 6–7, embed `docs/images/` in Appendix, verify fresh `docker compose up --build` + tests, export `M5.md`, rehearse 8-min final presentation.
  - *Starter prompt:* `M5.0: Run a full 1:1 audit of docs/PROJECT_DOCUMENTATION.md against the codebase, complete Sections 6-7 + Appendix screenshots, verify clean docker compose up and all tests, and export M5.md.`

---

## End-of-Session Mini-Checklist (Before Clearing Chat)
1. Ensure all work is on a dedicated milestone/feature branch (never direct commits to `main`).
2. Update checkboxes & **Current Status** in `docs/PROGRESS.md` (and `Active Milestone ID` in `AGENTS.md` if changed).
3. Run `python3 scripts/export-prompt-log.py --transcript <current-session-transcript_full.jsonl> --default-mid <MID>` to append verbatim entries to `docs/milestones/M<N>.md`.
4. Commit on the feature branch, push, and open a PR into `main` (verify `.github/workflows/ci.yml` passes before merging).
