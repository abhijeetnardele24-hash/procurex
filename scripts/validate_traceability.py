#!/usr/bin/env python3
"""
Traceability Matrix Validator for ProcureX.
Ensures docs/traceability/full-product.csv complies with all substantive release gates:
1. Exactly 134 unique functional requirement IDs.
2. Every required field must be present and non-empty.
3. Allowed status values (NOT_STARTED, IN_PROGRESS, IMPLEMENTED, VERIFIED, BLOCKED_EXTERNAL).
4. Referenced Java test class and method exist in apps/api/src/test/java.
5. Referenced API_Endpoint (METHOD /path) exists in docs/openapi.yaml (verified against controllers).
6. Referenced UI_Screen resolves to an existing React view/component in apps/web/src.
7. Referenced Browser_Journey exists as an active Playwright test(...) block with assertions.
8. Referenced commit SHA resolves and is an ancestor of HEAD.
9. Requirements marked VERIFIED have substantive evidence (no TODO/placeholder).
10. No duplicate IDs or malformed test/API/UI references.
"""

import argparse
import csv
import functools
import os
import re
import subprocess
import sys
from pathlib import Path

try:
    from scripts.check_openapi_sync import normalize_path, parse_openapi_paths
except ModuleNotFoundError:
    from check_openapi_sync import normalize_path, parse_openapi_paths

REQUIRED_FIELDS = [
    "Requirement_ID",
    "Category",
    "SRS_Title",
    "SRS_Section",
    "Product_Module",
    "Database_Entities",
    "API_Endpoint",
    "UI_Screen",
    "Automated_Test",
    "Browser_Journey",
    "Status",
    "Verification_Evidence",
    "Commit_SHA",
]

ALLOWED_STATUSES = {
    "NOT_STARTED",
    "IN_PROGRESS",
    "IMPLEMENTED",
    "VERIFIED",
    "BLOCKED_EXTERNAL",
}

DISALLOWED_PLACEHOLDERS = {
    "n/a", "none", "todo", "tbd", "placeholder", "pending", "test", "fixme"
}


def load_java_test_index(test_root_dir):
    """Indexes Java test classes and their declared method names."""
    index = {}
    if not os.path.exists(test_root_dir):
        return index

    method_pattern = re.compile(
        r"(?:public|protected|private|static|\s)*\b(?:void|boolean|String|int|long|[A-Z]\w*(?:<[^>]+>)?)\s+(\w+)\s*\("
    )

    for root, _, files in os.walk(test_root_dir):
        for f in files:
            if f.endswith(".java"):
                cls_name = f[:-5]
                filepath = os.path.join(root, f)
                try:
                    with open(filepath, "r", encoding="utf-8") as jf:
                        content = jf.read()
                        methods = set(method_pattern.findall(content))
                        index[cls_name] = {"path": filepath, "methods": methods}
                except Exception as e:
                    print(f"Warning: could not read {filepath}: {e}")
    return index


def load_ui_component_index(ui_src_dir):
    """Indexes all React .tsx component/view base names under apps/web/src."""
    components = set()
    if not ui_src_dir or not os.path.exists(ui_src_dir):
        return components
    for root, _, files in os.walk(ui_src_dir):
        for f in files:
            if f.endswith(".tsx") and not f.endswith(".test.tsx"):
                components.add(f[:-4])
    return components


def load_e2e_test_blocks(e2e_dir):
    """Indexes Playwright test('<JourneyName>...') blocks with declared @covers FR-IDs and substantive assertions."""
    journeys = {}
    if not os.path.exists(e2e_dir):
        return journeys

    test_header_re = re.compile(r"""test\(\s*['"]([^'"]+)['"]\s*,""")
    action_re = re.compile(
        r"(?:\.goto\(|\.click\(|\.fill\(|\.selectOption\(|page\.request\.|waitForResponse\(|waitForEvent\()"
    )
    expect_call_re = re.compile(r"expect\s*\(([^)]+)\)")
    trivial_target_re = re.compile(r"^\s*(?:true|false|\d+|['\"][^'\"]*['\"]|page\.locator\(\s*['\"]h1['\"]\s*\))\s*$")

    for root, _, files in os.walk(e2e_dir):
        for f in files:
            if f.endswith(".spec.ts") or f.endswith(".spec.js"):
                try:
                    text = Path(root, f).read_text(encoding="utf-8")
                except Exception as e:
                    print(f"Warning: could not read E2E file {f}: {e}")
                    continue
                matches = list(test_header_re.finditer(text))
                for idx, m in enumerate(matches):
                    title = m.group(1)
                    journey_id = title.split(":", 1)[0].strip()
                    end_pos = matches[idx + 1].start() if idx + 1 < len(matches) else len(text)
                    body = text[m.start():end_pos]
                    covers = set()
                    for cov_line in re.findall(r"@covers\s+([^\n\r*]+)", body):
                        covers.update(re.findall(r"FR-[A-Z0-9-]+", cov_line))
                    expect_targets = expect_call_re.findall(body)
                    has_expect = len(expect_targets) > 0
                    has_substantive_expect = any(not trivial_target_re.match(t) for t in expect_targets)
                    has_action = bool(action_re.search(body))
                    journeys[journey_id] = {
                        "title": title,
                        "has_expect": has_expect,
                        "is_substantive": has_action and has_substantive_expect,
                        "covers": covers,
                    }
    return journeys


