"""Contract tests for TripPulse OpenAPI 3.0.3 microservice specifications."""

from __future__ import annotations

import os
import sys
import tempfile
import unittest
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
SPECS_DIR = ROOT_DIR / "specs"
SCRIPTS_DIR = ROOT_DIR / "scripts"
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from validate_openapi import EXPECTED_SPECS, load_yaml_file, validate_all_specs, validate_spec  # noqa: E402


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

    def _validate_yaml_text(self, yaml_text: str) -> list[str]:
        with tempfile.NamedTemporaryFile("w", suffix=".yaml", delete=False) as tmp:
            tmp.write(yaml_text)
            tmp_path = Path(tmp.name)
        try:
            return validate_spec(tmp_path)
        finally:
            tmp_path.unlink(missing_ok=True)

    @staticmethod
    def _base_spec_yaml(
        *,
        include_corr_param: bool = True,
        include_corr_resp_header: bool = True,
        include_400: bool = True,
        include_5xx: bool = True,
        ok_schema_ref: str = "#/components/schemas/OkPayload",
        bad_response_ref: bool = False,
    ) -> str:
        params_block = (
            '      parameters:\n        - $ref: "#/components/parameters/CorrelationIdHeader"\n'
            if include_corr_param
            else ""
        )
        headers_block = (
            '          headers:\n            X-Correlation-ID:\n              $ref: "#/components/headers/CorrelationIdResponseHeader"\n'
            if include_corr_resp_header
            else ""
        )
        resp_400 = (
            '        "400":\n          description: Bad Request\n          content:\n            application/json:\n              schema:\n                $ref: "#/components/schemas/ErrorResponse"\n'
            if include_400
            else ""
        )
        resp_503 = (
            '        "503":\n          description: Unavailable\n          content:\n            application/json:\n              schema:\n                $ref: "#/components/schemas/ErrorResponse"\n'
            if include_5xx
            else ""
        )
        resp_404 = (
            '        "404":\n          $ref: "#/components/schemas/NonDictTarget"\n'
            if bad_response_ref
            else ""
        )
        return f"""
openapi: "3.0.3"
info:
  title: Test Spec
  version: "1.0.0"
servers:
  - url: http://localhost:8080
paths:
  /api/v1/test:
    get:
      operationId: getTest
      summary: Test endpoint
{params_block}      responses:
        "200":
          description: OK
{headers_block}          content:
            application/json:
              schema:
                $ref: "{ok_schema_ref}"
{resp_400}{resp_404}{resp_503}components:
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
    NonDictTarget: "not-a-dict"
    OkPayload:
      type: object
      properties:
        ok: {{ type: boolean }}
    ServiceStatus:
      type: string
      enum: [COMPLETE, PARTIAL]
    ServiceWarning:
      type: object
      properties:
        service: {{ type: string }}
        code: {{ type: string }}
        message: {{ type: string }}
        fallbackUsed: {{ type: boolean }}
    ErrorResponse:
      type: object
      required: [code, message, details, timestamp, correlationId]
      properties:
        code: {{ type: string }}
        message: {{ type: string }}
        details: {{ type: array, items: {{ type: string }} }}
        timestamp: {{ type: string, format: date-time }}
        correlationId: {{ type: string }}
"""

    def test_validator_rejects_missing_400_5xx_error_200_correlation_and_nondict_ref(self) -> None:
        cases = [
            ("missing_400", self._base_spec_yaml(include_400=False), "missing 400"),
            ("missing_5xx", self._base_spec_yaml(include_5xx=False), "missing 5xx"),
            (
                "200_error_response",
                self._base_spec_yaml(ok_schema_ref="#/components/schemas/ErrorResponse"),
                "must not return ErrorResponse on 200",
            ),
            (
                "missing_corr_param",
                self._base_spec_yaml(include_corr_param=False),
                "X-Correlation-ID",
            ),
            (
                "missing_corr_resp_header",
                self._base_spec_yaml(include_corr_resp_header=False),
                "X-Correlation-ID",
            ),
            (
                "non_dict_response_ref",
                self._base_spec_yaml(bad_response_ref=True),
                "non-mapping",
            ),
        ]
        for label, yaml_text, expected_substr in cases:
            with self.subTest(case=label):
                errors = self._validate_yaml_text(yaml_text)
                self.assertTrue(
                    any(expected_substr in err for err in errors),
                    f"{label} expected '{expected_substr}' in {errors}",
                )

    def test_validate_all_specs_works_from_tmp_cwd(self) -> None:
        prev_cwd = os.getcwd()
        try:
            os.chdir("/tmp")
            results = validate_all_specs()
            self.assertEqual(set(results.keys()), set(EXPECTED_SPECS))
            for name, errors in results.items():
                self.assertEqual(errors, [], f"Unexpected errors for {name} from /tmp: {errors}")
        finally:
            os.chdir(prev_cwd)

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
        self.assertIn("200", doc["paths"]["/api/v1/itineraries/compose"]["post"]["responses"])
        self.assertIn("/api/v1/itineraries/save", doc["paths"])
        self.assertIn("201", doc["paths"]["/api/v1/itineraries/save"]["post"]["responses"])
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
        transit_props = set(schemas["TransitSnapshot"]["properties"].keys())
        self.assertTrue(
            {"originStation", "destinationStation", "outbound", "returnJourney", "advisories"}.issubset(
                transit_props
            )
        )
        itinerary_resp_props = set(schemas["ItineraryResponse"]["properties"].keys())
        self.assertTrue(
            {
                "tripId",
                "origin",
                "destination",
                "date",
                "destinationTimezone",
                "countryCode",
                "travelMode",
                "targetLang",
                "budgetEur",
                "totalEstimatedCostEur",
                "generationMode",
                "weatherAdvisory",
                "bikeAdvisory",
                "transit",
                "weather",
                "places",
                "items",
                "status",
                "warnings",
                "createdAt",
            }.issubset(itinerary_resp_props)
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
        self.assertIn("/api/v1/trips/refine", doc["paths"])
        self.assertIn("200", doc["paths"]["/api/v1/trips/refine"]["post"]["responses"])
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
                "origin",
                "destination",
                "date",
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
                "createdAt",
            }.issubset(resp_props)
        )
        journey_summary_props = set(schemas["JourneySummary"]["properties"].keys())
        self.assertTrue(
            {"originStation", "destinationStation", "outbound", "returnJourney", "advisories"}.issubset(
                journey_summary_props
            )
        )
        self.assertIn("Journey", schemas)
        self.assertIn("legs", schemas["Journey"]["properties"])
        itinerary_summary_props = set(schemas["ItinerarySummary"]["properties"].keys())
        self.assertTrue({"weatherAdvisory", "bikeAdvisory"}.issubset(itinerary_summary_props))


if __name__ == "__main__":
    unittest.main()
