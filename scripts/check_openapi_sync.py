#!/usr/bin/env python3
"""
OpenAPI 3.0.3 Generator and Drift Gate for ProcureX.

Extracts all REST endpoints from Spring Boot @RestController sources under
apps/api/src/main/java, cross-checks all frontend apiFetch calls in
apps/web/src/api/*.ts, and either generates or strictly verifies docs/openapi.yaml.
"""

from __future__ import annotations

import argparse
import os
import re
import sys
import zlib
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Set, Tuple

CONTROLLER_GLOB = "**/controller/*Controller.java"
SPA_CONTROLLER = "SpaForwardController.java"

HTTP_MAPPING_RE = re.compile(
    r"@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)\s*"
    r"(?:\(([^)]*)\))?",
    re.MULTILINE,
)
CLASS_REQ_MAPPING_RE = re.compile(
    r"@RequestMapping\s*\(([^)]*)\)\s*(?:public\s+)?class\s+\w+",
    re.MULTILINE | re.DOTALL,
)
PUBLIC_METHOD_RE = re.compile(
    r"public\s+(?:[\w<>?,\s\[\]]+?)\s+(\w+)\s*\(([^)]*)\)",
    re.MULTILINE | re.DOTALL,
)
QUOTED_STR_RE = re.compile(r'"([^"]*)"')
PATH_PARAM_RE = re.compile(r"\{([^}]+)\}")

WEB_API_FETCH_RE = re.compile(
    r"apiFetch(?:<[^>]*>)?\s*\(\s*[`'\"](/api/v1/[^`'\"?$]+)(?:\?[^`'\"]*)?[`'\"]\s*(?:,\s*\{([^}]*)\})?",
    re.MULTILINE | re.DOTALL,
)
WEB_METHOD_RE = re.compile(r"method\s*:\s*['\"]([A-Z]+)['\"]")

MAPPING_TO_METHOD = {
    "GetMapping": "GET",
    "PostMapping": "POST",
    "PutMapping": "PUT",
    "DeleteMapping": "DELETE",
    "PatchMapping": "PATCH",
}


def normalize_path(path: str) -> str:
    """Normalizes path parameter names to {*} for comparison."""
    p = re.sub(r"//+", "/", path.strip())
    if len(p) > 1 and p.endswith("/"):
        p = p[:-1]
    return re.sub(r"\{[^}]+\}", "{*}", p)


def join_paths(prefix: str, suffix: str) -> str:
    if not prefix:
        p = suffix or "/"
    elif not suffix:
        p = prefix
    else:
        p = f"{prefix.rstrip('/')}/{suffix.lstrip('/')}"
    return re.sub(r"//+", "/", p)


def parse_annotation_paths(arg_str: str | None) -> List[str]:
    if not arg_str or not arg_str.strip():
        return [""]
    # Look specifically at value/path or default positional quoted strings, ignoring method/consumes/produces
    cleaned = re.sub(r"consumes\s*=\s*[^,)]+", "", arg_str)
    cleaned = re.sub(r"produces\s*=\s*[^,)]+", "", cleaned)
    cleaned = re.sub(r"method\s*=\s*(?:\{[^}]+\}|[^\s,)]+)", "", cleaned)
    strs = QUOTED_STR_RE.findall(cleaned)
    return strs if strs else [""]


def parse_request_methods(ann_name: str, arg_str: str | None) -> List[str]:
    if ann_name in MAPPING_TO_METHOD:
        return [MAPPING_TO_METHOD[ann_name]]
    if arg_str:
        found = re.findall(r"RequestMethod\.(GET|POST|PUT|DELETE|PATCH)", arg_str)
        if found:
            return found
    return ["GET"]


