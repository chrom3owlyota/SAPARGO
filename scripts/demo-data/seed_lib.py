"""Helpers for generating SaparGO demo data through the app API on a local instance."""
import json
import os
import uuid
from datetime import datetime, timedelta, timezone

import requests

BASE = os.environ.get("SEED_BASE", "http://localhost:8099")
TZ = timezone(timedelta(hours=6))
LOCAL_PASSWORD = "local-seed-only-1"  # local instance only, replaced by the demo hash before export
STATE = os.environ.get("SEED_STATE", os.path.join(os.path.dirname(os.path.abspath(__file__)), "state.json"))


class ApiError(Exception):
    pass


class Client:
    def __init__(self, email=None):
        self.s = requests.Session()
        self.email = email
        self.token = None

    def csrf(self):
        r = self.s.get(BASE + "/api/csrf")
        r.raise_for_status()
        self.token = r.json()["token"]

    def call(self, method, path, body=None, ok=(200, 201, 204), **params):
        if self.token is None:
            self.csrf()
        headers = {"X-CSRF-TOKEN": self.token}
        r = self.s.request(method, BASE + path, json=body, headers=headers, params=params or None)
        if r.status_code == 403 and "csrf" in r.text:
            self.csrf()
            r = self.s.request(method, BASE + path, json=body, headers={"X-CSRF-TOKEN": self.token},
                               params=params or None)
        if r.status_code not in ok:
            raise ApiError(f"{method} {path} -> {r.status_code} {r.text[:400]} body={json.dumps(body, ensure_ascii=False, default=str)[:300]}")
        return r.json() if r.content and r.headers.get("content-type", "").startswith("application/json") else None

    def get(self, path, **params):
        return self.call("GET", path, **params)

    def post(self, path, body=None, **kw):
        return self.call("POST", path, body, **kw)

    def put(self, path, body=None):
        return self.call("PUT", path, body)

    def register(self, body):
        res = self.post("/api/auth/register", body)
        self.csrf()
        return res

    def login(self, email, password=LOCAL_PASSWORD):
        self.csrf()
        r = self.s.post(BASE + "/api/auth/login", data={"email": email, "password": password},
                        headers={"X-CSRF-TOKEN": self.token})
        if r.status_code != 204:
            raise ApiError(f"login {email} -> {r.status_code} {r.text[:200]}")
        self.email = email
        self.csrf()


def at(day, hour, minute=0):
    """Local Bishkek time on 2026-12-<day>."""
    return datetime(2026, 12, day, hour, minute, tzinfo=TZ).isoformat()


def load_state():
    if os.path.exists(STATE):
        with open(STATE, encoding="utf-8") as f:
            return json.load(f)
    return {}


def save_state(state):
    with open(STATE, "w", encoding="utf-8") as f:
        json.dump(state, f, ensure_ascii=False, indent=1)


def rid():
    return str(uuid.uuid4())
