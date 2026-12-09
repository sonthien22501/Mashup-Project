# TripPulse — Architecture Cache

## 1. Service Map

| Component | Port | Tech | Bounded Context | DB / Cache | External APIs |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `frontend` | `5173`/`3000` | React 19, Vite, TS, Tailwind, Leaflet | Trip planner SPA & map | `localStorage` | OSM Map Tiles |
| `api-gateway` | `8080` | Spring Boot 3.4, Java 21 | BFF orchestrator, fan-out | Stateless | None |
| `mobility-service` | `8081` | Spring Boot 3.4, Java 21 | Stations & DELFI transit connections | Caffeine (10m) | Transitous / MOTIS (`api.transitous.org`) |
| `context-service` | `8082` | Spring Boot 3.4, Java 21 | Geocoding, weather, POIs | Caffeine (30m) | Open-Meteo, Wikipedia/Overpass |
| `itinerary-ai-service` | `8083` | Spring Boot 3.4, Java 21, JPA | LLM plan, validation, CRUD | PostgreSQL 16 | OpenAI-compatible LLM |

## 2. System Architecture Diagram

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
        DBAPI["Transitous / MOTIS (api.transitous.org)<br/>Type: External API (DELFI)<br/>Protocol: REST / HTTPS"]
        WeatherAPI["Open-Meteo Forecast & Geocoding API<br/>Type: External API<br/>Protocol: REST / HTTPS"]
        PoiAPI["Wikipedia GeoSearch / OSM Overpass<br/>Type: External API<br/>Protocol: REST / HTTPS"]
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

## 3. Planned OpenAPI Contracts & Error / Partial-Failure Contract
- **Specs:** `specs/api-gateway.yaml`, `specs/mobility-service.yaml`, `specs/context-service.yaml`, `specs/itinerary-ai-service.yaml`.
- **Error Envelope (`@RestControllerAdvice`):** `{ code, message, details, timestamp, correlationId }` with HTTP `400`, `404`, `502`, `503`, `504` (never HTTP `200` on error).
- **Partial Failure:** `api-gateway` marks `mobility-service` and `context-service` as degradable; on downstream timeout/503/circuit-open it returns `status: PARTIAL` and structured `warnings[]` while `itinerary-ai-service` falls back deterministically if the LLM fails.
