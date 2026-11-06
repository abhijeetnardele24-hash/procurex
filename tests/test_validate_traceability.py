import os
import sys
import csv
import tempfile
import pytest
import subprocess

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from scripts.validate_traceability import validate, REQUIRED_FIELDS

@pytest.fixture
def temp_environment():
    """Sets up a temporary directory with mock Java tests, E2E specs, and git repo."""
    with tempfile.TemporaryDirectory() as tmpdir:
        api_test_dir = os.path.join(tmpdir, "api_tests")
        e2e_dir = os.path.join(tmpdir, "e2e")
        os.makedirs(api_test_dir, exist_ok=True)
        os.makedirs(e2e_dir, exist_ok=True)

        # Create sample Java test file
        sample_java = os.path.join(api_test_dir, "SampleIntegrationTest.java")
        with open(sample_java, "w", encoding="utf-8") as f:
            f.write("""
package com.procurex;
public class SampleIntegrationTest {
    public void testExistingMethod() {}
    void testAnotherMethod() {}
}
""")

        # Create sample E2E spec file
        sample_e2e = os.path.join(e2e_dir, "test.spec.ts")
        with open(sample_e2e, "w", encoding="utf-8") as f:
            f.write("""
// Journey01_Authentication
test('Journey01_Authentication: test flow', async () => {});
""")

        # Get a real valid commit SHA from HEAD
        head_sha = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()

        yield {
            "tmpdir": tmpdir,
            "api_test_dir": api_test_dir,
            "e2e_dir": e2e_dir,
            "head_sha": head_sha
        }

def make_csv(path, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=REQUIRED_FIELDS)
        writer.writeheader()
        for r in rows:
            writer.writerow(r)

def create_valid_row(req_id, head_sha):
    return {
        "Requirement_ID": req_id,
        "Category": "Authentication",
        "SRS_Title": f"Title for {req_id}",
        "SRS_Section": "6.1",
        "Product_Module": "identity",
        "Database_Entities": "users",
        "API_Endpoint": "POST /api/v1/auth/login",
        "UI_Screen": "LoginPage",
        "Automated_Test": "SampleIntegrationTest#testExistingMethod",
        "Browser_Journey": "Journey01_Authentication",
        "Status": "VERIFIED",
        "Verification_Evidence": "Passes integration test with positive credentials",
        "Commit_SHA": head_sha
    }

def test_missing_class(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Automated_Test"] = "NonExistentTestClass#testMethod"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Referenced test class 'NonExistentTestClass' does not exist" in e for e in errors)

def test_missing_method(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Automated_Test"] = "SampleIntegrationTest#testNonExistentMethod"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Test method 'testNonExistentMethod' not found in class 'SampleIntegrationTest'" in e for e in errors)

def test_duplicate_id(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[1]["Requirement_ID"] = rows[0]["Requirement_ID"]
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Duplicate Requirement_ID" in e for e in errors)

def test_missing_playwright_journey(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Browser_Journey"] = "Journey99_NonExistentJourney"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Browser journey 'Journey99_NonExistentJourney' not found" in e for e in errors)

def test_invalid_commit(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Commit_SHA"] = "0000000000000000000000000000000000000000"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Invalid commit '0000000000000000000000000000000000000000'" in e for e in errors)

def test_non_ancestor_commit(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    # In release mode, an arbitrary SHA that isn't an ancestor fails
    # We can create a dummy commit on an orphaned branch or use an invalid ancestor
    rows[0]["Commit_SHA"] = "ffffffffffffffffffffffffffffffffffffffff"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Invalid commit 'ffffffffffffffffffffffffffffffffffffffff'" in e for e in errors)

def test_verified_row_without_evidence(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Verification_Evidence"] = "TODO"
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert not success
    assert any("Marked VERIFIED but has placeholder evidence" in e for e in errors)

def test_correct_134_row_matrix(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    make_csv(csv_file, rows)

    success, errors = validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        is_release=True,
        check_git=True
    )
    assert success
    assert len(errors) == 0
