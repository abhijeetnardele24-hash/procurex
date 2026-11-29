import csv
import os
import subprocess
import sys
import tempfile
import pytest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from scripts.validate_traceability import REQUIRED_FIELDS, validate


@pytest.fixture
def temp_environment():
    """Sets up a temporary directory with mock Java tests, E2E specs, UI views, OpenAPI, and git repo."""
    with tempfile.TemporaryDirectory() as tmpdir:
        api_test_dir = os.path.join(tmpdir, "api_tests")
        e2e_dir = os.path.join(tmpdir, "e2e")
        ui_src_dir = os.path.join(tmpdir, "ui_src", "views")
        os.makedirs(api_test_dir, exist_ok=True)
        os.makedirs(e2e_dir, exist_ok=True)
        os.makedirs(ui_src_dir, exist_ok=True)

        with open(os.path.join(api_test_dir, "SampleIntegrationTest.java"), "w", encoding="utf-8") as f:
            f.write("""
package com.procurex;
public class SampleIntegrationTest {
    public void testExistingMethod() {}
    void testAnotherMethod() {}
}
""")

        with open(os.path.join(e2e_dir, "test.spec.ts"), "w", encoding="utf-8") as f:
            cov_tags = ", ".join(f"FR-TEST-{i:03d}" for i in range(1, 135))
            f.write(f"""
// Journey98_CommentOnly should NOT satisfy Browser_Journey
test('Journey01_Authentication: test flow', async ({{ page }}) => {{
    // @covers {cov_tags}
    await page.goto('/login');
    await expect(page.locator('main')).toContainText('Sign in');
}});
test('JourneyEmpty_NoAssert: empty test', async ({{ page }}) => {{
    // @covers FR-TEST-001
    await page.goto('/');
}});
test('JourneyHeadingOnly: trivial heading test', async ({{ page }}) => {{
    // @covers FR-TEST-001
    await expect(page.locator('h1')).toContainText('Dashboard');
}});
test('JourneyMissingCovers: real test without FR metadata', async ({{ page }}) => {{
    await page.goto('/login');
    await expect(page.locator('main')).toContainText('Sign in');
}});
""")

        with open(os.path.join(ui_src_dir, "LoginView.tsx"), "w", encoding="utf-8") as f:
            f.write("export const LoginView = () => null;\n")

        openapi_path = os.path.join(tmpdir, "openapi.yaml")
        with open(openapi_path, "w", encoding="utf-8") as f:
            f.write("""openapi: 3.0.3
paths:
  /api/v1/auth/login:
    post:
      summary: login
""")

        head_sha = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()

        yield {
            "tmpdir": tmpdir,
            "api_test_dir": api_test_dir,
            "e2e_dir": e2e_dir,
            "ui_src_dir": os.path.join(tmpdir, "ui_src"),
            "openapi_path": openapi_path,
            "head_sha": head_sha,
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
        "UI_Screen": "LoginView",
        "Automated_Test": "SampleIntegrationTest#testExistingMethod",
        "Browser_Journey": "Journey01_Authentication",
        "Status": "VERIFIED",
        "Verification_Evidence": "Passes integration test with positive credentials",
        "Commit_SHA": head_sha,
    }


def _run_val(env, csv_file):
    return validate(
        csv_file,
        api_test_dir=env["api_test_dir"],
        e2e_dir=env["e2e_dir"],
        openapi_path=env["openapi_path"],
        ui_src_dir=env["ui_src_dir"],
        is_release=True,
        check_git=True,
    )


def test_missing_class(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Automated_Test"] = "NonExistentTestClass#testMethod"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Referenced test class 'NonExistentTestClass' does not exist" in e for e in errors)


def test_missing_method(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Automated_Test"] = "SampleIntegrationTest#testNonExistentMethod"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Test method 'testNonExistentMethod' not found in class 'SampleIntegrationTest'" in e for e in errors)


def test_duplicate_id(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[1]["Requirement_ID"] = rows[0]["Requirement_ID"]
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Duplicate Requirement_ID" in e for e in errors)


def test_missing_playwright_journey_or_comment_only_or_no_expect(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Browser_Journey"] = "Journey98_CommentOnly"
    rows[1]["Browser_Journey"] = "JourneyEmpty_NoAssert"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Browser journey 'Journey98_CommentOnly' not found as a test(...) block" in e for e in errors)
    assert any("Browser journey 'JourneyEmpty_NoAssert' has no expect(...) assertions" in e for e in errors)


def test_heading_only_and_missing_covers_metadata_fail(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Browser_Journey"] = "JourneyHeadingOnly"
    rows[1]["Browser_Journey"] = "JourneyMissingCovers"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("lacks substantive actions/assertions" in e for e in errors)
    assert any("does not declare '@covers FR-TEST-002'" in e for e in errors)


def test_missing_openapi_endpoint_fails(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["API_Endpoint"] = "POST /api/v1/approval-tasks/{id}/decide"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("API endpoint 'POST /api/v1/approval-tasks/{id}/decide' missing" in e for e in errors)


def test_missing_ui_screen_fails(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["UI_Screen"] = "PhantomNonExistentModal"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("UI screen 'PhantomNonExistentModal' not found" in e for e in errors)


def test_invalid_commit(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Commit_SHA"] = "0000000000000000000000000000000000000000"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Invalid commit '0000000000000000000000000000000000000000'" in e for e in errors)


def test_non_ancestor_commit(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Commit_SHA"] = "ffffffffffffffffffffffffffffffffffffffff"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Invalid commit 'ffffffffffffffffffffffffffffffffffffffff'" in e for e in errors)


def test_verified_row_without_evidence(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    rows[0]["Verification_Evidence"] = "TODO"
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert not success
    assert any("Marked VERIFIED but has placeholder evidence" in e for e in errors)


def test_correct_134_row_matrix(temp_environment):
    env = temp_environment
    csv_file = os.path.join(env["tmpdir"], "test.csv")
    rows = [create_valid_row(f"FR-TEST-{i:03d}", env["head_sha"]) for i in range(1, 135)]
    make_csv(csv_file, rows)
    success, errors = _run_val(env, csv_file)
    assert success
    assert len(errors) == 0
