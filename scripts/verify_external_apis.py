#!/usr/bin/env python3
"""Reusable live external API verification spike for TripPulse (stdlib only)."""

import argparse
import datetime
import json
import os
import ssl
import time
import urllib.error
import urllib.parse
import urllib.request

USER_AGENT = (
    "TripPulse-API-Spike/1.0 "
    "(Academic Mash-Up Engineering Project; https://github.com/sonthien22501/Mashup-Project)"
)

INTERESTING_HEADERS = (
    "content-type",
    "retry-after",
    "x-ratelimit-limit",
    "x-ratelimit-remaining",
    "x-ratelimit-reset",
)


def parse_transitous_stop(payload):
    if not isinstance(payload, list) or not payload:
        return None
    for item in payload:
        if isinstance(item, dict) and item.get("type") == "STOP":
            return {
                "id": item.get("id"),
                "name": item.get("name"),
                "lat": item.get("lat"),
                "lon": item.get("lon"),
                "tz": item.get("tz"),
            }
    return None


def parse_transitous_plan(payload):
    if not isinstance(payload, dict):
        return []
    summaries = []
    for itin in payload.get("itineraries") or []:
        parsed_legs = []
        for leg in itin.get("legs") or []:
            from_place = leg.get("from") or {}
            to_place = leg.get("to") or {}
            parsed_legs.append(
                {
                    "mode": leg.get("mode"),
                    "routeShortName": leg.get("routeShortName"),
                    "displayName": leg.get("displayName"),
                    "agencyName": leg.get("agencyName"),
                    "headsign": leg.get("headsign"),
                    "realTime": bool(leg.get("realTime", False)),
                    "cancelled": bool(leg.get("cancelled", False)),
                    "from_name": from_place.get("name"),
                    "to_name": to_place.get("name"),
                }
            )
        summaries.append(
            {
                "duration": itin.get("duration"),
                "startTime": itin.get("startTime"),
                "endTime": itin.get("endTime"),
                "transfers": itin.get("transfers"),
                "legs": parsed_legs,
            }
        )
    return summaries


def parse_db_station(payload):
    if not isinstance(payload, list) or not payload:
        return None
    top = payload[0]
    loc = top.get("location") or {}
    return {
        "id": top.get("id"),
        "name": top.get("name"),
        "lat": loc.get("latitude"),
        "lon": loc.get("longitude"),
    }


def parse_db_journeys(payload):
    if not isinstance(payload, dict):
        return []
    summaries = []
    for journey in payload.get("journeys") or []:
        legs = journey.get("legs") or []
        parsed_legs = []
        for leg in legs:
            line = leg.get("line") or {}
            parsed_legs.append(
                {
                    "departureDelay": leg.get("departureDelay"),
                    "departurePlatform": leg.get("departurePlatform"),
                    "line_name": line.get("name"),
                    "walking": bool(leg.get("walking", False)),
                }
            )
        summaries.append(
            {
                "legs_count": len(legs),
                "first_departure": legs[0].get("departure") if legs else None,
                "last_arrival": legs[-1].get("arrival") if legs else None,
                "legs": parsed_legs,
            }
        )
    return summaries


def parse_open_meteo_geo(payload):
    if not isinstance(payload, dict):
        return None
    results = payload.get("results") or []
    if not results:
        return None
    top = results[0]
    return {
        "name": top.get("name"),
        "latitude": top.get("latitude"),
        "longitude": top.get("longitude"),
        "admin1": top.get("admin1"),
        "country_code": top.get("country_code"),
        "timezone": top.get("timezone"),
    }


def parse_open_meteo_forecast(payload, limit=6):
    if not isinstance(payload, dict):
        return {"hourly_units": {}, "entries": []}
    hourly = payload.get("hourly") or {}
    times = hourly.get("time") or []
    temps = hourly.get("temperature_2m") or []
    precips = hourly.get("precipitation_probability") or []
    codes = hourly.get("weather_code") or []
    count = min(limit, len(times), len(temps), len(precips), len(codes))
    entries = [
        {
            "time": times[i],
            "temperature_2m": temps[i],
            "precipitation_probability": precips[i],
            "weather_code": codes[i],
        }
        for i in range(count)
    ]
    return {"hourly_units": payload.get("hourly_units") or {}, "entries": entries}


