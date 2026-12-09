# TripPulse — Architecture Decision Records (ADR)

## ADR-01: 4 Bounded-Context Microservices
- **Context:** Course architecture requires true microservice separation across distinct domains without creating unmanageable infrastructure overhead.
- **Decision:** Split the backend into 4 bounded-context Spring Boot 3 services: `api-gateway`, `mobility-service`, `context-service`, and `itinerary-ai-service`.
- **Consequences / Alternative Rejected:** Maps 1:1 to orchestration, transit, environment, and AI/persistence so each service can fail or scale independently. Rejected 1 monolith (fails course microservice requirement) and 7+ nano-services (unnecessary distributed-monolith overhead).

## ADR-02: Contract-First OpenAPI 3.0 (`/api/v1/...`)
- **Context:** Multi-service + React development risks DTO drift and AI hallucinations when API shapes are defined ad-hoc in code.
- **Decision:** Author OpenAPI 3.0 specifications in `specs/*.yaml` before writing service controllers or frontend clients.
- **Consequences / Alternative Rejected:** Provides an authoritative schema contract for both humans and AI assistants. Rejected code-first development, which causes silent drift between services and the frontend.

## ADR-03: Synchronous REST + Parallel Fan-Out (`CompletableFuture` + `RestClient`)
- **Context:** Interactive day-trip planning requires an immediate request/response (~2–5 s) combining transit, weather, POIs, and AI composition.
- **Decision:** Use synchronous REST with parallel `CompletableFuture` fan-out in `api-gateway` to `mobility-service` and `context-service`.
- **Consequences / Alternative Rejected:** Cuts upstream latency roughly in half while keeping deployment and debugging simple. Rejected Kafka/RabbitMQ event buses as unnecessary infrastructure complexity for a synchronous query-and-compose UX.

## ADR-04: Minimal Statefulness & Database-per-Service
- **Context:** Only generated/saved itineraries require durable storage; transit, weather, and POI data are live external feeds.
- **Decision:** Only `itinerary-ai-service` owns a PostgreSQL 16 database (`itinerary_db` via Flyway). `mobility-service` and `context-service` use short-TTL in-memory Caffeine caches.
- **Consequences / Alternative Rejected:** Enforces Database-per-Service and keeps upstream wrappers stateless. Rejected a shared database across services (distributed-monolith anti-pattern).

## ADR-05: Provider-Agnostic OpenAI-Compatible LLM Client + Deterministic Fallback
- **Context:** Live university demos and Check-Ins cannot depend on a single proprietary LLM vendor or risk total failure on rate limits/timeouts.
- **Decision:** Use an OpenAI-compatible HTTP client configured via `.env` (`LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`) plus a 1-shot schema/rule repair loop and deterministic rule-based fallback planner.
- **Consequences / Alternative Rejected:** Switching between GWDG AcademicCloud, Gemini, OpenAI, or Offline Demo Mode is a 1-line `.env` change, and valid schedules are always returned. Rejected hardcoding a single proprietary SDK.

## ADR-06: Standardized Error Envelope & Partial-Failure Contract
- **Context:** External public APIs (`v6.db.transport.rest`, Overpass, Open-Meteo) can be slow or temporarily unavailable.
- **Decision:** Every service uses `@RestControllerAdvice` returning `{ code, message, details, timestamp, correlationId }` with accurate HTTP `4xx`/`5xx` status codes. `api-gateway` treats `mobility` and `context` as degradable, returning `status: PARTIAL` + `warnings[]`.
- **Consequences / Alternative Rejected:** Prevents cascading crashes and surfaces clear degraded-mode banners in the UI. Rejected always-200 error wrappers and unhandled downstream 500s.

## ADR-07: Automated Transcript-to-Markdown Prompt Logger
- **Context:** Course documentation rules require verbatim, chronological, `##CODE##`-masked prompt logs in `docs/milestones/M<N>.md` with real timestamps and Milestone IDs.
- **Decision:** Build `scripts/export-prompt-log.py` to parse session transcripts and append deduplicated entries automatically.
- **Consequences / Alternative Rejected:** Eliminates manual omissions, paraphrasing, and guessed timestamps. Rejected manual LLM self-logging each turn.

## ADR-08: Replace Unreachable `v6.db.transport.rest` with Transitous (MOTIS / DELFI) as Primary Transit API
- **Context:** During the M1.1 live API spike (`2026-12-09`), the public `v6.db.transport.rest` mirror failed DNS resolution (`NXDOMAIN`), blocking live German rail schedule verification.
- **Decision:** Adopt **Transitous** (`https://api.transitous.org`, MOTIS v1 backed by Germany's official open DELFI GTFS/NeTEx feed, zero API key) using `GET /api/v1/geocode` and `GET /api/v1/plan`, and externalize `MOBILITY_API_BASE_URL` in `.env`.
- **Consequences / Alternative Rejected:** Provides live DELFI German rail schedules (e.g., `erixx RE10` Hildesheim Hbf ↔ Goslar in ~91–145 ms) without API keys or paid DB Navigator credentials. Transitous returns UTC `Z` timestamps, requiring `Europe/Berlin` normalization in `mobility-service`, and not every DELFI feed includes track/platform numbers, so the UI treats platform as optional. Rejected mocking transit data permanently or relying on unreachable community mirrors.
