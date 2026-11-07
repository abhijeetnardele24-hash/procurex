import os
import sys
import tempfile
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from scripts.check_four_roles import check_role_enum, ALLOWED_ROLES

def test_check_role_enum_valid():
    with tempfile.NamedTemporaryFile("w", delete=False, suffix=".java") as f:
        f.write("""
package com.procurex.identity.domain;

public enum Role {
    ADMINISTRATOR,
    REQUESTER,
    APPROVER,
    VENDOR_USER
}
""")
        temp_path = f.name
    try:
        errors = check_role_enum(temp_path)
        assert errors == []
    finally:
        os.remove(temp_path)

def test_check_role_enum_invalid():
    with tempfile.NamedTemporaryFile("w", delete=False, suffix=".java") as f:
        f.write("""
package com.procurex.identity.domain;

public enum Role {
    ADMINISTRATOR,
    REQUESTER,
    APPROVER,
    VENDOR_USER,
    BUYER
}
""")
        temp_path = f.name
    try:
        errors = check_role_enum(temp_path)
        assert len(errors) > 0
        assert any("BUYER" in e for e in errors)
    finally:
        os.remove(temp_path)

def test_real_role_enum():
    real_path = os.path.join("apps", "api", "src", "main", "java", "com", "procurex", "identity", "domain", "Role.java")
    errors = check_role_enum(real_path)
    assert errors == []

