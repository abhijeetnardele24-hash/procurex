#!/usr/bin/env python3
"""
ProcureX Hosted Live Deployment Smoke Test
Verifies the live Render deployment health and readiness.
"""

import sys
import json
import urllib.request
import urllib.error

BASE_URL = "https://procurex-app-6x4a.onrender.com"

def test_endpoint(name, url, expected_status=200):
    print(f"Testing {name}: {url}...")
    req = urllib.request.Request(
        url,
        headers={"User-Agent": "ProcureX-SmokeTest/1.0", "Accept": "*/*"}
    )
    expected = expected_status if isinstance(expected_status, (list, tuple, set)) else [expected_status]
    try:
        with urllib.request.urlopen(req, timeout=90) as resp:
            status = resp.getcode()
            body = resp.read().decode("utf-8", errors="replace")
            print(f"  -> Status {status} (Expected {expected_status})")
            if status not in expected:
                print(f"  FAIL: Expected status {expected_status}, got {status}")
                return False, body
            return True, body
    except urllib.error.HTTPError as e:
        print(f"  -> HTTP Error {e.code}: {e.reason}")
        body = e.read().decode("utf-8", errors="replace")
        if e.code in expected:
            return True, body
        return False, body
    except Exception as e:
        print(f"  -> Connection/Network Error: {e}")
        return False, str(e)

def main():
    print("==================================================")
    print("PROCUREX HOSTED ENVIRONMENT VERIFICATION")
    print(f"Target: {BASE_URL}")
    print("==================================================")

    # 1. Health readiness probe
    ok, body = test_endpoint("Actuator Health Readiness", f"{BASE_URL}/actuator/health/readiness")
    if not ok:
        print("FAIL: Actuator health readiness probe failed")
        sys.exit(1)
    try:
        data = json.loads(body)
        print(f"  Payload: {data}")
        if data.get("status") != "UP":
            print(f"FAIL: Readiness status is {data.get('status')}, expected UP")
            sys.exit(1)
    except json.JSONDecodeError:
        print("FAIL: Actuator readiness returned non-JSON response")
        sys.exit(1)

    # 2. Actuator liveness probe
    ok, body = test_endpoint("Actuator Health Liveness", f"{BASE_URL}/actuator/health/liveness")
    if not ok:
        print("FAIL: Actuator health liveness probe failed")
        sys.exit(1)

    # 3. Frontend root index.html
    ok, body = test_endpoint("SPA Root HTML", f"{BASE_URL}/")
    if not ok or "ProcureX" not in body:
        print("FAIL: SPA Root did not contain ProcureX title or markup")
        sys.exit(1)
    print("  -> SPA root contains valid application markup")

    # 4. Auth session check (unauthenticated should be 401 Unauthorized or 403 Forbidden, fail-closed)
    ok, body = test_endpoint("Unauthenticated /api/v1/auth/me", f"{BASE_URL}/api/v1/auth/me", expected_status=(401, 403))
    if not ok:
        print("FAIL: /api/v1/auth/me failed closed check")
        sys.exit(1)
    print("  -> Unauthenticated request correctly rejected with HTTP 401/403 (fail-closed)")

    print("\nSUCCESS: All live hosted endpoints verified healthy and operating securely.")

if __name__ == "__main__":
    main()