def parse_wiki_geosearch(payload):
    if not isinstance(payload, dict):
        return []
    geosearch = (payload.get("query") or {}).get("geosearch") or []
    return [
        {
            "pageid": item.get("pageid"),
            "title": item.get("title"),
            "lat": item.get("lat"),
            "lon": item.get("lon"),
            "dist": item.get("dist"),
        }
        for item in geosearch
    ]


def parse_wiki_extracts(payload):
    if not isinstance(payload, dict):
        return []
    pages = (payload.get("query") or {}).get("pages") or {}
    return [
        {
            "pageid": page.get("pageid"),
            "title": page.get("title"),
            "extract": page.get("extract"),
            "fullurl": page.get("fullurl"),
        }
        for page in pages.values()
        if isinstance(page, dict)
    ]


def parse_overpass_pois(payload):
    if not isinstance(payload, dict):
        return []
    pois = []
    for elem in payload.get("elements") or []:
        tags = elem.get("tags") or {}
        center = elem.get("center") or {}
        lat = elem.get("lat") if elem.get("lat") is not None else center.get("lat")
        lon = elem.get("lon") if elem.get("lon") is not None else center.get("lon")
        pois.append(
            {
                "type": elem.get("type"),
                "id": elem.get("id"),
                "name": tags.get("name"),
                "tourism": tags.get("tourism"),
                "lat": lat,
                "lon": lon,
            }
        )
    return pois


def check_llm_env(env=None):
    source = os.environ if env is None else env
    has_key = bool(source.get("LLM_API_KEY", "").strip())
    base_url = source.get("LLM_BASE_URL", "").strip()
    if not has_key or not base_url:
        return {
            "status": "SKIPPED",
            "reason": "LLM_API_KEY or LLM_BASE_URL not configured",
        }
    return {"status": "CONFIGURED", "base_url": base_url.rstrip("/")}


def _extract_headers(headers):
    if not headers:
        return {}
    return {
        k.lower(): v
        for k, v in headers.items()
        if k.lower() in INTERESTING_HEADERS
    }


def _build_ssl_context():
    if not os.environ.get("SSL_CERT_FILE") and os.path.exists("/etc/ssl/cert.pem"):
        return ssl.create_default_context(cafile="/etc/ssl/cert.pem")
    return ssl.create_default_context()


def http_json_request(url, method="GET", data=None, headers=None, timeout=20):
    req_headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    if headers:
        req_headers.update(headers)
    body_bytes = data.encode("utf-8") if isinstance(data, str) else data
    req = urllib.request.Request(url, data=body_bytes, headers=req_headers, method=method)
    ssl_ctx = _build_ssl_context()

    start = time.monotonic()
    status = None
    resp_headers = {}
    raw_text = ""
    error = None

    try:
        with urllib.request.urlopen(req, timeout=timeout, context=ssl_ctx) as resp:
            status = resp.status
            resp_headers = _extract_headers(resp.headers)
            raw_text = resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as exc:
        status = exc.code
        resp_headers = _extract_headers(exc.headers)
        raw_text = exc.read().decode("utf-8", errors="replace") if exc.fp else ""
        error = f"HTTP {exc.code}: {exc.reason}"
    except (urllib.error.URLError, TimeoutError, OSError) as exc:
        error = str(exc)

    elapsed_ms = round((time.monotonic() - start) * 1000, 1)
    parsed_body = None
    if raw_text:
        try:
            parsed_body = json.loads(raw_text)
        except json.JSONDecodeError as exc:
            error = error or f"Invalid JSON: {exc}"
            parsed_body = raw_text[:500]

    return {
        "url": url,
        "status": status,
        "elapsed_ms": elapsed_ms,
        "headers_subset": resp_headers,
        "body": parsed_body,
        "error": error,
    }