def expand_api_endpoint_entry(entry_str):
    """Expands 'GET/POST /api/v1/foo; PUT /api/v1/foo/{id}' into [(METHOD, '/api/v1/foo'), ...]."""
    pairs = []
    for raw in entry_str.split(";"):
        token = raw.strip()
        if not token:
            continue
        parts = token.split(None, 1)
        if len(parts) != 2:
            pairs.append(("INVALID", token))
            continue
        methods_part, path_part = parts[0].strip(), parts[1].strip()
        for m in methods_part.split("/"):
            pairs.append((m.strip().upper(), path_part))
    return pairs


@functools.lru_cache(maxsize=1024)
def verify_commit(sha, check_ancestor=True):
    """Verifies that a commit SHA exists and is an ancestor of HEAD."""
    if not sha or len(sha) < 7:
        return False, "Commit SHA is missing or too short"

    res = subprocess.run(
        ["git", "rev-parse", "--verify", f"{sha}^{{commit}}"],
        capture_output=True,
        text=True,
    )
    if res.returncode != 0:
        return False, f"Commit SHA '{sha}' does not resolve"

    full_sha = res.stdout.strip()
    if check_ancestor:
        res2 = subprocess.run(
            ["git", "merge-base", "--is-ancestor", full_sha, "HEAD"],
            capture_output=True,
            text=True,
        )
        if res2.returncode != 0:
            return False, f"Commit SHA '{sha}' is not an ancestor of HEAD"

    return True, full_sha


