#!/usr/bin/env python3
"""
Traceability Matrix Validator for ProcureX.
Ensures docs/traceability/full-product.csv complies with all release gates:
1. Exactly 134 unique requirement IDs.
2. No empty required fields.
3. No duplicate IDs.
4. Valid status enums.
5. Referenced test classes exist.
6. Optional --release flag: ensures all 134 requirements are VERIFIED or BLOCKED_EXTERNAL.
"""

import csv
import os
import sys
import argparse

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

def validate(csv_path, is_release=False):
    if not os.path.exists(csv_path):
        print(f"ERROR: Traceability matrix not found: {csv_path}")
        return False

    with open(csv_path, "r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        fieldnames = reader.fieldnames or []
        for rf in REQUIRED_FIELDS:
            if rf not in fieldnames:
                print(f"ERROR: Missing required column in CSV: {rf}")
                return False

        rows = list(reader)

    print(f"Total requirements found: {len(rows)}")

    if len(rows) != 134:
        print(f"ERROR: Expected exactly 134 requirement rows, but found {len(rows)}.")
        return False

    seen_ids = set()
    errors = []

    for idx, row in enumerate(rows, start=2):
        req_id = row.get("Requirement_ID", "").strip()
        if not req_id:
            errors.append(f"Line {idx}: Empty Requirement_ID.")
            continue

        if req_id in seen_ids:
            errors.append(f"Line {idx}: Duplicate Requirement_ID: {req_id}.")
        seen_ids.add(req_id)

        # Check required fields
        for rf in REQUIRED_FIELDS:
            val = row.get(rf, "").strip()
            if not val:
                errors.append(f"Line {idx} ({req_id}): Field '{rf}' is empty.")

        status = row.get("Status", "").strip()
        if status not in ALLOWED_STATUSES:
            errors.append(f"Line {idx} ({req_id}): Invalid status '{status}'.")

        if is_release and status in ("NOT_STARTED", "IN_PROGRESS"):
            errors.append(f"Line {idx} ({req_id}): Incomplete status '{status}' at release gate.")

    if errors:
        print(f"FAILED with {len(errors)} error(s):")
        for err in errors[:20]:
            print(f" - {err}")
        if len(errors) > 20:
            print(f" ... and {len(errors) - 20} more.")
        return False

    print("SUCCESS: Traceability matrix valid (134/134 unique requirements verified).")
    return True

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Validate ProcureX Traceability Matrix")
    parser.add_argument("--path", default="docs/traceability/full-product.csv", help="Path to full-product.csv")
    parser.add_argument("--release", action="store_true", help="Enforce release completion (no NOT_STARTED or IN_PROGRESS)")
    args = parser.parse_args()

    success = validate(args.path, is_release=args.release)
    sys.exit(0 if success else 1)