def extract_controller_endpoints(api_root: Path) -> Dict[Tuple[str, str], dict]:
    """Returns mapping of (METHOD, canonical_path) -> metadata from all REST controllers."""
    endpoints: Dict[Tuple[str, str], dict] = {}
    for java_file in sorted(api_root.glob(CONTROLLER_GLOB)):
        if java_file.name == SPA_CONTROLLER:
            continue
        content = java_file.read_text(encoding="utf-8")
        class_match = CLASS_REQ_MAPPING_RE.search(content)
        prefixes = parse_annotation_paths(class_match.group(1)) if class_match else [""]
        class_idx = content.find("class ")
        if class_idx == -1:
            continue
        body = content[class_idx:]

        module = java_file.parts[-3]  # e.g. com/procurex/<module>/controller/XController.java
        lines = body.splitlines()

        # Scan annotations immediately preceding each public method
        i = 0
        while i < len(lines):
            line = lines[i].strip()
            if line.startswith("@") and any(
                k in line
                for k in (
                    "@GetMapping",
                    "@PostMapping",
                    "@PutMapping",
                    "@DeleteMapping",
                    "@PatchMapping",
                    "@RequestMapping",
                )
            ):
                # Collect annotation block up to public method signature
                block_lines = [lines[i]]
                j = i + 1
                while j < len(lines) and "public " not in lines[j]:
                    block_lines.append(lines[j])
                    j += 1
                # Also grab method signature
                sig_lines = []
                k = j
                while k < len(lines) and "{" not in lines[k]:
                    sig_lines.append(lines[k])
                    k += 1
                if k < len(lines):
                    sig_lines.append(lines[k])
                ann_block = "\n".join(block_lines)
                sig_block = "\n".join(sig_lines)

                method_m = PUBLIC_METHOD_RE.search(sig_block)
                method_name = method_m.group(1) if method_m else "operation"
                params_str = method_m.group(2) if method_m else ""
                preauth_m = re.search(r'PreAuthorize\("([^"]+)"\)', ann_block)
                roles_note = preauth_m.group(1) if preauth_m else "Authenticated"
                if "/auth/login" in ann_block or "/auth/mfa/challenge" in ann_block or "/auth/forgot-password" in ann_block or "/auth/reset-password" in ann_block or "/vendors/invitations/verify" in ann_block or "/vendors/register" in ann_block or "/auth/invitations/accept" in ann_block:
                    roles_note = "Public / Token-Scoped"

                is_multipart = "MULTIPART_FORM_DATA" in ann_block or "MultipartFile" in params_str

                for m in HTTP_MAPPING_RE.finditer(ann_block):
                    ann_name, arg_str = m.group(1), m.group(2)
                    http_methods = parse_request_methods(ann_name, arg_str)
                    subpaths = parse_annotation_paths(arg_str)
                    for prefix in prefixes:
                        for sub in subpaths:
                            full_path = join_paths(prefix, sub)
                            if not full_path.startswith("/api/"):
                                continue
                            for hm in http_methods:
                                endpoints[(hm, full_path)] = {
                                    "module": module,
                                    "controller": java_file.name[:-5],
                                    "operation": method_name,
                                    "roles": roles_note,
                                    "multipart": is_multipart,
                                    "path_params": PATH_PARAM_RE.findall(full_path),
                                    "has_body": "@RequestBody" in params_str,
                                }
                i = max(k, i + 1)
            else:
                i += 1
    return endpoints


def extract_frontend_calls(web_api_dir: Path) -> List[Tuple[str, str, str]]:
    """Extracts (METHOD, normalized_path, source_file) from apps/web/src/api/*.ts."""
    calls: List[Tuple[str, str, str]] = []
    for ts_file in sorted(web_api_dir.glob("*.ts")):
        if ts_file.name.endswith(".test.ts") or ts_file.name == "client.ts":
            continue
        text = ts_file.read_text(encoding="utf-8")
        for m in WEB_API_FETCH_RE.finditer(text):
            raw_path = m.group(1)
            opts = m.group(2) or ""
            norm = re.sub(r"\$\{[^}]+\}", "{id}", raw_path)
            mm = WEB_METHOD_RE.search(opts)
            method = mm.group(1) if mm else "GET"
            calls.append((method, norm, ts_file.name))
    return calls


def parse_openapi_paths(openapi_path: Path) -> Set[Tuple[str, str]]:
    """Zero-dependency OpenAPI 3 YAML paths/methods parser."""
    if not openapi_path.exists():
        return set()
    lines = openapi_path.read_text(encoding="utf-8").splitlines()
    in_paths = False
    current_path = None
    pairs: Set[Tuple[str, str]] = set()
    for line in lines:
        if re.match(r"^paths:\s*$", line):
            in_paths = True
            continue
        if in_paths and re.match(r"^[a-zA-Z0-9_-]+:\s*$", line):
            break
        if not in_paths:
            continue
        m_path = re.match(r"^  (/[^:]+):\s*$", line)
        if m_path:
            current_path = m_path.group(1).strip()
            continue
        m_method = re.match(r"^    (get|post|put|delete|patch):\s*$", line)
        if m_method and current_path:
            pairs.add((m_method.group(1).upper(), current_path))
    return pairs


