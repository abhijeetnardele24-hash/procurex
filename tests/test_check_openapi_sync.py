import json
import os
import sys
import tempfile
from pathlib import Path

import yaml

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from scripts.check_openapi_sync import check_sync, parse_openapi_paths


def test_real_repo_openapi_is_in_sync():
    repo_root = Path(__file__).resolve().parents[1]
    ok, errors = check_sync(repo_root, repo_root / "docs" / "openapi.yaml")
    assert ok, f"OpenAPI sync errors: {errors}"
    pairs = parse_openapi_paths(repo_root / "docs" / "openapi.yaml")
    assert len(pairs) >= 180


def test_public_endpoints_dto_schemas_multipart_and_status_codes():
    repo_root = Path(__file__).resolve().parents[1]
    doc = yaml.safe_load((repo_root / "docs" / "openapi.yaml").read_text(encoding="utf-8"))

    # Public login endpoint has explicit empty security and real DTO schemas
    login_op = doc["paths"]["/api/v1/auth/login"]["post"]
    assert login_op["security"] == []
    assert (
        login_op["requestBody"]["content"]["application/json"]["schema"]["$ref"]
        == "#/components/schemas/LoginRequest"
    )
    assert (
        login_op["responses"]["200"]["content"]["application/json"]["schema"]["$ref"]
        == "#/components/schemas/LoginResponse"
    )
    assert "LoginRequest" in doc["components"]["schemas"]
    assert "email" in doc["components"]["schemas"]["LoginRequest"]["properties"]
    assert "password" in doc["components"]["schemas"]["LoginRequest"]["properties"]

    # Other public endpoints must also declare security: []
    for method, pub_path in [
        ("post", "/api/v1/auth/mfa/challenge"),
        ("post", "/api/v1/auth/forgot-password"),
        ("post", "/api/v1/auth/reset-password"),
        ("post", "/api/v1/auth/invitations/accept"),
        ("post", "/api/v1/vendors/register"),
        ("get", "/api/v1/vendors/invitations/verify"),
    ]:
        assert doc["paths"][pub_path][method]["security"] == [], f"Missing security: [] on {method.upper()} {pub_path}"

    # Document multipart upload has file binary property and 201 Created response
    doc_upload = doc["paths"]["/api/v1/documents"]["post"]
    mp_schema = doc_upload["requestBody"]["content"]["multipart/form-data"]["schema"]
    assert mp_schema["properties"]["file"]["format"] == "binary"
    assert "entityType" in mp_schema["properties"]
    assert "entityId" in mp_schema["properties"]
    assert "201" in doc_upload["responses"]
    assert (
        doc_upload["responses"]["201"]["content"]["application/json"]["schema"]["$ref"]
        == "#/components/schemas/DocumentResponse"
    )

    # Document delete emits 204 No Content and optional download query params are optional
    doc_delete = doc["paths"]["/api/v1/documents/{id}"]["delete"]
    assert "204" in doc_delete["responses"]
    dl_params = {p["name"]: p for p in doc["paths"]["/api/v1/documents/{id}/download"]["get"]["parameters"]}
    assert dl_params["token"]["required"] is False
    assert dl_params["version"]["required"] is False


def test_detects_missing_phantom_public_security_and_runtime_drift():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        ctrl_dir = root / "apps" / "api" / "src" / "main" / "java" / "com" / "procurex" / "identity" / "controller"
        web_dir = root / "apps" / "web" / "src" / "api"
        ctrl_dir.mkdir(parents=True)
        web_dir.mkdir(parents=True)

        (ctrl_dir / "AuthController.java").write_text(
            """
            package com.procurex.identity.controller;
            @RestController
            @RequestMapping("/api/v1/auth")
            public class AuthController {
                @PostMapping("/login")
                public ResponseEntity<String> login() { return ResponseEntity.ok("ok"); }
            }
            """,
            encoding="utf-8",
        )
        (web_dir / "demoApi.ts").write_text(
            "export const f = () => apiFetch('/api/v1/demo/wrong', { method: 'POST' });\n",
            encoding="utf-8",
        )
        openapi = root / "openapi.yaml"
        openapi.write_text(
            """openapi: 3.0.3
paths:
  /api/v1/auth/login:
    post:
      summary: missing empty security
      responses:
        '200':
          description: ok
  /api/v1/phantom:
    get:
      summary: fake
""",
            encoding="utf-8",
        )
        runtime_json = root / "runtime-openapi.json"
        runtime_json.write_text(
            json.dumps({
                "paths": {
                    "/api/v1/auth/login": {"post": {"requestBody": {"content": {"application/json": {"schema": {"type": "object"}}}}}},
                    "/api/v1/runtime-only": {"get": {}},
                }
            }),
            encoding="utf-8",
        )
        ok, errors = check_sync(root, openapi, runtime_json)
        assert not ok
        assert any("Public endpoint missing 'security: []'" in e for e in errors)
        assert any("Phantom endpoint in docs/openapi.yaml" in e for e in errors)
        assert any("Frontend API call in demoApi.ts has no matching OpenAPI/backend endpoint: POST /api/v1/demo/wrong" in e for e in errors)
        assert any("Runtime Springdoc endpoint missing from docs/openapi.yaml: GET /api/v1/runtime-only" in e for e in errors)
