"""Contract tests for TripPulse OpenAPI 3.0.3 microservice specifications."""

from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
SPECS_DIR = ROOT_DIR / "specs"
SCRIPTS_DIR = ROOT_DIR / "scripts"
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from validate_openapi import EXPECTED_SPECS, load_yaml_file, validate_spec  # noqa: E402


class OpenApiSpecsContractTest(unittest.TestCase):
    def test_all_four_spec_files_exist_and_validate_cleanly(self) -> None:
        for filename in EXPECTED_SPECS:
            spec_path = SPECS_DIR / filename
            with self.subTest(spec=filename):
                self.assertTrue(spec_path.is_file(), f"Missing spec: {spec_path}")
                errors = validate_spec(spec_path)
                self.assertEqual(errors, [], f"Validation errors in {filename}: {errors}")

    def test_dangling_ref_fails_validation(self) -> None:
        bad_yaml = """
openapi: "3.0.3"
info:
  title: Broken Spec
  version: "1.0.0"
servers:
  - url: http://localhost:8080
paths:
  /api/v1/broken:
    get:
      operationId: brokenOp
      summary: Broken endpoint
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                $ref: "#/components/schemas/DoesNotExist"
        "400":
          description: Bad Request
          content:
            application/json:
              schema:
                $ref: "#/components/schemas/ErrorResponse"
        "503":
          description: Unavailable
          content:
            application/json:
              schema:
                $ref: "#/components/schemas/ErrorResponse"
components:
  parameters:
    CorrelationIdHeader:
      name: X-Correlation-ID
      in: header
      required: false
      schema:
        type: string
  headers:
    CorrelationIdResponseHeader:
      schema:
        type: string
  schemas:
    ServiceStatus:
      type: string
      enum: [COMPLETE, PARTIAL]
    ServiceWarning:
      type: object
      properties:
        service: { type: string }
        code: { type: string }
        message: { type: string }
        fallbackUsed: { type: boolean }
    ErrorResponse:
      type: object
      required: [code, message, details, timestamp, correlationId]
      properties:
        code: { type: string }
        message: { type: string }
        details: { type: array, items: { type: string } }
        timestamp: { type: string, format: date-time }
        correlationId: { type: string }
"""
        with tempfile.NamedTemporaryFile("w", suffix=".yaml", delete=False) as tmp:
            tmp.write(bad_yaml)
            tmp_path = Path(tmp.name)
        try:
            errors = validate_spec(tmp_path)
            self.assertTrue(any("DoesNotExist" in err for err in errors), errors)
        finally:
            tmp_path.unlink(missing_ok=True)

    def test_error_envelope_and_correlation_and_partial_failure_parity(self) -> None:
        required_error_fields = {"code", "message", "details", "timestamp", "correlationId"}
        for filename in EXPECTED_SPECS:
            doc = load_yaml_file(SPECS_DIR / filename)
            schemas = doc["components"]["schemas"]
            with self.subTest(spec=filename):
                error_schema = schemas["ErrorResponse"]
                self.assertTrue(required_error_fields.issubset(set(error_schema["required"])))
                self.assertTrue(required_error_fields.issubset(set(error_schema["properties"].keys())))
                self.assertEqual(set(schemas["ServiceStatus"]["enum"]), {"COMPLETE", "PARTIAL"})
                self.assertTrue(
                    {"service", "code", "message", "fallbackUsed"}.issubset(
                        set(schemas["ServiceWarning"]["properties"].keys())
                    )
                )
                params = doc["components"]["parameters"]
                self.assertEqual(params["CorrelationIdHeader"]["name"], "X-Correlation-ID")
                self.assertIn("CorrelationIdResponseHeader", doc["components"]["headers"])

                for path_key, path_item in doc["paths"].items():
                    for method, op in path_item.items():
                        if method not in ("get", "post", "put", "patch", "delete"):
                            continue
                        responses = op["responses"]
                        self.assertIn("400", responses, f"{filename} {method} {path_key} missing 400")
                        self.assertTrue(
                            any(str(c) in ("502", "503", "504") for c in responses),
                            f"{filename} {method} {path_key} missing 5xx",
                        )
                        if "200" in responses:
                            schema = responses["200"].get("content", {}).get("application/json", {}).get("schema", {})
                            self.assertNotEqual(schema.get("$ref"), "#/components/schemas/ErrorResponse")

    def test_mobility_service_contract(self) -> None:
        doc = load_yaml_file(SPECS_DIR / "mobility-service.yaml")
        self.assertIn("/api/v1/mobility/stations", doc["paths"])
        self.assertIn("/api/v1/mobility/journeys", doc["paths"])
        schemas = doc["components"]["schemas"]
        self.assertEqual(
            schemas["TravelMode"]["enum"],
            ["WALK_TRANSIT", "BIKE_TRANSIT", "CAR_TRANSIT"],
        )
        journey_props = set(schemas["JourneyResponse"]["properties"].keys())
        self.assertTrue(
            {"destinationTimezone", "advisories", "outbound", "returnJourney", "status", "warnings"}.issubset(
                journey_props
            )
        )

    def test_context_service_contract(self) -> None:
        doc = load_yaml_file(SPECS_DIR / "context-service.yaml")
        self.assertIn("/api/v1/context/enrichment", doc["paths"])
        self.assertIn("/api/v1/context/spots/{pageId}", doc["paths"])
        schemas = doc["components"]["schemas"]
        self.assertEqual(
            schemas["PlaceCategory"]["enum"],
            ["MUSEUM", "SIGHT", "RESTAURANT", "CAFE"],
        )
        self.assertTrue({"WIKIPEDIA", "OVERPASS", "GEOAPIFY"}.issubset(set(schemas["PlaceSource"]["enum"])))

        place_schema = schemas["Place"]
        place_required = set(place_schema.get("required") or [])
        optional_fields = {"rating", "reviewCount", "priceLevel", "reviewSnippets", "cuisine", "openingHours"}
        self.assertTrue(optional_fields.isdisjoint(place_required))
        for field in ("rating", "reviewCount", "priceLevel", "cuisine", "openingHours"):
            self.assertTrue(place_schema["properties"][field].get("nullable", False), f"{field} must be nullable")

        weather_props = set(schemas["WeatherSummary"]["properties"].keys())
        self.assertTrue(
            {"timezone", "maxRainProbability", "indoorRecommended", "bikeRainAdvisory", "hourly"}.issubset(
                weather_props
            )
        )
        spot_props = set(schemas["SpotContextResponse"]["properties"].keys())
        self.assertTrue(
            {
                "pageId",
                "title",
                "wikiLang",
                "targetLang",
                "hasTargetLangArticle",
                "extract",
                "thumbnailUrl",
                "sourceUrl",
            }.issubset(spot_props)
        )

    def test_itinerary_ai_service_contract(self) -> None:
        doc = load_yaml_file(SPECS_DIR / "itinerary-ai-service.yaml")
        self.assertIn("/api/v1/itineraries/compose", doc["paths"])
        self.assertIn("201", doc["paths"]["/api/v1/itineraries/compose"]["post"]["responses"])
        self.assertIn("/api/v1/itineraries/{tripId}", doc["paths"])
        get_trip_resps = doc["paths"]["/api/v1/itineraries/{tripId}"]["get"]["responses"]
        self.assertIn("200", get_trip_resps)
        self.assertIn("404", get_trip_resps)
        self.assertIn("/api/v1/itineraries/spot-story", doc["paths"])
        self.assertIn("200", doc["paths"]["/api/v1/itineraries/spot-story"]["post"]["responses"])

        schemas = doc["components"]["schemas"]
        self.assertEqual(
            schemas["GenerationMode"]["enum"],
            ["LLM", "LLM_REPAIRED", "DETERMINISTIC_FALLBACK"],
        )
        story_props = set(schemas["SpotStoryResponse"]["properties"].keys())
        self.assertTrue(
            {
                "pageId",
                "wikiLang",
                "targetLang",
                "whyFamous",
                "historyHighlights",
                "visitorTip",
                "groundedSource",
                "fallbackUsed",
            }.issubset(story_props)
        )

    def test_api_gateway_contract(self) -> None:
        doc = load_yaml_file(SPECS_DIR / "api-gateway.yaml")
        self.assertIn("200", doc["paths"]["/api/v1/trips/plan"]["post"]["responses"])
        trip_resps = doc["paths"]["/api/v1/trips/{tripId}"]["get"]["responses"]
        self.assertIn("200", trip_resps)
        self.assertIn("404", trip_resps)
        self.assertIn("200", doc["paths"]["/api/v1/trips/stations"]["get"]["responses"])
        self.assertIn("200", doc["paths"]["/api/v1/trips/spots/{pageId}/story"]["get"]["responses"])

        schemas = doc["components"]["schemas"]
        req_props = set(schemas["TripPlanRequest"]["properties"].keys())
        self.assertTrue(
            {
                "origin",
                "destination",
                "date",
                "startTime",
                "endTime",
                "travelMode",
                "targetLang",
                "budgetEur",
                "interests",
            }.issubset(req_props)
        )
        resp_props = set(schemas["TripPlanResponse"]["properties"].keys())
        self.assertTrue(
            {
                "tripId",
                "status",
                "correlationId",
                "destinationTimezone",
                "countryCode",
                "travelMode",
                "targetLang",
                "transit",
                "weather",
                "places",
                "itinerary",
                "warnings",
            }.issubset(resp_props)
        )


if __name__ == "__main__":
    unittest.main()
