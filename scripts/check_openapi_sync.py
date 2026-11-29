#!/usr/bin/env python3
"""
OpenAPI 3.0.3 Generator, Drift Gate, and Runtime Contract Verifier for ProcureX.

Extracts REST endpoints, query/path parameters, DTO request/response schemas,
multipart upload payloads, success status codes (200/201/204), and public/protected
security metadata from Spring Boot @RestController sources under apps/api/src/main/java.
Cross-checks all frontend apiFetch calls under apps/web/src/api/*.ts and optionally
compares against runtime Springdoc /api-docs JSON (--runtime-openapi).
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import zlib
from collections import defaultdict
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

import yaml

CONTROLLER_GLOB = "**/controller/*Controller.java"
SPA_CONTROLLER = "SpaForwardController.java"

PUBLIC_ENDPOINTS: Set[Tuple[str, str]] = {
    ("POST", "/api/v1/auth/login"),
    ("POST", "/api/v1/auth/mfa/challenge"),
    ("POST", "/api/v1/auth/forgot-password"),
    ("POST", "/api/v1/auth/reset-password"),
    ("POST", "/api/v1/auth/invitations/accept"),
    ("POST", "/api/v1/vendors/register"),
    ("GET", "/api/v1/vendors/invitations/verify"),
}

DUAL_AUTH_ENDPOINTS: Set[Tuple[str, str]] = {
    ("GET", "/api/v1/documents/{id}/download"),
}

HTTP_MAPPING_RE = re.compile(
    r"@(GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|RequestMapping)\s*"
    r"(?:\(([^)]*)\))?",
    re.MULTILINE,
)
CLASS_REQ_MAPPING_RE = re.compile(
    r"@RequestMapping\s*\(([^)]*)\)\s*(?:public\s+)?class\s+\w+",
    re.MULTILINE | re.DOTALL,
)
PUBLIC_METHOD_HEADER_RE = re.compile(
    r"public\s+([A-Za-z0-9_$.?]+(?:\s*<(?:[^<>{}]+|<(?:[^<>{}]+|<[^<>{}]+>)+>)+>)?)\s+(\w+)\s*\(",
    re.MULTILINE,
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


def split_top_level(text: str, sep: str = ",") -> List[str]:
    """Splits a string by sep outside angle brackets, parens, braces, and quotes."""
    parts: List[str] = []
    cur: List[str] = []
    depth_angle = 0
    depth_paren = 0
    depth_brace = 0
    in_quote: Optional[str] = None
    escape = False

    for ch in text:
        if escape:
            cur.append(ch)
            escape = False
            continue
        if in_quote:
            cur.append(ch)
            if ch == "\\":
                escape = True
            elif ch == in_quote:
                in_quote = None
            continue
        if ch in ('"', "'"):
            in_quote = ch
            cur.append(ch)
            continue
        if ch == "<":
            depth_angle += 1
        elif ch == ">" and depth_angle > 0:
            depth_angle -= 1
        elif ch == "(":
            depth_paren += 1
        elif ch == ")" and depth_paren > 0:
            depth_paren -= 1
        elif ch == "{":
            depth_brace += 1
        elif ch == "}" and depth_brace > 0:
            depth_brace -= 1
        elif ch == sep and depth_angle == 0 and depth_paren == 0 and depth_brace == 0:
            part = "".join(cur).strip()
            if part:
                parts.append(part)
            cur = []
            continue
        cur.append(ch)

    tail = "".join(cur).strip()
    if tail:
        parts.append(tail)
    return parts


def strip_leading_annotations(expr: str) -> Tuple[List[str], str]:
    """Separates leading @Annotations(...) from the remaining type+name declaration."""
    s = expr.strip()
    anns: List[str] = []
    while s.startswith("@"):
        idx = 1
        while idx < len(s) and (s[idx].isalnum() or s[idx] in "._"):
            idx += 1
        while idx < len(s) and s[idx].isspace():
            idx += 1
        if idx < len(s) and s[idx] == "(":
            depth = 0
            in_q: Optional[str] = None
            esc = False
            while idx < len(s):
                c = s[idx]
                if esc:
                    esc = False
                elif in_q:
                    if c == "\\":
                        esc = True
                    elif c == in_q:
                        in_q = None
                elif c in ('"', "'"):
                    in_q = c
                elif c == "(":
                    depth += 1
                elif c == ")":
                    depth -= 1
                    if depth == 0:
                        idx += 1
                        break
                idx += 1
        anns.append(s[:idx].strip())
        s = s[idx:].strip()
    return anns, s


def parse_annotation_paths(arg_str: str | None) -> List[str]:
    if not arg_str or not arg_str.strip():
        return [""]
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


def extract_balanced_block(text: str, open_idx: int, open_ch: str = "{", close_ch: str = "}") -> str:
    """Extracts content between balanced braces/parens starting at open_idx."""
    if open_idx < 0 or open_idx >= len(text) or text[open_idx] != open_ch:
        return ""
    depth = 0
    in_q: Optional[str] = None
    esc = False
    for i in range(open_idx, len(text)):
        c = text[i]
        if esc:
            esc = False
            continue
        if in_q:
            if c == "\\":
                esc = True
            elif c == in_q:
                in_q = None
            continue
        if c in ('"', "'"):
            in_q = c
            continue
        if c == open_ch:
            depth += 1
        elif c == close_ch:
            depth -= 1
            if depth == 0:
                return text[open_idx + 1 : i]
    return text[open_idx + 1 :]


def extract_dto_and_enum_schemas(api_root: Path) -> Dict[str, dict]:
    """Parses Java records and domain enums into OpenAPI component schemas."""
    schemas: Dict[str, dict] = {
        "Role": {"type": "string", "enum": ["ADMINISTRATOR", "REQUESTER", "APPROVER", "VENDOR_USER"]},
        "DocumentStatus": {"type": "string", "enum": ["PENDING_SCAN", "ACTIVE", "QUARANTINED", "INFECTED", "DELETED"]},
        "RequisitionStatus": {"type": "string", "enum": ["DRAFT", "SUBMITTED", "UNDER_APPROVAL", "APPROVED", "REJECTED", "RETURNED_FOR_CORRECTION", "CANCELLED"]},
        "RfqStatus": {"type": "string", "enum": ["DRAFT", "SCHEDULED", "OPEN", "CLOSED", "CANCELLED", "EVALUATING", "AWARDED", "NO_AWARD"]},
        "QuotationStatus": {"type": "string", "enum": ["DRAFT", "SUBMITTED", "WITHDRAWN"]},
        "PoStatus": {"type": "string", "enum": ["DRAFT", "PENDING_APPROVAL", "APPROVED", "ISSUED", "ACKNOWLEDGED", "PARTIALLY_RECEIVED", "COMPLETED", "CANCELLED", "CLOSED"]},
        "FieldViolation": {
            "type": "object",
            "required": ["field", "code", "message"],
            "properties": {
                "field": {"type": "string"},
                "code": {"type": "string"},
                "message": {"type": "string"},
            },
        },
        "ApiErrorResponse": {
            "type": "object",
            "required": ["errorCode", "message", "timestamp"],
            "properties": {
                "errorCode": {"type": "string"},
                "message": {"type": "string"},
                "correlationId": {"type": "string"},
                "timestamp": {"type": "string", "format": "date-time"},
                "fieldErrors": {"type": "array", "items": {"$ref": "#/components/schemas/FieldViolation"}},
            },
        },
        "PageResponse": {
            "type": "object",
            "properties": {
                "content": {"type": "array", "items": {"type": "object"}},
                "totalElements": {"type": "integer"},
                "totalPages": {"type": "integer"},
                "number": {"type": "integer"},
                "size": {"type": "integer"},
            },
        },
    }

    raw_records: List[Tuple[str, str]] = []
    enum_names: Set[str] = set()
    for java_file in sorted(api_root.glob("**/*.java")):
        text = java_file.read_text(encoding="utf-8")
        for m in re.finditer(r"public\s+enum\s+(\w+)\s*\{([^}]+)\}", text, re.DOTALL):
            ename = m.group(1)
            enum_names.add(ename)
            if ename not in schemas:
                vals = [v.strip() for v in m.group(2).split(";")[0].split(",") if re.match(r"^[A-Z0-9_]+$", v.strip())]
                if vals:
                    schemas[ename] = {"type": "string", "enum": vals}
        for m in re.finditer(r"public\s+record\s+(\w+)\s*\(", text):
            rname = m.group(1)
            open_paren = text.find("(", m.start())
            rec_body = extract_balanced_block(text, open_paren, "(", ")")
            raw_records.append((rname, rec_body))

    known_names = set(schemas.keys()) | {r[0] for r in raw_records} | enum_names

    def java_type_to_schema(jtype: str, anns: Optional[List[str]] = None) -> dict:
        t = jtype.strip().split(".")[-1] if "." in jtype and "<" not in jtype else jtype.strip()
        if t in ("String", "char", "Character"):
            s: dict = {"type": "string"}
            if anns and any("@Email" in a for a in anns):
                s["format"] = "email"
            return s
        if t == "UUID":
            return {"type": "string", "format": "uuid"}
        if t in ("Instant", "OffsetDateTime", "ZonedDateTime", "LocalDateTime"):
            return {"type": "string", "format": "date-time"}
        if t == "LocalDate":
            return {"type": "string", "format": "date"}
        if t in ("boolean", "Boolean"):
            return {"type": "boolean"}
        if t in ("int", "Integer"):
            return {"type": "integer"}
        if t in ("long", "Long"):
            return {"type": "integer", "format": "int64"}
        if t in ("double", "Double", "float", "Float", "BigDecimal"):
            return {"type": "number"}
        list_m = re.match(r"^(?:List|Set|Collection)<(.+)>$", t)
        if list_m:
            return {"type": "array", "items": java_type_to_schema(list_m.group(1).strip())}
        map_m = re.match(r"^Map<[^,]+,\s*(.+)>$", t)
        if map_m:
            return {"type": "object", "additionalProperties": java_type_to_schema(map_m.group(1).strip())}
        if t in known_names:
            return {"$ref": f"#/components/schemas/{t}"}
        return {"type": "object"}

    for rname, rec_body in raw_records:
        props: Dict[str, dict] = {}
        required_fields: List[str] = []
        for comp in split_top_level(rec_body, ","):
            anns, decl = strip_leading_annotations(comp)
            parts = decl.rsplit(None, 1)
            if len(parts) != 2:
                continue
            jtype, fname = parts[0].strip(), parts[1].strip()
            props[fname] = java_type_to_schema(jtype, anns)
            if any(marker in a for a in anns for marker in ("@NotBlank", "@NotNull", "@NotEmpty")):
                required_fields.append(fname)
        schema_obj: Dict[str, Any] = {"type": "object", "properties": props}
        if required_fields:
            schema_obj["required"] = required_fields
        schemas[rname] = schema_obj

    return schemas


def resolve_java_schema(type_str: str, schemas: Dict[str, dict]) -> dict:
    """Converts a Java type string (including ResponseEntity<...>, List<...>, Page<...>) into a schema."""
    t = type_str.strip()
    if t.startswith("ResponseEntity<") and t.endswith(">"):
        t = t[len("ResponseEntity<") : -1].strip()
    if t in ("Void", "void", "?"):
        return {"type": "object"}
    if t == "Resource":
        return {"type": "string", "format": "binary"}
    if t in ("String", "char", "Character"):
        return {"type": "string"}
    if t == "UUID":
        return {"type": "string", "format": "uuid"}
    if t in ("Instant", "LocalDateTime", "OffsetDateTime"):
        return {"type": "string", "format": "date-time"}
    if t == "LocalDate":
        return {"type": "string", "format": "date"}
    if t in ("boolean", "Boolean"):
        return {"type": "boolean"}
    if t in ("int", "Integer", "long", "Long"):
        return {"type": "integer"}
    if t in ("double", "Double", "BigDecimal"):
        return {"type": "number"}
    page_m = re.match(r"^Page<(.+)>$", t)
    if page_m:
        inner = resolve_java_schema(page_m.group(1), schemas)
        return {
            "allOf": [
                {"$ref": "#/components/schemas/PageResponse"},
                {"type": "object", "properties": {"content": {"type": "array", "items": inner}}},
            ]
        }
    list_m = re.match(r"^(?:List|Set|Collection)<(.+)>$", t)
    if list_m:
        return {"type": "array", "items": resolve_java_schema(list_m.group(1), schemas)}
    map_m = re.match(r"^Map<.+>$", t)
    if map_m:
        return {"type": "object", "additionalProperties": True}
    if t in schemas:
        return {"$ref": f"#/components/schemas/{t}"}
    return {"type": "object"}


def parse_method_params(params_str: str, is_multipart: bool, schemas: Dict[str, dict]) -> Tuple[List[dict], Optional[dict], Dict[str, dict]]:
    """Extracts query parameters, @RequestBody schema, and multipart form properties."""
    query_params: List[dict] = []
    request_body_schema: Optional[dict] = None
    multipart_props: Dict[str, dict] = {}
    multipart_required: List[str] = []

    for param in split_top_level(params_str, ","):
        anns, decl = strip_leading_annotations(param)
        parts = decl.rsplit(None, 1)
        if len(parts) != 2:
            continue
        ptype, pname = parts[0].strip(), parts[1].strip()
        ann_joined = " ".join(anns)

        if "@AuthenticationPrincipal" in ann_joined or "@PathVariable" in ann_joined or ptype in ("HttpServletResponse", "HttpServletRequest"):
            continue
        if "@RequestBody" in ann_joined:
            request_body_schema = resolve_java_schema(ptype, schemas)
            continue

        rp_ann = next((a for a in anns if a.startswith("@RequestParam") or a.startswith("@RequestPart")), None)
        if rp_ann is None:
            continue

        explicit_name = None
        m_explicit = re.search(r'(?:name|value)\s*=\s*"([^"]+)"|\(\s*"([^"]+)"\s*\)', rp_ann)
        if m_explicit:
            explicit_name = m_explicit.group(1) or m_explicit.group(2)
        resolved_name = explicit_name or pname

        rp_compact = rp_ann.replace(" ", "").replace("\n", "")
        is_req = ("required=false" not in rp_compact) and ("defaultValue" not in rp_compact)
        default_m = re.search(r'defaultValue\s*=\s*"([^"]*)"', rp_ann)

        if is_multipart:
            if "MultipartFile" in ptype:
                multipart_props[resolved_name] = {"type": "string", "format": "binary", "maxLength": 10485760}
            else:
                multipart_props[resolved_name] = resolve_java_schema(ptype, schemas)
            if is_req:
                multipart_required.append(resolved_name)
        else:
            pschema = resolve_java_schema(ptype, schemas)
            if default_m and isinstance(pschema, dict) and "$ref" not in pschema:
                dval = default_m.group(1)
                if pschema.get("type") == "boolean":
                    pschema["default"] = dval.lower() == "true"
                elif pschema.get("type") == "integer":
                    try:
                        pschema["default"] = int(dval)
                    except ValueError:
                        pschema["default"] = dval
                else:
                    pschema["default"] = dval
            query_params.append({
                "name": resolved_name,
                "in": "query",
                "required": is_req,
                "schema": pschema,
            })

    multipart_info: Dict[str, dict] = {}
    if multipart_props:
        multipart_info = {"properties": multipart_props, "required": multipart_required}
    return query_params, request_body_schema, multipart_info


def extract_controller_endpoints(api_root: Path, schemas: Optional[Dict[str, dict]] = None) -> Dict[Tuple[str, str], dict]:
    """Returns mapping of (METHOD, canonical_path) -> rich OpenAPI metadata from all REST controllers."""
    if schemas is None:
        schemas = extract_dto_and_enum_schemas(api_root)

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

        module = java_file.parts[-3]
        lines = body.splitlines()
        line_offsets: List[int] = []
        off = 0
        for ln in lines:
            line_offsets.append(off)
            off += len(ln) + 1

        i = 0
        while i < len(lines):
            line = lines[i].strip()
            if line.startswith("@") and any(
                k in line
                for k in ("@GetMapping", "@PostMapping", "@PutMapping", "@DeleteMapping", "@PatchMapping", "@RequestMapping")
            ):
                block_lines = [lines[i]]
                j = i + 1
                while j < len(lines) and "public " not in lines[j]:
                    block_lines.append(lines[j])
                    j += 1
                if j >= len(lines):
                    i += 1
                    continue
                ann_block = "\n".join(block_lines)
                method_start_off = line_offsets[j]
                header_m = PUBLIC_METHOD_HEADER_RE.search(body, method_start_off)
                if not header_m:
                    i = j + 1
                    continue
                return_type = header_m.group(1).strip()
                method_name = header_m.group(2)
                open_paren_pos = header_m.end() - 1
                params_str = extract_balanced_block(body, open_paren_pos, "(", ")")
                close_paren_pos = open_paren_pos + 1 + len(params_str)

                brace_pos = body.find("{", close_paren_pos)
                method_body = extract_balanced_block(body, brace_pos, "{", "}") if brace_pos != -1 else ""
                method_end_off = brace_pos + 2 + len(method_body) if brace_pos != -1 else close_paren_pos + 1
                # Advance line index past method signature (or start of body)
                k = j
                while k < len(lines) and line_offsets[k] < (brace_pos if brace_pos != -1 else close_paren_pos):
                    k += 1

                preauth_m = re.search(r'PreAuthorize\("([^"]+)"\)', ann_block)
                base_roles_note = preauth_m.group(1) if preauth_m else "Authenticated"
                is_multipart = "MULTIPART_FORM_DATA" in ann_block or "MultipartFile" in params_str

                # Success HTTP status detection from method body and annotations
                success_status = "200"
                if "HttpStatus.CREATED" in ann_block or "HttpStatus.CREATED" in method_body or "ResponseEntity.created(" in method_body:
                    success_status = "201"
                elif "HttpStatus.NO_CONTENT" in ann_block or "ResponseEntity.noContent()" in method_body:
                    success_status = "204"

                # Response media type detection
                response_media = "application/json"
                if "text/csv" in ann_block or "text/csv" in method_body:
                    response_media = "text/csv"
                elif return_type == "ResponseEntity<Resource>" or "downloadResult.contentType()" in method_body:
                    response_media = "application/octet-stream"

                query_params, req_body_schema, multipart_info = parse_method_params(params_str, is_multipart, schemas)
                resp_schema = resolve_java_schema(return_type, schemas)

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
                                op_key = (hm, full_path)
                                is_public = op_key in PUBLIC_ENDPOINTS
                                is_dual = op_key in DUAL_AUTH_ENDPOINTS
                                roles_note = "Public" if is_public else ("Public Token or Authenticated" if is_dual else base_roles_note)
                                endpoints[op_key] = {
                                    "module": module,
                                    "controller": java_file.name[:-5],
                                    "operation": method_name,
                                    "roles": roles_note,
                                    "public": is_public,
                                    "dual_auth": is_dual,
                                    "multipart": is_multipart,
                                    "multipart_info": multipart_info,
                                    "path_params": PATH_PARAM_RE.findall(full_path),
                                    "query_params": query_params,
                                    "has_body": req_body_schema is not None,
                                    "request_schema": req_body_schema,
                                    "response_schema": resp_schema,
                                    "response_media": response_media,
                                    "success_status": success_status,
                                    "void_response": success_status == "204" or (
                                        return_type in ("ResponseEntity<Void>", "void") and response_media == "application/json"
                                    ),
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


def build_openapi_document(endpoints: Dict[Tuple[str, str], dict], schemas: Dict[str, dict]) -> dict:
    """Constructs the structured OpenAPI 3.0.3 dict."""
    paths_obj: Dict[str, dict] = {}
    by_path: Dict[str, List[Tuple[str, dict]]] = defaultdict(list)
    for (method, path), meta in sorted(endpoints.items(), key=lambda item: (item[0][1], item[0][0])):
        by_path[path].append((method, meta))

    error_ref = {"$ref": "#/components/schemas/ApiErrorResponse"}
    error_resp = lambda desc: {"description": desc, "content": {"application/json": {"schema": error_ref}}}

    for path, ops in sorted(by_path.items()):
        path_item: Dict[str, Any] = {}
        path_params = PATH_PARAM_RE.findall(path)
        for method, meta in ops:
            m_lower = method.lower()
            path_digest = zlib.crc32(path.encode("utf-8")) % 10000
            op: Dict[str, Any] = {
                "tags": [meta["module"]],
                "operationId": f"{meta['module']}_{meta['operation']}_{m_lower}_{path_digest}",
                "summary": f"{meta['controller']}.{meta['operation']} ({meta['roles']})",
            }
            if meta.get("public"):
                op["security"] = []
            elif meta.get("dual_auth"):
                op["security"] = [{}, {"cookieAuth": [], "csrfHeader": []}]

            params: List[dict] = []
            for pp in path_params:
                pschema = {"type": "string"} if pp == "token" else {"type": "string", "format": "uuid"}
                params.append({"name": pp, "in": "path", "required": True, "schema": pschema})
            params.extend(meta.get("query_params", []))
            if params:
                op["parameters"] = params

            if meta.get("multipart"):
                mp_info = meta.get("multipart_info") or {"properties": {"file": {"type": "string", "format": "binary", "maxLength": 10485760}}, "required": ["file"]}
                mp_schema: Dict[str, Any] = {"type": "object", "properties": mp_info["properties"]}
                if mp_info.get("required"):
                    mp_schema["required"] = mp_info["required"]
                op["requestBody"] = {
                    "required": True,
                    "content": {"multipart/form-data": {"schema": mp_schema}},
                }
            elif meta.get("has_body") and method in ("POST", "PUT", "PATCH"):
                op["requestBody"] = {
                    "required": True,
                    "content": {"application/json": {"schema": meta["request_schema"]}},
                }

            status = meta.get("success_status", "200")
            success_obj: Dict[str, Any] = {"description": "Created" if status == "201" else ("No content" if status == "204" else "Operation succeeded")}
            if not meta.get("void_response") and status != "204":
                media = meta.get("response_media", "application/json")
                if media == "text/csv":
                    success_obj["content"] = {"text/csv": {"schema": {"type": "string"}}}
                elif media == "application/octet-stream":
                    success_obj["content"] = {"application/octet-stream": {"schema": {"type": "string", "format": "binary"}}}
                else:
                    success_obj["content"] = {"application/json": {"schema": meta["response_schema"]}}

            responses: Dict[str, Any] = {
                status: success_obj,
                "400": error_resp("Validation or business rule failure"),
            }
            if not meta.get("public"):
                responses["401"] = error_resp("Authentication required")
                responses["403"] = error_resp("Insufficient role or tenant authorization")
            op["responses"] = responses
            path_item[m_lower] = op
        paths_obj[path] = path_item

    return {
        "openapi": "3.0.3",
        "info": {
            "title": "ProcureX Enterprise e-Procurement API",
            "version": "1.0.0",
            "description": (
                "Authoritative API contract for ProcureX B2B e-Procurement Platform.\n"
                "Enforces 4 canonical roles: ADMINISTRATOR, REQUESTER, APPROVER, VENDOR_USER.\n"
                "Cookie-based HttpOnly session authentication (px_session) with CSRF double-submit token (X-XSRF-TOKEN).\n"
                "File uploads enforce magic-byte inspection, 10 MB limit (10485760 bytes), and fail-closed malware scanning."
            ),
        },
        "servers": [{"url": "/", "description": "Current deployment origin"}],
        "security": [{"cookieAuth": [], "csrfHeader": []}],
        "paths": paths_obj,
        "components": {
            "securitySchemes": {
                "cookieAuth": {"type": "apiKey", "in": "cookie", "name": "px_session"},
                "csrfHeader": {"type": "apiKey", "in": "header", "name": "X-XSRF-TOKEN"},
            },
            "schemas": schemas,
        },
    }


class _NoAliasSafeDumper(yaml.SafeDumper):
    def ignore_aliases(self, data: Any) -> bool:
        return True


def render_openapi_yaml(endpoints: Dict[Tuple[str, str], dict], schemas: Optional[Dict[str, dict]] = None) -> str:
    """Renders OpenAPI 3.0.3 YAML cleanly covering every verified controller endpoint."""
    doc = build_openapi_document(endpoints, schemas or {})
    return yaml.dump(doc, Dumper=_NoAliasSafeDumper, sort_keys=False, allow_unicode=False, width=120)


def parse_openapi_doc(openapi_path: Path) -> Optional[dict]:
    if not openapi_path.exists():
        return None
    loaded = yaml.safe_load(openapi_path.read_text(encoding="utf-8"))
    return loaded if isinstance(loaded, dict) else None


def parse_openapi_paths(openapi_path: Path) -> Set[Tuple[str, str]]:
    """Returns set of (METHOD, path) from OpenAPI YAML/JSON file."""
    doc = parse_openapi_doc(openapi_path)
    if not doc or "paths" not in doc or not isinstance(doc["paths"], dict):
        return set()
    pairs: Set[Tuple[str, str]] = set()
    for path, methods in doc["paths"].items():
        if not isinstance(methods, dict):
            continue
        for m in methods:
            if m.lower() in ("get", "post", "put", "delete", "patch"):
                pairs.add((m.upper(), path))
    return pairs


def _extract_ops(doc: dict) -> Dict[Tuple[str, str], Tuple[str, dict]]:
    ops: Dict[Tuple[str, str], Tuple[str, dict]] = {}
    for path, methods in (doc.get("paths") or {}).items():
        if not path.startswith("/api/") or not isinstance(methods, dict):
            continue
        for m, op in methods.items():
            if m.lower() in ("get", "post", "put", "delete", "patch") and isinstance(op, dict):
                ops[(m.upper(), normalize_path(path))] = (path, op)
    return ops


def check_sync(
    repo_root: Path,
    openapi_path: Path,
    runtime_openapi_path: Optional[Path] = None,
) -> Tuple[bool, List[str]]:
    errors: List[str] = []
    api_root = repo_root / "apps" / "api" / "src" / "main" / "java"
    web_api_dir = repo_root / "apps" / "web" / "src" / "api"

    schemas = extract_dto_and_enum_schemas(api_root)
    controller_eps = extract_controller_endpoints(api_root, schemas)
    openapi_doc = parse_openapi_doc(openapi_path)

    if not openapi_doc or not openapi_doc.get("paths"):
        return False, [f"OpenAPI contract file missing or empty: {openapi_path}"]

    norm_controller = {(m, normalize_path(p)): (p, meta) for (m, p), meta in controller_eps.items()}
    norm_openapi = _extract_ops(openapi_doc)

    for (m, np), (orig, meta) in sorted(norm_controller.items()):
        if (m, np) not in norm_openapi:
            errors.append(f"Backend endpoint missing from docs/openapi.yaml: {m} {orig}")
            continue
        _, op = norm_openapi[(m, np)]
        if meta.get("public") and op.get("security") != []:
            errors.append(f"Public endpoint missing 'security: []' in docs/openapi.yaml: {m} {orig}")
        expected_status = meta.get("success_status", "200")
        op_responses = op.get("responses") or {}
        if expected_status not in op_responses and str(expected_status) not in op_responses:
            errors.append(f"Endpoint missing expected success status {expected_status}: {m} {orig}")
        if meta.get("multipart"):
            mp_content = ((op.get("requestBody") or {}).get("content") or {})
            if "multipart/form-data" not in mp_content:
                errors.append(f"Multipart endpoint missing multipart/form-data schema: {m} {orig}")

    for (m, np), (orig, _) in sorted(norm_openapi.items()):
        if (m, np) not in norm_controller:
            errors.append(f"Phantom endpoint in docs/openapi.yaml (not in backend controllers): {m} {orig}")

    for method, raw_norm, src_file in extract_frontend_calls(web_api_dir):
        key = (method, normalize_path(raw_norm))
        if key not in norm_openapi:
            errors.append(
                f"Frontend API call in {src_file} has no matching OpenAPI/backend endpoint: {method} {raw_norm}"
            )

    if runtime_openapi_path is not None:
        if not runtime_openapi_path.exists():
            errors.append(f"Runtime OpenAPI JSON not found: {runtime_openapi_path}")
        else:
            runtime_doc = json.loads(runtime_openapi_path.read_text(encoding="utf-8"))
            norm_runtime = _extract_ops(runtime_doc)
            for key, (r_path, r_op) in sorted(norm_runtime.items()):
                if key not in norm_openapi:
                    errors.append(f"Runtime Springdoc endpoint missing from docs/openapi.yaml: {key[0]} {r_path}")
                    continue
                _, y_op = norm_openapi[key]
                r_media = set(((r_op.get("requestBody") or {}).get("content") or {}).keys())
                y_media = set(((y_op.get("requestBody") or {}).get("content") or {}).keys())
                if bool(r_media) != bool(y_media) or (r_media and y_media and not (r_media & y_media)):
                    errors.append(
                        f"Runtime vs docs/openapi.yaml requestBody media mismatch on {key[0]} {r_path}: runtime={sorted(r_media)} yaml={sorted(y_media)}"
                    )
            for key, (y_path, _) in sorted(norm_openapi.items()):
                if key not in norm_runtime:
                    errors.append(f"docs/openapi.yaml endpoint missing from runtime Springdoc /api-docs: {key[0]} {y_path}")

    return len(errors) == 0, errors


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate or verify ProcureX OpenAPI 3.0.3 contract.")
    parser.add_argument("--generate", action="store_true", help="Write docs/openapi.yaml from Spring controllers")
    parser.add_argument("--openapi", default="docs/openapi.yaml", help="Path to OpenAPI contract file")
    parser.add_argument("--runtime-openapi", default=None, help="Path to runtime Springdoc /api-docs JSON for CI drift check")
    args = parser.parse_args()

    repo_root = Path(".").resolve()
    openapi_path = (repo_root / args.openapi).resolve()

    if args.generate:
        api_root = repo_root / "apps" / "api" / "src" / "main" / "java"
        schemas = extract_dto_and_enum_schemas(api_root)
        endpoints = extract_controller_endpoints(api_root, schemas)
        content = render_openapi_yaml(endpoints, schemas)
        openapi_path.parent.mkdir(parents=True, exist_ok=True)
        openapi_path.write_text(content, encoding="utf-8", newline="\n")
        print(f"Generated {args.openapi} with {len(endpoints)} controller operations and {len(schemas)} schemas.")

    runtime_path = Path(args.runtime_openapi).resolve() if args.runtime_openapi else None
    ok, errors = check_sync(repo_root, openapi_path, runtime_path)
    if not ok:
        print(f"FAILED OpenAPI drift check with {len(errors)} error(s):")
        for e in errors:
            print(f" - {e}")
        sys.exit(1)

    print("SUCCESS: docs/openapi.yaml matches all backend controllers and frontend API clients.")


if __name__ == "__main__":
    main()
