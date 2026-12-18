#!/usr/bin/env python3
"""Contract-First OpenAPI 3.0.3 validator for TripPulse microservices.

Uses PyYAML when installed (e.g., CI) and falls back to macOS/system Ruby's
stdlib YAML-to-JSON bridge so local validation works with zero extra Python deps.
"""

from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path
from typing import Any

EXPECTED_SPECS = (
    "api-gateway.yaml",
    "mobility-service.yaml",
    "context-service.yaml",
    "itinerary-ai-service.yaml",
)
HTTP_METHODS = ("get", "post", "put", "patch", "delete")
REQUIRED_ERROR_FIELDS = {"code", "message", "details", "timestamp", "correlationId"}
REQUIRED_SERVICE_STATUS = {"COMPLETE", "PARTIAL"}
REQUIRED_WARNING_FIELDS = {"service", "code", "message", "fallbackUsed"}

_RUBY_YAML_BRIDGE = (
    "require 'yaml'; require 'json'; require 'date'; require 'time'; "
    "data = YAML.safe_load(File.read(ARGV[0]), permitted_classes: [Date, Time], aliases: true); "
    "puts JSON.generate(data)"
)


def load_yaml_file(path: str | Path) -> dict[str, Any]:
    """Load a YAML file into a dict using PyYAML or a Ruby YAML-to-JSON bridge."""
    file_path = Path(path)
    if not file_path.is_file():
        raise FileNotFoundError(f"Spec file not found: {file_path}")

    try:
        import yaml  # type: ignore[import-not-found]

        with file_path.open("r", encoding="utf-8") as handle:
            data = yaml.safe_load(handle)
    except ImportError:
        proc = subprocess.run(
            ["ruby", "-e", _RUBY_YAML_BRIDGE, str(file_path)],
            capture_output=True,
            text=True,
            check=False,
        )
        if proc.returncode != 0:
            raise ValueError(f"YAML parse error in {file_path}: {proc.stderr.strip()}")
        data = json.loads(proc.stdout)

    if not isinstance(data, dict):
        raise ValueError(f"Root OpenAPI document must be a mapping: {file_path}")
    return data


def resolve_ref(doc: dict[str, Any], ref: str) -> Any:
    """Resolve a local JSON Pointer '#/...'; raise ValueError if missing or invalid."""
    if not isinstance(ref, str) or not ref.startswith("#/"):
        raise ValueError(f"Unsupported or invalid $ref: {ref!r}")

    current: Any = doc
    for raw_part in ref[2:].split("/"):
        part = raw_part.replace("~1", "/").replace("~0", "~")
        if isinstance(current, dict) and part in current:
            current = current[part]
        elif isinstance(current, list) and part.isdigit() and int(part) < len(current):
            current = current[int(part)]
        else:
            raise ValueError(f"Unresolved $ref pointer: {ref}")
    return current


def _collect_refs(node: Any, refs: list[str]) -> None:
    if isinstance(node, dict):
        if "$ref" in node and isinstance(node["$ref"], str):
            refs.append(node["$ref"])
        for value in node.values():
            _collect_refs(value, refs)
    elif isinstance(node, list):
        for item in node:
            _collect_refs(item, refs)


def _resolve_response_obj(doc: dict[str, Any], response_obj: Any) -> dict[str, Any] | None:
    if not isinstance(response_obj, dict):
        return None
    if "$ref" in response_obj:
        response_obj = resolve_ref(doc, response_obj["$ref"])
    return response_obj if isinstance(response_obj, dict) else None


def _response_schema_ref(doc: dict[str, Any], response_obj: Any) -> str | None:
    resolved = _resolve_response_obj(doc, response_obj)
    if resolved is None:
        return None
    content = resolved.get("content", {})
    app_json = content.get("application/json", {}) if isinstance(content, dict) else {}
    schema = app_json.get("schema", {}) if isinstance(app_json, dict) else {}
    return schema.get("$ref") if isinstance(schema, dict) else None


def _has_correlation_id_param(doc: dict[str, Any], path_item: dict[str, Any], op: dict[str, Any]) -> bool:
    combined = []
    if isinstance(path_item.get("parameters"), list):
        combined.extend(path_item["parameters"])
    if isinstance(op.get("parameters"), list):
        combined.extend(op["parameters"])

    for param in combined:
        if not isinstance(param, dict):
            continue
        if param.get("$ref") == "#/components/parameters/CorrelationIdHeader":
            return True
        resolved = param
        if "$ref" in param:
            try:
                resolved = resolve_ref(doc, param["$ref"])
            except ValueError:
                continue
        if (
            isinstance(resolved, dict)
            and resolved.get("in") == "header"
            and resolved.get("name") == "X-Correlation-ID"
        ):
            return True
    return False


