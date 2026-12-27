# TripPulse — Repository Control & Engineering Rules

> **Active Milestone ID:** `3.0a` *(Update whenever switching milestones)*

## 1. Project Overview
**TripPulse** is a Weather-, Transit-, and POI-Aware Day-Trip Composer for travelers across Europe (starting from Germany).
- **Backend:** Java 21 (LTS), Spring Boot 3.4.x, Maven multi-module under `services/` (`api-gateway`, `mobility-service`, `context-service`, `itinerary-ai-service`), PostgreSQL 16 + Flyway, Resilience4j, SpringDoc OpenAPI.
- **Frontend:** React 19 + Vite + TypeScript + Tailwind CSS + React-Leaflet + Zod under `frontend/`.
- **Runtime:** Docker + Docker Compose (`docker-compose.yml`).

## 2. Strict Engineering Rules
1. **Contract-First OpenAPI 3.0:** Author and update `specs/*.yaml` (`api-gateway.yaml`, `mobility-service.yaml`, `context-service.yaml`, `itinerary-ai-service.yaml`) **before** writing or modifying service controllers/DTOs.
2. **Standardized Error Envelope:** Every service must use `@RestControllerAdvice` returning `{ code, message, details, timestamp, correlationId }` with accurate HTTP `4xx`/`5xx` status codes (`400`, `404`, `502`, `503`, `504`). **Never** return HTTP `200 OK` on an error.
3. **Partial-Failure Contract:** `api-gateway` treats `mobility-service` and `context-service` as degradable dependencies, returning `status: PARTIAL` with structured `warnings[]` rather than crashing the whole trip plan.
4. **Resilience4j Protection:** All outbound HTTP calls to external APIs and downstream microservices must use Resilience4j timeouts, retries, and circuit breakers.
5. **Correlation ID Propagation:** `api-gateway` generates (or forwards) `X-Correlation-ID` on every incoming request and propagates it to all downstream service calls and structured logs.
6. **Database-per-Service:** Only `itinerary-ai-service` accesses PostgreSQL (`itinerary_db`). `mobility-service` and `context-service` are stateless wrappers with in-memory Caffeine caches.
7. **No Unverified External Payloads:** Never invent or guess external API JSON fields; inspect and record live verified payloads in `docs/PROJECT_SPEC.md` before writing client mappers.
8. **Secrets & Security:** Load secrets exclusively from `.env` (gitignored, documented in `.env.example`). Use parameterized JPA queries only and strict CORS configuration.
9. **Strict Git Branching, PR & CI/CD Workflow:** **Never commit or merge directly to `main`.** Create a dedicated feature/milestone branch off `main` for every milestone or non-trivial feature (e.g., `feat/m1.1-api-spike`, `feat/m2.0-openapi-specs`, `chore/m1.0-git-workflow-ci`). Open a Pull Request into `main` and ensure GitHub Actions CI (`.github/workflows/ci.yml`) is green before merging.

## 3. Prompt & Milestone Logging
- **Session Resume:** At the start of every new session, read `docs/PROGRESS.md` and `docs/ARCHITECTURE.md` first to resume from the exact next unchecked milestone.
- **Session Handoff:** Before ending a milestone or clearing a session, update `docs/PROGRESS.md`, bump `Active Milestone ID` above when switching milestones, and run `scripts/export-prompt-log.py` to append the current session transcript into `docs/milestones/M<N>.md`.
- Follow `Template/documentation_rules.md` for all AI–developer interaction logs (`##CODE##` masking, verbatim prompts/outputs, chronological order, never overwrite).
- Maintain `docs/PROJECT_DOCUMENTATION.md` incrementally at each Check-In without fabricating future results.

### Mandatory End-of-Milestone Documentation & Prompt-Log Gate (M3.0a–M5.0b)

Before opening **any** Pull Request on a milestone or feature branch (`M3.0a`–`M5.0b`), the agent MUST complete and verify all four items on the same branch:

1. **Contract & Code 1:1 Sync (`specs/*.yaml` & `docs/ARCHITECTURE.md`):** Verify every new or changed endpoint, query parameter, DTO field, or external API in `services/` and `frontend/` is reflected 1:1 in `specs/*.yaml` and `docs/ARCHITECTURE.md` (Service Map, Mermaid diagram, and §3 contracts/test counts), and that `python3 scripts/validate_openapi.py` passes.
2. **Incremental `docs/PROJECT_DOCUMENTATION.md` Sync:** Update Section 2 / 2.1 if the architecture or APIs changed, append or update the milestone row in Section 3.1 (`Development Milestones`), and record concrete empirical observations in Sections 4–7 without fabricating unrun future work.
3. **Progress & Milestone ID Sync (`docs/PROGRESS.md` & `AGENTS.md`):** Check off completed items, update `Current Status`, and bump `Active Milestone ID` in `AGENTS.md` when advancing milestones.
4. **Verbatim Session Prompt-Log Export (`docs/milestones/M<N>.md`):** Run `python3 scripts/export-prompt-log.py --transcript <current-main-session-transcript_full.jsonl> --default-mid <MID>` (main-session transcript only — never subagent worker transcripts) and run `python3 -m unittest discover -s scripts -p "test_*.py" -v` to confirm zero unmasked backticks and 1:1 doc sync before `git push` / PR creation.