def render_openapi_yaml(endpoints: Dict[Tuple[str, str], dict]) -> str:
    """Renders OpenAPI 3.0.3 YAML cleanly covering every verified controller endpoint."""
    by_path: Dict[str, List[Tuple[str, dict]]] = defaultdict(list)
    for (method, path), meta in sorted(endpoints.items(), key=lambda item: (item[0][1], item[0][0])):
        by_path[path].append((method, meta))

    out: List[str] = [
        "openapi: 3.0.3",
        "info:",
        "  title: ProcureX Enterprise e-Procurement API",
        "  version: 1.0.0",
        "  description: |",
        "    Authoritative API contract for ProcureX B2B e-Procurement Platform.",
        "    Enforces 4 canonical roles: ADMINISTRATOR, REQUESTER, APPROVER, VENDOR_USER.",
        "    Cookie-based HttpOnly session authentication (px_session) with CSRF double-submit token (X-XSRF-TOKEN).",
        "    File uploads enforce magic-byte inspection, 10 MB limit (10485760 bytes), and fail-closed malware scanning.",
        "servers:",
        "  - url: /",
        "    description: Current deployment origin",
        "security:",
        "  - cookieAuth: []",
        "    csrfHeader: []",
        "paths:",
    ]

    for path, ops in sorted(by_path.items()):
        out.append(f"  {path}:")
        path_params = PATH_PARAM_RE.findall(path)
        for method, meta in ops:
            m_lower = method.lower()
            is_public = meta["roles"] == "Public / Token-Scoped"
            path_digest = zlib.crc32(path.encode("utf-8")) % 10000
            out.append(f"    {m_lower}:")
            out.append(f"      tags: [{meta['module']}]")
            out.append(f"      operationId: {meta['module']}_{meta['operation']}_{m_lower}_{path_digest}")
            out.append(f"      summary: {meta['controller']}.{meta['operation']} ({meta['roles']})")
            if is_public:
                out.append("      security: []")
            if path_params:
                out.append("      parameters:")
                for pp in path_params:
                    p_schema = "string" if pp == "token" else "string\n            format: uuid"
                    out.append(f"        - name: {pp}")
                    out.append("          in: path")
                    out.append("          required: true")
                    out.append("          schema:")
                    out.append(f"            type: {p_schema}")
            if meta["has_body"] and method in ("POST", "PUT", "PATCH"):
                out.extend([
                    "      requestBody:",
                    "        required: true",
                    "        content:",
                    "          application/json:",
                    "            schema:",
                    "              type: object",
                ])
            elif meta["multipart"]:
                out.extend([
                    "      requestBody:",
                    "        required: true",
                    "        content:",
                    "          multipart/form-data:",
                    "            schema:",
                    "              type: object",
                    "              properties:",
                    "                file:",
                    "                  type: string",
                    "                  format: binary",
                    "                  maxLength: 10485760",
                ])
            out.extend([
                "      responses:",
                "        '200':",
                "          description: Operation succeeded",
                "        '400':",
                "          description: Validation or business rule failure",
                "          content:",
                "            application/json:",
                "              schema:",
                "                $ref: '#/components/schemas/ApiErrorResponse'",
                "        '401':",
                "          description: Authentication required",
                "          content:",
                "            application/json:",
                "              schema:",
                "                $ref: '#/components/schemas/ApiErrorResponse'",
                "        '403':",
                "          description: Insufficient role or tenant authorization",
                "          content:",
                "            application/json:",
                "              schema:",
                "                $ref: '#/components/schemas/ApiErrorResponse'",
            ])

    out.extend([
        "components:",
        "  securitySchemes:",
        "    cookieAuth:",
        "      type: apiKey",
        "      in: cookie",
        "      name: px_session",
        "    csrfHeader:",
        "      type: apiKey",
        "      in: header",
        "      name: X-XSRF-TOKEN",
        "  schemas:",
        "    Role:",
        "      type: string",
        "      enum: [ADMINISTRATOR, REQUESTER, APPROVER, VENDOR_USER]",
        "    DocumentStatus:",
        "      type: string",
        "      enum: [PENDING_SCAN, ACTIVE, QUARANTINED, INFECTED, DELETED]",
        "    RequisitionStatus:",
        "      type: string",
        "      enum: [DRAFT, SUBMITTED, UNDER_APPROVAL, APPROVED, REJECTED, RETURNED_FOR_CORRECTION, CANCELLED]",
        "    RfqStatus:",
        "      type: string",
        "      enum: [DRAFT, SCHEDULED, OPEN, CLOSED, CANCELLED, EVALUATING, AWARDED, NO_AWARD]",
        "    QuotationStatus:",
        "      type: string",
        "      enum: [DRAFT, SUBMITTED, WITHDRAWN]",
        "    PoStatus:",
        "      type: string",
        "      enum: [DRAFT, PENDING_APPROVAL, APPROVED, ISSUED, ACKNOWLEDGED, PARTIALLY_RECEIVED, COMPLETED, CANCELLED, CLOSED]",
        "    FieldViolation:",
        "      type: object",
        "      required: [field, code, message]",
        "      properties:",
        "        field:",
        "          type: string",
        "        code:",
        "          type: string",
        "        message:",
        "          type: string",
        "    ApiErrorResponse:",
        "      type: object",
        "      required: [errorCode, message, timestamp]",
        "      properties:",
        "        errorCode:",
        "          type: string",
        "        message:",
        "          type: string",
        "        correlationId:",
        "          type: string",
        "        timestamp:",
        "          type: string",
        "          format: date-time",
        "        fieldErrors:",
        "          type: array",
        "          items:",
        "            $ref: '#/components/schemas/FieldViolation'",
        "    PageResponse:",
        "      type: object",
        "      properties:",
        "        content:",
        "          type: array",
        "          items:",
        "            type: object",
        "        totalElements:",
        "          type: integer",
        "        totalPages:",
        "          type: integer",
        "        number:",
        "          type: integer",
        "        size:",
        "          type: integer",
    ])
    return "\n".join(out) + "\n"