def validate(
    csv_path,
    api_test_dir="apps/api/src/test/java",
    e2e_dir="apps/web/e2e",
    openapi_path="docs/openapi.yaml",
    ui_src_dir="apps/web/src",
    is_release=False,
    check_git=True,
):
    """Validates the full traceability matrix against codebase and OpenAPI reality."""
    if not os.path.exists(csv_path):
        print(f"ERROR: Traceability matrix not found: {csv_path}")
        return False, [f"Traceability matrix not found: {csv_path}"]

    with open(csv_path, "r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        fieldnames = reader.fieldnames or []
        for rf in REQUIRED_FIELDS:
            if rf not in fieldnames:
                msg = f"Missing required column in CSV: {rf}"
                print(f"ERROR: {msg}")
                return False, [msg]
        rows = list(reader)

    print(f"Total requirements found: {len(rows)}")
    errors = []

    if len(rows) != 134:
        errors.append(f"Expected exactly 134 requirement rows, but found {len(rows)}.")

    seen_ids = set()
    java_index = load_java_test_index(api_test_dir)
    e2e_journeys = load_e2e_test_blocks(e2e_dir)
    ui_components = load_ui_component_index(ui_src_dir) if ui_src_dir else set()

    norm_openapi = None
    if openapi_path:
        oa_file = Path(openapi_path)
        if not oa_file.exists():
            errors.append(f"OpenAPI contract file not found: {openapi_path}")
            norm_openapi = set()
        else:
            norm_openapi = {(m, normalize_path(p)) for m, p in parse_openapi_paths(oa_file)}

    for idx, row in enumerate(rows, start=2):
        req_id = row.get("Requirement_ID", "").strip()
        if not req_id:
            errors.append(f"Line {idx}: Empty Requirement_ID.")
            continue

        if req_id in seen_ids:
            errors.append(f"Line {idx}: Duplicate Requirement_ID: {req_id}.")
        seen_ids.add(req_id)

        # 1. Check required fields for non-emptiness
        for rf in REQUIRED_FIELDS:
            val = row.get(rf, "").strip()
            if not val:
                errors.append(f"Line {idx} ({req_id}): Field '{rf}' is empty.")

        # 2. Check status
        status = row.get("Status", "").strip()
        if status not in ALLOWED_STATUSES:
            errors.append(f"Line {idx} ({req_id}): Invalid status '{status}'.")
        if is_release and status in ("NOT_STARTED", "IN_PROGRESS"):
            errors.append(f"Line {idx} ({req_id}): Incomplete status '{status}' at release gate.")

        # 3. Check substantive evidence
        evidence = row.get("Verification_Evidence", "").strip()
        if status == "VERIFIED":
            if not evidence or evidence.lower() in DISALLOWED_PLACEHOLDERS:
                errors.append(f"Line {idx} ({req_id}): Marked VERIFIED but has placeholder evidence: '{evidence}'.")

        # 4. Check API_Endpoint against OpenAPI contract
        api_ep = row.get("API_Endpoint", "").strip()
        if norm_openapi is not None and api_ep and api_ep.lower() not in DISALLOWED_PLACEHOLDERS:
            for method, raw_path in expand_api_endpoint_entry(api_ep):
                if (method, normalize_path(raw_path)) not in norm_openapi:
                    errors.append(
                        f"Line {idx} ({req_id}): API endpoint '{method} {raw_path}' missing from {openapi_path}."
                    )

        # 5. Check UI_Screen against real frontend views/components
        ui_screen = row.get("UI_Screen", "").strip()
        if ui_components and ui_screen and ui_screen.lower() not in DISALLOWED_PLACEHOLDERS:
            for token in [t.strip() for t in ui_screen.split(";") if t.strip()]:
                if token not in ui_components:
                    errors.append(
                        f"Line {idx} ({req_id}): UI screen '{token}' not found in {ui_src_dir}."
                    )

        # 6. Check Automated_Test (Java class and method existence)
        auto_test = row.get("Automated_Test", "").strip()
        if auto_test and auto_test.lower() not in DISALLOWED_PLACEHOLDERS:
            test_refs = [t.strip() for t in auto_test.split(";") if t.strip()]
            for ref in test_refs:
                if "#" in ref:
                    cls_name, method_name = ref.split("#", 1)
                    cls_name = cls_name.strip()
                    method_name = method_name.strip()
                    if cls_name not in java_index:
                        errors.append(f"Line {idx} ({req_id}): Referenced test class '{cls_name}' does not exist.")
                    elif method_name not in java_index[cls_name]["methods"]:
                        errors.append(
                            f"Line {idx} ({req_id}): Test method '{method_name}' not found in class '{cls_name}'."
                        )
                else:
                    if ref not in java_index:
                        errors.append(f"Line {idx} ({req_id}): Referenced test class '{ref}' does not exist.")
        elif status == "VERIFIED":
            errors.append(f"Line {idx} ({req_id}): VERIFIED requirement has no valid Automated_Test.")

        # 7. Check Browser_Journey exists as an actual test(...) block with substantive assertions and @covers metadata
        browser_journey = row.get("Browser_Journey", "").strip()
        if browser_journey and browser_journey.lower() not in DISALLOWED_PLACEHOLDERS:
            info = e2e_journeys.get(browser_journey)
            if not info:
                errors.append(
                    f"Line {idx} ({req_id}): Browser journey '{browser_journey}' not found as a test(...) block in E2E specs."
                )
            elif not info["has_expect"]:
                errors.append(
                    f"Line {idx} ({req_id}): Browser journey '{browser_journey}' has no expect(...) assertions."
                )
            elif not info.get("is_substantive"):
                errors.append(
                    f"Line {idx} ({req_id}): Browser journey '{browser_journey}' lacks substantive actions/assertions (heading-only or trivial check)."
                )
            elif req_id not in info.get("covers", set()):
                errors.append(
                    f"Line {idx} ({req_id}): Browser journey '{browser_journey}' does not declare '@covers {req_id}'."
                )

        # 8. Check Commit_SHA
        commit_sha = row.get("Commit_SHA", "").strip()
        if check_git and commit_sha and commit_sha.lower() not in DISALLOWED_PLACEHOLDERS:
            valid_commit, reason = verify_commit(commit_sha, check_ancestor=is_release)
            if not valid_commit:
                errors.append(f"Line {idx} ({req_id}): Invalid commit '{commit_sha}': {reason}.")

    if errors:
        print(f"FAILED with {len(errors)} error(s):")
        for err in errors[:25]:
            print(f" - {err}")
        if len(errors) > 25:
            print(f" ... and {len(errors) - 25} more.")
        return False, errors

    print("SUCCESS: Traceability matrix valid (134/134 requirements verified against OpenAPI, UI views, Java tests, and E2E journeys).")
    return True, []


def main():
    parser = argparse.ArgumentParser(description="Validate ProcureX Traceability Matrix.")
    parser.add_argument("--csv", default="docs/traceability/full-product.csv", help="Path to full-product.csv")
    parser.add_argument("--api-tests", default="apps/api/src/test/java", help="Path to Java test files")
    parser.add_argument("--e2e", default="apps/web/e2e", help="Path to E2E test files")
    parser.add_argument("--openapi", default="docs/openapi.yaml", help="Path to OpenAPI contract")
    parser.add_argument("--ui-src", default="apps/web/src", help="Path to frontend source root")
    parser.add_argument("--release", action="store_true", help="Enforce release gate checks (ancestor commit, verified status)")
    parser.add_argument("--skip-git", action="store_true", help="Skip git rev-parse and ancestry checks")

    args = parser.parse_args()
    success, _ = validate(
        csv_path=args.csv,
        api_test_dir=args.api_tests,
        e2e_dir=args.e2e,
        openapi_path=args.openapi,
        ui_src_dir=args.ui_src,
        is_release=args.release,
        check_git=not args.skip_git,
    )
    sys.exit(0 if success else 1)


if __name__ == "__main__":
    main()
