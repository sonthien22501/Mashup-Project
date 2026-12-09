#!/usr/bin/env bash
set -euo pipefail

DRY_RUN=false
DATE=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run)
      DRY_RUN=true
      shift
      ;;
    --date)
      if [[ $# -lt 2 ]]; then
        echo "Error: --date requires YYYY-MM-DD" >&2
        exit 2
      fi
      DATE="$2"
      shift 2
      ;;
    -h|--help)
      echo "Usage: $0 [--dry-run] [--date YYYY-MM-DD]"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 2
      ;;
  esac
done

if [[ -z "${DATE}" ]]; then
  DATE="$(python3 -c 'import datetime; print((datetime.date.today() + datetime.timedelta(days=1)).isoformat())')"
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
UA="TripPulse-API-Spike/1.0 (Academic Mash-Up Engineering Project; https://github.com/sonthien22501/Mashup-Project)"

TRANSITOUS_URL="https://api.transitous.org/api/v1/plan?fromPlace=de-DELFI_de:03254:9922&toPlace=de-DELFI_de:03153:5982&time=${DATE}T08:00:00Z&numItineraries=1"
OM_GEO_URL="https://geocoding-api.open-meteo.com/v1/search?name=Goslar&count=1&language=de&format=json"
OM_FC_URL="https://api.open-meteo.com/v1/forecast?latitude=51.90425&longitude=10.42766&hourly=temperature_2m,precipitation_probability,weather_code&timezone=Europe/Berlin&forecast_days=1"
WIKI_GEO_URL="https://de.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=51.90425%7C10.42766&gsradius=3000&gslimit=3&format=json"

echo "=== TripPulse Check-In I Live API Demo (Date: ${DATE}) ==="
echo ""

echo "[1/4] Transit: api.transitous.org (Hildesheim Hbf -> Goslar)"
echo "      Note: legacy v6.db.transport.rest returned DNS NXDOMAIN (migrated via ADR-08)"
if [[ "${DRY_RUN}" == true ]]; then
  echo "DRY-RUN: curl -fsS \"${TRANSITOUS_URL}\""
else
  curl -fsS "${TRANSITOUS_URL}" | python3 -c '
import json, sys
data = json.load(sys.stdin)
itins = data.get("itineraries") or []
if not itins:
    print("  No itineraries returned.")
    sys.exit(0)
it = itins[0]
dur_min = round((it.get("duration") or 0) / 60)
transfers = it.get("transfers")
start_t = it.get("startTime")
end_t = it.get("endTime")
print(f"  Duration: {dur_min} min | Transfers: {transfers} | UTC: {start_t} -> {end_t}")
for leg in it.get("legs") or []:
    name = leg.get("displayName") or leg.get("mode")
    agency = leg.get("agencyName") or "n/a"
    orig = (leg.get("from") or {}).get("name")
    dest = (leg.get("to") or {}).get("name")
    print(f"  Leg: {name} ({agency}) | {orig} -> {dest}")
'
fi
echo ""

echo "[2/4] Weather: geocoding-api.open-meteo.com + api.open-meteo.com (Goslar hourly forecast)"
if [[ "${DRY_RUN}" == true ]]; then
  echo "DRY-RUN: curl -fsS \"${OM_GEO_URL}\""
  echo "DRY-RUN: curl -fsS \"${OM_FC_URL}\""
else
  curl -fsS "${OM_GEO_URL}" | python3 -c '
import json, sys
res = (json.load(sys.stdin).get("results") or [{}])[0]
name = res.get("name")
admin1 = res.get("admin1")
lat = res.get("latitude")
lon = res.get("longitude")
print(f"  Geocode: {name} ({admin1}) -> lat={lat}, lon={lon}")
'
  curl -fsS "${OM_FC_URL}" | python3 -c '
import json, sys
hourly = json.load(sys.stdin).get("hourly") or {}
times = hourly.get("time") or []
temps = hourly.get("temperature_2m") or []
precip = hourly.get("precipitation_probability") or []
codes = hourly.get("weather_code") or []
for idx, t in enumerate(times):
    if t.endswith(("T09:00", "T12:00", "T15:00")):
        print(f"  {t} (Europe/Berlin): {temps[idx]} C | rain {precip[idx]}% | code {codes[idx]}")
'
fi
echo ""

echo "[3/4] POIs & Quirk: de.wikipedia.org (403 Forbidden without descriptive User-Agent vs 200 OK with User-Agent)"
if [[ "${DRY_RUN}" == true ]]; then
  echo "DRY-RUN: curl -s -o /dev/null -w \"%{http_code}\" -A \"Python-urllib/3.12\" \"${WIKI_GEO_URL}\"  # -> 403"
  echo "DRY-RUN: curl -fsS -A \"${UA}\" \"${WIKI_GEO_URL}\"  # -> 200 OK"
else
  code_bad="$(curl -s -o /dev/null -w "%{http_code}" -A "Python-urllib/3.12" "${WIKI_GEO_URL}")"
  echo "  Without descriptive User-Agent (Python-urllib/3.12): HTTP ${code_bad}"
  wiki_resp="$(curl -sS -w "\n%{http_code}" -A "${UA}" "${WIKI_GEO_URL}")"
  code_ok="$(printf '%s\n' "${wiki_resp}" | tail -n 1)"
  wiki_body="$(printf '%s\n' "${wiki_resp}" | sed '$d')"
  echo "  With descriptive User-Agent (TripPulse-API-Spike/1.0): HTTP ${code_ok}"
  printf '%s' "${wiki_body}" | python3 -c '
import json, sys
data = json.load(sys.stdin)
hits = ((data.get("query") or {}).get("geosearch") or [])[:3]
if not hits:
    err = (data.get("error") or {}).get("code") or "no geosearch results"
    print(f"  Note: Wikipedia returned 200 OK with empty/error body ({err})")
for h in hits:
    title = h.get("title")
    dist = h.get("dist")
    pid = h.get("pageid")
    print(f"  POI: {title} ({dist} m, pageid={pid})")
'
fi
echo ""

echo "[4/4] Unified Spike Runner: python3 scripts/verify_external_apis.py --date ${DATE}"
if [[ "${DRY_RUN}" == true ]]; then
  echo "DRY-RUN: python3 \"${REPO_ROOT}/scripts/verify_external_apis.py\" --date \"${DATE}\""
else
  python3 "${REPO_ROOT}/scripts/verify_external_apis.py" --date "${DATE}"
fi