def check_sync(repo_root: Path, openapi_path: Path) -> Tuple[bool, List[str]]:
    errors: List[str] = []
    api_root = repo_root / "apps" / "api" / "src" / "main" / "java"
    web_api_dir = repo_root / "apps" / "web" / "src" / "api"

    controller_eps = extract_controller_endpoints(api_root)
    openapi_eps = parse_openapi_paths(openapi_path)

    if not openapi_eps:
        return False, [f"OpenAPI contract file missing or empty: {openapi_path}"]

    norm_controller = {(m, normalize_path(p)): p for m, p in controller_eps}
    norm_openapi = {(m, normalize_path(p)): p for m, p in openapi_eps}

    for (m, np), orig in sorted(norm_controller.items()):
        if (m, np) not in norm_openapi:
            errors.append(f"Backend endpoint missing from docs/openapi.yaml: {m} {orig}")

    for (m, np), orig in sorted(norm_openapi.items()):
        if (m, np) not in norm_controller:
            errors.append(f"Phantom endpoint in docs/openapi.yaml (not in backend controllers): {m} {orig}")

    for method, raw_norm, src_file in extract_frontend_calls(web_api_dir):
        key = (method, normalize_path(raw_norm))
        if key not in norm_openapi:
            errors.append(
                f"Frontend API call in {src_file} has no matching OpenAPI/backend endpoint: {method} {raw_norm}"
            )

    return len(errors) == 0, errors


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate or verify ProcureX OpenAPI 3.0.3 contract.")
    parser.add_argument("--generate", action="store_true", help="Write docs/openapi.yaml from Spring controllers")
    parser.add_argument("--openapi", default="docs/openapi.yaml", help="Path to OpenAPI contract file")
    args = parser.parse_args()

    repo_root = Path(".").resolve()
    openapi_path = (repo_root / args.openapi).resolve()

    if args.generate:
        endpoints = extract_controller_endpoints(repo_root / "apps" / "api" / "src" / "main" / "java")
        content = render_openapi_yaml(endpoints)
        openapi_path.parent.mkdir(parents=True, exist_ok=True)
        openapi_path.write_text(content, encoding="utf-8", newline="\n")
        print(f"Generated {args.openapi} with {len(endpoints)} controller operations.")

    ok, errors = check_sync(repo_root, openapi_path)
    if not ok:
        print(f"FAILED OpenAPI drift check with {len(errors)} error(s):")
        for e in errors:
            print(f" - {e}")
        sys.exit(1)

    print("SUCCESS: docs/openapi.yaml matches all backend controllers and frontend API clients.")


if __name__ == "__main__":
    main()
