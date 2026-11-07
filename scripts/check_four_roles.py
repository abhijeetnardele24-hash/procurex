#!/usr/bin/env python3
"""
check_four_roles.py - Enforce ProcureX 4-Role Architecture

Verifies that the entire active system uses ONLY the 4 canonical roles:
- ADMINISTRATOR
- REQUESTER
- APPROVER
- VENDOR_USER

Historical database migrations and retired test fixtures are excluded,
but active domain models, security checks, controllers, and views must
only authorize against the 4 permanent roles.
"""

import os
import re
import sys

ALLOWED_ROLES = {"ADMINISTRATOR", "REQUESTER", "APPROVER", "VENDOR_USER"}
DEPRECATED_ROLES = {
    "BUYER", "FINANCE_APPROVER", "DEPARTMENT_APPROVER", "EXECUTIVE_APPROVER",
    "AUDITOR", "CATALOG_MANAGER", "SECURITY_ADMIN", "PROCUREMENT_MANAGER",
    "PROCUREMENT_OFFICER", "SYSTEM_ADMIN", "ORG_ADMIN"
}

def check_role_enum(enum_path):
    errors = []
    if not os.path.exists(enum_path):
        return [f"Role enum file not found: {enum_path}"]
    with open(enum_path, "r", encoding="utf-8") as f:
        content = f.read()

    # Extract enum constants
    match = re.search(r"public enum Role\s*\{([^}]+)\}", content)
    if not match:
        return [f"Could not parse Role enum in {enum_path}"]

    constants = [c.strip().split("(")[0].strip() for c in match.group(1).split(",") if c.strip()]
    for c in constants:
        if c not in ALLOWED_ROLES:
            errors.append(f"Forbidden role constant in Role.java: {c}")

    if set(constants) != ALLOWED_ROLES:
        errors.append(f"Role enum constants {set(constants)} do not match allowed {ALLOWED_ROLES}")

    return errors

def scan_directory(base_dir, file_exts, pattern, ignore_files=None):
    errors = []
    if ignore_files is None:
        ignore_files = set()

    for root, _, files in os.walk(base_dir):
        for f in files:
            if f in ignore_files or any(f.endswith(ext) for ext in [".sql", ".md", ".json", ".lock"]):
                continue
            if any(f.endswith(ext) for ext in file_exts):
                filepath = os.path.join(root, f)
                with open(filepath, "r", encoding="utf-8", errors="ignore") as file:
                    for line_no, line in enumerate(file, 1):
                        for m in pattern.finditer(line):
                            found_role = m.group(1)
                            if found_role in DEPRECATED_ROLES:
                                errors.append(f"{filepath}:{line_no}: Found deprecated role '{found_role}'")
    return errors

def main():
    root_dir = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
    api_dir = os.path.join(root_dir, "apps", "api", "src", "main", "java")
    web_dir = os.path.join(root_dir, "apps", "web", "src")
    role_java = os.path.join(api_dir, "com", "procurex", "identity", "domain", "Role.java")

    errors = []

    # 1. Check Role.java
    enum_errors = check_role_enum(role_java)
    errors.extend(enum_errors)

    # 2. Check Java active source code
    role_pattern = re.compile(r"\bRole\.(\w+)\b|has(?:Role|Authority)\(['\"](?:ROLE_)?(\w+)['\"]\)")
    for root, _, files in os.walk(api_dir):
        for f in files:
            if f.endswith(".java") and f != "Role.java":
                filepath = os.path.join(root, f)
                with open(filepath, "r", encoding="utf-8", errors="ignore") as jf:
                    for line_no, line in enumerate(jf, 1):
                        for match in role_pattern.finditer(line):
                            role_val = match.group(1) or match.group(2)
                            if role_val and role_val not in ALLOWED_ROLES:
                                errors.append(f"{filepath}:{line_no}: Unauthorized role '{role_val}' used in backend")

    # 3. Check Web active source code
    web_role_pattern = re.compile(r"allowedRoles\s*=\s*\{\[([^\]]+)\]\}|hasRole\(['\"](\w+)['\"]\)")
    for root, _, files in os.walk(web_dir):
        for f in files:
            if f.endswith(".tsx") or f.endswith(".ts"):
                # Exclude legacy label formatting helper
                if f in ("roles.ts", "roles.test.ts"):
                    continue
                filepath = os.path.join(root, f)
                with open(filepath, "r", encoding="utf-8", errors="ignore") as tf:
                    for line_no, line in enumerate(tf, 1):
                        for match in web_role_pattern.finditer(line):
                            if match.group(1):
                                roles = [r.strip().strip("'\"") for r in match.group(1).split(",") if r.strip()]
                                for r in roles:
                                    if r not in ALLOWED_ROLES:
                                        errors.append(f"{filepath}:{line_no}: Unauthorized role '{r}' in web view")
                            elif match.group(2):
                                r = match.group(2)
                                if r not in ALLOWED_ROLES:
                                    errors.append(f"{filepath}:{line_no}: Unauthorized role '{r}' in hasRole check")

    if errors:
        print(f"FAILED: Found {len(errors)} four-role enforcement violation(s):")
        for err in errors:
            print(f" - {err}")
        sys.exit(1)

    print(f"SUCCESS: 4-role architecture strictly enforced. Only {sorted(ALLOWED_ROLES)} are in active use.")
    sys.exit(0)

if __name__ == "__main__":
    main()

