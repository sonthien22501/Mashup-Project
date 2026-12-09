import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import verify_external_apis as vea


class TestVerifyExternalApis(unittest.TestCase):
    def test_parse_db_station_valid_and_empty(self):
        payload = [
            {
                "type": "station",
                "id": "8000169",
                "name": "Hildesheim Hbf",
                "location": {"type": "location", "latitude": 52.160565, "longitude": 9.953244},
            }
        ]
        self.assertEqual(
            vea.parse_db_station(payload),
            {"id": "8000169", "name": "Hildesheim Hbf", "lat": 52.160565, "lon": 9.953244},
        )
        self.assertIsNone(vea.parse_db_station([]))
        self.assertIsNone(vea.parse_db_station(None))

    def test_parse_db_journeys_handles_nulls_and_walking(self):
        payload = {
            "journeys": [
                {
                    "type": "journey",
                    "legs": [
                        {
                            "departure": "2026-12-10T09:05:00+01:00",
                            "arrival": "2026-12-10T09:42:00+01:00",
                            "departureDelay": None,
                            "departurePlatform": None,
                            "walking": True,
                        },
                        {
                            "departure": "2026-12-10T09:45:00+01:00",
                            "arrival": "2026-12-10T10:15:00+01:00",
                            "departureDelay": 120,
                            "departurePlatform": "4",
                            "line": {"name": "RE 10"},
                        },
                    ],
                }
            ]
        }
        parsed = vea.parse_db_journeys(payload)
        self.assertEqual(len(parsed), 1)
        self.assertEqual(parsed[0]["legs_count"], 2)
        self.assertEqual(parsed[0]["first_departure"], "2026-12-10T09:05:00+01:00")
        self.assertEqual(parsed[0]["last_arrival"], "2026-12-10T10:15:00+01:00")
        self.assertIsNone(parsed[0]["legs"][0]["departureDelay"])
        self.assertIsNone(parsed[0]["legs"][0]["departurePlatform"])
        self.assertTrue(parsed[0]["legs"][0]["walking"])
        self.assertIsNone(parsed[0]["legs"][0]["line_name"])
        self.assertEqual(parsed[0]["legs"][1]["departureDelay"], 120)
        self.assertEqual(parsed[0]["legs"][1]["departurePlatform"], "4")
        self.assertEqual(parsed[0]["legs"][1]["line_name"], "RE 10")
        self.assertFalse(parsed[0]["legs"][1]["walking"])

    def test_parse_open_meteo_geo(self):
        payload = {
            "results": [
                {
                    "id": 2918840,
                    "name": "Goslar",
                    "latitude": 51.906,
                    "longitude": 10.429,
                    "admin1": "Niedersachsen",
                    "country_code": "DE",
                    "timezone": "Europe/Berlin",
                }
            ]
        }
        self.assertEqual(
            vea.parse_open_meteo_geo(payload),
            {
                "name": "Goslar",
                "latitude": 51.906,
                "longitude": 10.429,
                "admin1": "Niedersachsen",
                "country_code": "DE",
                "timezone": "Europe/Berlin",
            },
        )
        self.assertIsNone(vea.parse_open_meteo_geo({"results": []}))

    def test_parse_open_meteo_forecast(self):
        payload = {
            "hourly_units": {
                "time": "iso8601",
                "temperature_2m": "°C",
                "precipitation_probability": "%",
                "weather_code": "wmo code",
            },
            "hourly": {
                "time": ["2026-12-10T00:00", "2026-12-10T01:00", "2026-12-10T02:00"],
                "temperature_2m": [2.1, 1.8, 1.5],
                "precipitation_probability": [10, 20, 30],
                "weather_code": [3, 3, 61],
            },
        }
        parsed = vea.parse_open_meteo_forecast(payload, limit=2)
        self.assertEqual(parsed["hourly_units"]["temperature_2m"], "°C")
        self.assertEqual(
            parsed["entries"],
            [
                {
                    "time": "2026-12-10T00:00",
                    "temperature_2m": 2.1,
                    "precipitation_probability": 10,
                    "weather_code": 3,
                },
                {
                    "time": "2026-12-10T01:00",
                    "temperature_2m": 1.8,
                    "precipitation_probability": 20,
                    "weather_code": 3,
                },
            ],
        )

    def test_parse_wiki_geosearch_and_extracts(self):
        geo_payload = {
            "query": {
                "geosearch": [
                    {"pageid": 12345, "title": "Kaiserpfalz Goslar", "lat": 51.903, "lon": 10.426, "dist": 350.2}
                ]
            }
        }
        self.assertEqual(
            vea.parse_wiki_geosearch(geo_payload),
            [{"pageid": 12345, "title": "Kaiserpfalz Goslar", "lat": 51.903, "lon": 10.426, "dist": 350.2}],
        )

        extracts_payload = {
            "query": {
                "pages": {
                    "12345": {
                        "pageid": 12345,
                        "title": "Kaiserpfalz Goslar",
                        "extract": "Die Kaiserpfalz in Goslar ist ein Bauwerk.",
                        "fullurl": "https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar",
                    }
                }
            }
        }
        self.assertEqual(
            vea.parse_wiki_extracts(extracts_payload),
            [
                {
                    "pageid": 12345,
                    "title": "Kaiserpfalz Goslar",
                    "extract": "Die Kaiserpfalz in Goslar ist ein Bauwerk.",
                    "fullurl": "https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar",
                }
            ],
        )

    def test_parse_overpass_pois_node_and_way(self):
        payload = {
            "elements": [
                {
                    "type": "node",
                    "id": 101,
                    "lat": 51.905,
                    "lon": 10.428,
                    "tags": {"name": "Marktbrunnen", "tourism": "attraction"},
                },
                {
                    "type": "way",
                    "id": 202,
                    "center": {"lat": 51.903, "lon": 10.426},
                    "tags": {"tourism": "museum"},
                },
            ]
        }
        self.assertEqual(
            vea.parse_overpass_pois(payload),
            [
                {"type": "node", "id": 101, "name": "Marktbrunnen", "tourism": "attraction", "lat": 51.905, "lon": 10.428},
                {"type": "way", "id": 202, "name": None, "tourism": "museum", "lat": 51.903, "lon": 10.426},
            ],
        )

    def test_check_llm_env_skips_without_leaking(self):
        res_missing = vea.check_llm_env({})
        self.assertEqual(res_missing["status"], "SKIPPED")
        self.assertNotIn("secret", str(res_missing).lower())

        res_partial = vea.check_llm_env({"LLM_API_KEY": "sk-super-secret-123"})
        self.assertEqual(res_partial["status"], "SKIPPED")
        self.assertNotIn("sk-super-secret-123", str(res_partial))

        res_ready = vea.check_llm_env(
            {"LLM_API_KEY": "sk-super-secret-123", "LLM_BASE_URL": "https://api.example.com/v1"}
        )
        self.assertEqual(res_ready["status"], "CONFIGURED")
        self.assertNotIn("sk-super-secret-123", str(res_ready))


if __name__ == "__main__":
    unittest.main()