def validate_spec(path: str | Path) -> list[str]:
    """Validate an OpenAPI 3.0.3 spec file and return a list of error strings."""
    errors: list[str] = []
    try:
        doc = load_yaml_file(path)
    except (FileNotFoundError, ValueError, json.JSONDecodeError) as exc:
        return [str(exc)]

    if doc.get("openapi") != "3.0.3":
        errors.append(f"openapi must be '3.0.3', got {doc.get('openapi')!r}")

    info = doc.get("info")
    if not isinstance(info, dict) or not info.get("title") or not info.get("version"):
        errors.append("info.title and info.version are required")

    servers = doc.get("servers")
    if not isinstance(servers, list) or not servers:
        errors.append("servers must be a non-empty list")

    paths = doc.get("paths")
    if not isinstance(paths, dict) or not paths:
        errors.append("paths must be a non-empty mapping")
        paths = {}

    components = doc.get("components")
    schemas = components.get("schemas") if isinstance(components, dict) else None
    if not isinstance(schemas, dict) or not schemas:
        errors.append("components.schemas must be a non-empty mapping")
        schemas = {}

    refs: list[str] = []
    _collect_refs(doc, refs)
    for ref in refs:
        try:
            resolve_ref(doc, ref)
        except ValueError as exc:
            errors.append(str(exc))

    error_schema = schemas.get("ErrorResponse")
    if not isinstance(error_schema, dict):
        errors.append("components.schemas.ErrorResponse is required")
    else:
        req = set(error_schema.get("required") or [])
        props = set((error_schema.get("properties") or {}).keys())
        missing = REQUIRED_ERROR_FIELDS - req | (REQUIRED_ERROR_FIELDS - props)
        if missing:
            errors.append(f"ErrorResponse missing required fields/properties: {sorted(missing)}")

    status_schema = schemas.get("ServiceStatus")
    if not isinstance(status_schema, dict) or set(status_schema.get("enum") or []) != REQUIRED_SERVICE_STATUS:
        errors.append("components.schemas.ServiceStatus must have enum ['COMPLETE', 'PARTIAL']")

    warning_schema = schemas.get("ServiceWarning")
    if not isinstance(warning_schema, dict):
        errors.append("components.schemas.ServiceWarning is required")
    else:
        w_props = set((warning_schema.get("properties") or {}).keys())
        w_missing = REQUIRED_WARNING_FIELDS - w_props
        if w_missing:
            errors.append(f"ServiceWarning missing properties: {sorted(w_missing)}")

    params = components.get("parameters", {}) if isinstance(components, dict) else {}
    headers = components.get("headers", {}) if isinstance(components, dict) else {}
    has_corr_param = any(
        isinstance(p, dict) and p.get("in") == "header" and p.get("name") == "X-Correlation-ID"
        for p in (params.values() if isinstance(params, dict) else [])
    )
    has_corr_header = isinstance(headers, dict) and "CorrelationIdResponseHeader" in headers
    if not has_corr_param or not has_corr_header:
        errors.append("components must define X-Correlation-ID parameter and CorrelationIdResponseHeader")

    for path_key, path_item in paths.items():
        if not isinstance(path_key, str) or not path_key.startswith("/api/v1/"):
            errors.append(f"Path must start with '/api/v1/': {path_key!r}")
        if not isinstance(path_item, dict):
            continue
        for method in HTTP_METHODS:
            op = path_item.get(method)
            if op is None:
                continue
            if not isinstance(op, dict):
                errors.append(f"Operation {method.upper()} {path_key} must be a mapping")
                continue
            if not op.get("operationId") or not op.get("summary"):
                errors.append(f"Operation {method.upper()} {path_key} missing operationId or summary")

            if not _has_correlation_id_param(doc, path_item, op):
                errors.append(
                    f"Operation {method.upper()} {path_key} missing X-Correlation-ID request header parameter"
                )

            responses = op.get("responses")
            if not isinstance(responses, dict) or not responses:
                errors.append(f"Operation {method.upper()} {path_key} missing responses")
                continue

            status_codes = {str(code) for code in responses}
            if "400" not in status_codes:
                errors.append(f"Operation {method.upper()} {path_key} missing 400 response")
            if not any(code.startswith("5") for code in status_codes):
                errors.append(f"Operation {method.upper()} {path_key} missing 5xx error response")

            for code, resp in responses.items():
                code_str = str(code)
                try:
                    resolved_resp = _resolve_response_obj(doc, resp)
                except ValueError:
                    resolved_resp = None
                if resolved_resp is None:
                    errors.append(
                        f"Operation {method.upper()} {path_key} response {code_str} resolves to non-mapping"
                    )
                    continue
                ref = _response_schema_ref(doc, resolved_resp)
                if code_str in ("200", "201"):
                    resp_headers = resolved_resp.get("headers")
                    if not isinstance(resp_headers, dict) or "X-Correlation-ID" not in resp_headers:
                        errors.append(
                            f"Operation {method.upper()} {path_key} {code_str} missing X-Correlation-ID response header"
                        )
                    if ref == "#/components/schemas/ErrorResponse":
                        errors.append(f"Operation {method.upper()} {path_key} must not return ErrorResponse on {code_str}")
                if code_str.startswith(("4", "5")) and ref != "#/components/schemas/ErrorResponse":
                    errors.append(f"Operation {method.upper()} {path_key} {code_str} must reference ErrorResponse")

    return errors


def validate_all_specs(specs_dir: str | Path | None = None) -> dict[str, list[str]]:
    """Validate all 4 expected service OpenAPI specs in specs_dir."""
    base = Path(__file__).resolve().parent.parent / "specs" if specs_dir is None else Path(specs_dir)
    return {name: validate_spec(base / name) for name in EXPECTED_SPECS}


def main(argv: list[str] | None = None) -> int:
    args = argv if argv is not None else sys.argv[1:]
    if args:
        results = {arg: validate_spec(arg) for arg in args}
    else:
        results = validate_all_specs()

    has_errors = False
    for name, errs in results.items():
        if errs:
            has_errors = True
            print(f"FAIL {name}:")
            for err in errs:
                print(f"  - {err}")
        else:
            print(f"PASS {name}")
    return 1 if has_errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
