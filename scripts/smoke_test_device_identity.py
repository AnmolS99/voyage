#!/usr/bin/env python3
"""Smoke-test the device-credential sign-up flow against a Supabase project.

Signs up a throwaway device user with a display name, signs in again as a
second device, refreshes both sessions in turn, checks the profile and a
rename, the hook's rejections and delete_my_data, and leaves no user behind.

    python3 scripts/smoke_test_device_identity.py <api-url> <publishable-key>
"""
import json
import secrets
import sys
import urllib.error
import urllib.request
import uuid

API, KEY = sys.argv[1].rstrip("/"), sys.argv[2]


def call(method, path, body=None, token=None):
    request = urllib.request.Request(
        API + path, method=method, data=json.dumps(body).encode() if body is not None else None)
    request.add_header("apikey", KEY)
    request.add_header("Content-Type", "application/json")
    request.add_header("Authorization", f"Bearer {token or KEY}")
    try:
        with urllib.request.urlopen(request) as response:
            raw = response.read()
            return response.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as error:
        raw = error.read()
        return error.code, json.loads(raw) if raw else None


def check(label, ok, status):
    print(f"{'PASS' if ok else 'FAIL'}  {label} (HTTP {status})")
    if not ok:
        sys.exit(1)


def device_credential(display_name="Smoke Test"):
    return {
        "email": f"{uuid.uuid4()}@device.voyage.invalid",
        "password": secrets.token_hex(32),
        "data": {"display_name": display_name},
    }


def sign_in(credential):
    return call("POST", "/auth/v1/token?grant_type=password",
                {"email": credential["email"], "password": credential["password"]})


def refresh(session):
    return call("POST", "/auth/v1/token?grant_type=refresh_token", {"refresh_token": session["refresh_token"]})


credential = device_credential()
status, first = call("POST", "/auth/v1/signup", credential)
check("first device signs up and gets a session", status == 200 and "access_token" in first, status)
user_id = first["user"]["id"]
second = None

try:
    status, second = sign_in(credential)
    check("second device signs in as the same user", status == 200 and second["user"]["id"] == user_id, status)

    for round_ in (1, 2, 3):
        for name, session in (("first", first), ("second", second)):
            status, fresh = refresh(session)
            check(f"round {round_}: {name} device refreshes", status == 200, status)
            session.update(fresh)

    status, rows = call("GET", "/rest/v1/profiles?select=id,display_name", token=first["access_token"])
    check("the user sees only their profile, with the name they signed up with",
          status == 200 and rows == [{"id": user_id, "display_name": "Smoke Test"}], status)

    status, problem = call("POST", "/rest/v1/rpc/display_name_problem", {"name": "A"})
    check("anyone can ask what's wrong with a name", status == 200 and problem == "too_short", status)

    status, name = call("POST", "/rest/v1/rpc/set_display_name", {"name": " Renamed "}, token=second["access_token"])
    check("either device can rename the user", status == 200 and name == "Renamed", status)

    status, _ = call("POST", "/auth/v1/signup", device_credential(display_name="A"))
    check("a sign-up with a bad name is refused", status == 422, status)

    status, _ = call("POST", "/auth/v1/signup", {k: v for k, v in device_credential().items() if k != "data"})
    check("a sign-up without a name is refused", status == 422, status)

    status, _ = call("POST", "/auth/v1/signup", {"email": "someone@example.com", "password": secrets.token_hex(32)})
    check("a real email is refused", status == 403, status)

    status, _ = call("POST", "/auth/v1/signup", {**device_credential(), "password": "too-short"})
    check("a short password is refused", status == 422, status)

    status, _ = call("POST", "/rest/v1/rpc/delete_my_data", {})
    check("delete_my_data needs a signed-in user", status == 401, status)
finally:
    status, _ = call("POST", "/rest/v1/rpc/delete_my_data", {}, token=first["access_token"])
    check("delete_my_data removes the user", status == 204, status)

if second:
    status, _ = refresh(second)
    check("the other device's session ends", status == 400, status)

status, _ = sign_in(credential)
check("the credential no longer signs in", status == 400, status)