def http_json_with_retry(url, method="GET", data=None, headers=None, timeout=20, retry_delay=3):
    res = http_json_request(url, method=method, data=data, headers=headers, timeout=timeout)
    should_retry = res["status"] is None or res["status"] == 429 or (res["status"] >= 500)
    if should_retry:
        time.sleep(retry_delay)
        retry_res = http_json_request(url, method=method, data=data, headers=headers, timeout=timeout)
        retry_res["retried_after_error"] = res.get("error") or f"HTTP {res['status']}"
        return retry_res
    return res


def run_probes(origin, destination, date_str, departure_time, timeout, check_legacy_db=False):
    results = {}

    # 1. Transitous / MOTIS (DELFI) Geocode
    for key, query in [("transitous_geocode_origin", origin), ("transitous_geocode_destination", destination)]:
        qs = urllib.parse.urlencode({"text": query, "type": "STOP"})
        results[key] = http_json_with_retry(
            f"https://api.transitous.org/api/v1/geocode?{qs}", timeout=timeout
        )

    origin_stop = parse_transitous_stop(results["transitous_geocode_origin"].get("body"))
    dest_stop = parse_transitous_stop(results["transitous_geocode_destination"].get("body"))

    # 2. Transitous / MOTIS (DELFI) Plan (outbound & return)
    if origin_stop and dest_stop and origin_stop["id"] and dest_stop["id"]:
        out_qs = urllib.parse.urlencode(
            {
                "fromPlace": origin_stop["id"],
                "toPlace": dest_stop["id"],
                "time": f"{date_str}T08:00:00Z",
                "numItineraries": 2,
            }
        )
        results["transitous_plan_outbound"] = http_json_with_retry(
            f"https://api.transitous.org/api/v1/plan?{out_qs}", timeout=timeout
        )
        ret_qs = urllib.parse.urlencode(
            {
                "fromPlace": dest_stop["id"],
                "toPlace": origin_stop["id"],
                "time": f"{date_str}T16:00:00Z",
                "numItineraries": 2,
            }
        )
        results["transitous_plan_return"] = http_json_with_retry(
            f"https://api.transitous.org/api/v1/plan?{ret_qs}", timeout=timeout
        )
    else:
        results["transitous_plan_outbound"] = {"status": None, "elapsed_ms": 0, "error": "Skipped: missing stop IDs"}
        results["transitous_plan_return"] = {"status": None, "elapsed_ms": 0, "error": "Skipped: missing stop IDs"}

    # Optional Legacy DB Transport check (known NXDOMAIN as of M1.1)
    if check_legacy_db:
        for key, query in [("db_locations_origin", origin), ("db_locations_destination", destination)]:
            qs = urllib.parse.urlencode(
                {"query": query, "results": 3, "stops": "true", "addresses": "false", "poi": "false"}
            )
            results[key] = http_json_request(
                f"https://v6.db.transport.rest/locations?{qs}", timeout=timeout
            )

    # 3. Open-Meteo Geocoding
    om_geo_qs = urllib.parse.urlencode(
        {"name": destination, "count": 3, "language": "de", "format": "json"}
    )
    results["open_meteo_geocoding"] = http_json_request(
        f"https://geocoding-api.open-meteo.com/v1/search?{om_geo_qs}", timeout=timeout
    )
    om_loc = parse_open_meteo_geo(results["open_meteo_geocoding"].get("body"))
    lat = om_loc["latitude"] if om_loc else (dest_stop["lat"] if dest_stop else 51.906)
    lon = om_loc["longitude"] if om_loc else (dest_stop["lon"] if dest_stop else 10.429)

    # 4. Open-Meteo Forecast
    om_fc_qs = urllib.parse.urlencode(
        {
            "latitude": lat,
            "longitude": lon,
            "hourly": "temperature_2m,precipitation_probability,weather_code",
            "timezone": "Europe/Berlin",
            "forecast_days": 2,
        }
    )
    results["open_meteo_forecast"] = http_json_request(
        f"https://api.open-meteo.com/v1/forecast?{om_fc_qs}", timeout=timeout
    )

    # 5. Wikipedia GeoSearch & Extracts
    wiki_geo_qs = urllib.parse.urlencode(
        {
            "action": "query",
            "list": "geosearch",
            "gscoord": f"{lat}|{lon}",
            "gsradius": 3000,
            "gslimit": 10,
            "format": "json",
        }
    )
    results["wiki_geosearch"] = http_json_request(
        f"https://de.wikipedia.org/w/api.php?{wiki_geo_qs}", timeout=timeout
    )
    wiki_hits = parse_wiki_geosearch(results["wiki_geosearch"].get("body"))
    top_ids = "|".join(str(item["pageid"]) for item in wiki_hits[:3] if item.get("pageid"))
    if top_ids:
        wiki_ext_qs = urllib.parse.urlencode(
            {
                "action": "query",
                "prop": "extracts|coordinates|info",
                "exintro": 1,
                "explaintext": 1,
                "exsentences": 2,
                "inprop": "url",
                "pageids": top_ids,
                "format": "json",
            }
        )
        results["wiki_extracts"] = http_json_request(
            f"https://de.wikipedia.org/w/api.php?{wiki_ext_qs}", timeout=timeout
        )
    else:
        results["wiki_extracts"] = {"status": None, "elapsed_ms": 0, "error": "Skipped: no geosearch pageids"}

    # 6. OSM Overpass
    overpass_query = (
        f"[out:json][timeout:15];("
        f'node["tourism"~"attraction|museum|viewpoint|gallery"](around:2000,{lat},{lon});'
        f'way["tourism"~"attraction|museum|viewpoint|gallery"](around:2000,{lat},{lon});'
        f");out center 10;"
    )
    results["overpass_pois"] = http_json_with_retry(
        "https://overpass-api.de/api/interpreter",
        method="POST",
        data=urllib.parse.urlencode({"data": overpass_query}),
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        timeout=timeout,
    )

    # 7. LLM check
    llm_cfg = check_llm_env()
    if llm_cfg["status"] == "CONFIGURED":
        api_key = os.environ["LLM_API_KEY"].strip()
        results["llm_probe"] = http_json_request(
            f"{llm_cfg['base_url']}/models",
            headers={"Authorization": f"Bearer {api_key}"},
            timeout=timeout,
        )
    else:
        results["llm_probe"] = {
            "status": "SKIPPED",
            "elapsed_ms": 0,
            "error": llm_cfg["reason"],
        }

    return results


