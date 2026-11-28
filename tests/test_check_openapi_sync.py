import os
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from scripts.check_openapi_sync import check_sync, parse_openapi_paths


def test_real_repo_openapi_is_in_sync():
    repo_root = Path(__file__).resolve().parents[1]
    ok, errors = check_sync(repo_root, repo_root / "docs" / "openapi.yaml")
    assert ok, f"OpenAPI sync errors: {errors}"
    pairs = parse_openapi_paths(repo_root / "docs" / "openapi.yaml")
    assert len(pairs) >= 180


def test_detects_missing_and_phantom_endpoints_and_frontend_drift():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        ctrl_dir = root / "apps" / "api" / "src" / "main" / "java" / "com" / "procurex" / "demo" / "controller"
        web_dir = root / "apps" / "web" / "src" / "api"
        ctrl_dir.mkdir(parents=True)
        web_dir.mkdir(parents=True)

        (ctrl_dir / "DemoController.java").write_text(
            """
            package com.procurex.demo.controller;
            @RestController
            @RequestMapping("/api/v1/demo")
            public class DemoController {
                @GetMapping
                public String list() { return ""; }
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
  /api/v1/phantom:
    get:
      summary: fake
""",
            encoding="utf-8",
        )
        ok, errors = check_sync(root, openapi)
        assert not ok
        assert any("Backend endpoint missing from docs/openapi.yaml: GET /api/v1/demo" in e for e in errors)
        assert any("Phantom endpoint in docs/openapi.yaml" in e for e in errors)
        assert any("Frontend API call in demoApi.ts has no matching OpenAPI/backend endpoint: POST /api/v1/demo/wrong" in e for e in errors)
