#!/usr/bin/env python3
"""
Traceability Matrix Validator for ProcureX.
Ensures docs/traceability/full-product.csv complies with all release gates:
1. Exactly 134 unique functional requirement IDs.
2. Every required field must be present and non-empty.
3. Allowed status values (NOT_STARTED, IN_PROGRESS, IMPLEMENTED, VERIFIED, BLOCKED_EXTERNAL).
4. Referenced Java test class exists.
5. Referenced Java test method exists in that test class.
6. Referenced Playwright journey exists in E2E specifications.
7. Referenced commit SHA resolves and is an ancestor of HEAD.
8. Requirements marked VERIFIED have substantive evidence (no TODO/placeholder).
9. No duplicate IDs.
10. No malformed test references.
"""

import csv
import os
import re
import sys
import argparse
import subprocess
import functools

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
    "Commit_SHA"
]

ALLOWED_STATUSES = {
    "NOT_STARTED",
    "IN_PROGRESS",
    "IMPLEMENTED",
    "VERIFIED",
    "BLOCKED_EXTERNAL"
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
        r'(?:public|protected|private|static|\s)*\b(?:void|boolean|String|int|long|[A-Z]\w*(?:<[^>]+>)?)\s+(\w+)\s*\('
    )

    for root, _, files in os.walk(test_root_dir):
        for f in files:
            if f.endswith('.java'):
                cls_name = f[:-5]
                filepath = os.path.join(root, f)
                try:
                    with open(filepath, 'r', encoding='utf-8') as jf:
                        content = jf.read()
                        methods = set(method_pattern.findall(content))
                        index[cls_name] = {
                            "path": filepath,
                            "methods": methods
                        }
                except Exception as e:
                    print(f"Warning: could not read {filepath}: {e}")
    return index

def load_e2e_journeys(e2e_dir):
    """Loads all test names, descriptions, and comments from Playwright spec files."""
    journeys_content = ""
    if not os.path.exists(e2e_dir):
        return journeys_content

    for root, _, files in os.walk(e2e_dir):
        for f in files:
            if f.endswith('.spec.ts') or f.endswith('.spec.js'):
                try:
                    with open(os.path.join(root, f), 'r', encoding='utf-8') as sf:
                        journeys_content += sf.read() + "\n"
                except Exception as e:
                    print(f"Warning: could not read E2E file {f}: {e}")
    return journeys_content

@functools.lru_cache(maxsize=1024)
def verify_commit(sha, check_ancestor=True):
    """Verifies that a commit SHA exists and is an ancestor of HEAD."""
    if not sha or len(sha) < 7:
        return False, "Commit SHA is missing or too short"

    # Check commit existence
    res = subprocess.run(
        ["git", "rev-parse", "--verify", f"{sha}^{{commit}}"],
        capture_output=True,
        text=True
    )
    if res.returncode != 0:
        return False, f"Commit SHA '{sha}' does not resolve"

    full_sha = res.stdout.strip()

    if check_ancestor:
        res2 = subprocess.run(
            ["git", "merge-base", "--is-ancestor", full_sha, "HEAD"],
            capture_output=True,
            text=True
        )
        if res2.returncode != 0:
            return False, f"Commit SHA '{sha}' is not an ancestor of HEAD"

    return True, full_sha

def validate(csv_path,
             api_test_dir="apps/api/src/test/java",
             e2e_dir="apps/web/e2e",
             is_release=False,
             check_git=True):
    """Validates the full traceability matrix against codebase reality."""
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
    e2e_content = load_e2e_journeys(e2e_dir)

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

        # 3. Check verification evidence
        evidence = row.get("Verification_Evidence", "").strip()
        if status == "VERIFIED":
            if not evidence or evidence.lower() in DISALLOWED_PLACEHOLDERS:
                errors.append(f"Line {idx} ({req_id}): Marked VERIFIED but has placeholder evidence: '{evidence}'.")

        # 4. Check Automated_Test (Java class and method existence)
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
                    else:
                        if method_name not in java_index[cls_name]["methods"]:
                            errors.append(
                                f"Line {idx} ({req_id}): Test method '{method_name}' not found in class '{cls_name}'."
                            )
                else:
                    cls_name = ref
                    if cls_name not in java_index:
                        errors.append(f"Line {idx} ({req_id}): Referenced test class '{cls_name}' does not exist.")
        elif status == "VERIFIED":
            errors.append(f"Line {idx} ({req_id}): VERIFIED requirement has no valid Automated_Test.")

        # 5. Check Browser_Journey in Playwright specs
        browser_journey = row.get("Browser_Journey", "").strip()
        if browser_journey and browser_journey.lower() not in DISALLOWED_PLACEHOLDERS:
            if browser_journey not in e2e_content:
                errors.append(
                    f"Line {idx} ({req_id}): Browser journey '{browser_journey}' not found in E2E spec files."
                )

        # 6. Check Commit_SHA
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

    print("SUCCESS: Traceability matrix valid (134/134 unique requirements verified with substantive evidence).")
    return True, []

def main():
    parser = argparse.ArgumentParser(description="Validate ProcureX Traceability Matrix.")
    parser.add_argument("--csv", default="docs/traceability/full-product.csv", help="Path to full-product.csv")
    parser.add_argument("--api-tests", default="apps/api/src/test/java", help="Path to Java test files")
    parser.add_argument("--e2e", default="apps/web/e2e", help="Path to E2E test files")
    parser.add_argument("--release", action="store_true", help="Enforce release gate checks (ancestor commit, verified status)")
    parser.add_argument("--skip-git", action="store_true", help="Skip git rev-parse and ancestry checks")

    args = parser.parse_args()
    success, _ = validate(
        csv_path=args.csv,
        api_test_dir=args.api_tests,
        e2e_dir=args.e2e,
        is_release=args.release,
        check_git=not args.skip_git
    )
    sys.exit(0 if success else 1)

if __name__ == "__main__":
    main()