def print_summary(results):
    print(f"{'Probe':<26} {'Status':<10} {'Latency(ms)':<12} {'Note'}")
    print("-" * 78)
    for name, res in results.items():
        status = str(res.get("status") or "ERR")
        latency = str(res.get("elapsed_ms", 0))
        note = res.get("error") or "OK"
        if res.get("retried_after_error") and not res.get("error"):
            note = f"OK (retried after: {res['retried_after_error']})"
        print(f"{name:<26} {status:<10} {latency:<12} {note}")


def main():
    tomorrow = (datetime.date.today() + datetime.timedelta(days=1)).isoformat()
    parser = argparse.ArgumentParser(description="TripPulse live external API verification spike")
    parser.add_argument("--origin", default="Hildesheim Hbf")
    parser.add_argument("--destination", default="Goslar")
    parser.add_argument("--date", default=tomorrow)
    parser.add_argument("--departure-time", default="09:00")
    parser.add_argument("--save-raw", default="")
    parser.add_argument("--timeout", type=int, default=20)
    parser.add_argument("--check-legacy-db", action="store_true", help="Also probe deprecated v6.db.transport.rest")
    args = parser.parse_args()

    results = run_probes(
        args.origin,
        args.destination,
        args.date,
        args.departure_time,
        args.timeout,
        check_legacy_db=args.check_legacy_db,
    )
    print_summary(results)

    if args.save_raw:
        with open(args.save_raw, "w", encoding="utf-8") as fh:
            json.dump(results, fh, indent=2, ensure_ascii=False)
        print(f"\nSaved raw responses to {args.save_raw}")


if __name__ == "__main__":
    main()
