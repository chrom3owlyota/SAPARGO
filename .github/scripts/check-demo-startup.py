import contextlib
import http.cookiejar
import json
import os
from pathlib import Path
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid


ROOT = Path(__file__).resolve().parents[2]
JAR = next((ROOT / "target").glob("sapargo-*.jar"))
DB_URL = urllib.parse.urlsplit(os.environ["DB_URL"].removeprefix("jdbc:"))
BASE_URL = "http://127.0.0.1:18081"
ACCOUNTS = ["driver1@demo.test", "driver2@demo.test", "client1@demo.test", "client2@demo.test"]
EXPECTED = {"users": 4, "vehicles": 2, "trips": 3, "cargo_requests": 2, "parcel_orders": 2,
            "ride_requests": 2, "passenger_requests": 1, "parcel_requests": 1, "cargo_offers": 1,
            "free_transports": 5, "free_transport_requests": 5}
CHANGED_PASSWORD = "$2b$12$WKxzYlST8Ly7CKwb73Cmlu9gMWexfI1lXv/gcjnWETz0MqEiQ4Dcy"


def sql(database, statement):
    env = {**os.environ, "PGPASSWORD": os.environ["DB_PASSWORD"]}
    result = subprocess.run(
        ["psql", "-X", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-h", DB_URL.hostname,
         "-p", str(DB_URL.port or 5432), "-U", os.environ["DB_USERNAME"], "-d", database],
        input=statement, text=True, capture_output=True, env=env, timeout=20)
    if result.returncode:
        raise RuntimeError(result.stderr)
    return result.stdout.strip()


def counts(database):
    fields = ",".join(f"'{table}', (SELECT count(*) FROM {table})" for table in EXPECTED)
    return json.loads(sql(database, f"SELECT json_build_object({fields});"))


@contextlib.contextmanager
def application(database, profile=None):
    env = dict(os.environ)
    for key in ("SPRING_PROFILES_ACTIVE", "SPRING_PROFILES_DEFAULT"):
        env.pop(key, None)
    env["DB_URL"] = "jdbc:" + DB_URL._replace(path="/" + database).geturl()
    command = ["java", "-jar", str(JAR), "--server.address=127.0.0.1", "--server.port=18081"]
    if profile:
        command.append("--spring.profiles.active=" + profile)
    log = ROOT / "target" / f"demo-startup-{profile or 'default'}.log"
    with log.open("w") as output:
        process = subprocess.Popen(command, cwd=ROOT, env=env, stdout=output, stderr=subprocess.STDOUT)
        try:
            deadline = time.monotonic() + 90
            while time.monotonic() < deadline and process.poll() is None:
                try:
                    with urllib.request.urlopen(BASE_URL + "/api/csrf", timeout=2):
                        break
                except (urllib.error.URLError, TimeoutError):
                    time.sleep(0.5)
            else:
                raise RuntimeError(f"Application did not start: {profile or 'default'}")
            yield
        except Exception:
            print("\n".join(log.read_text().splitlines()[-80:]), flush=True)
            raise
        finally:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=5)


def login(email, password):
    browser = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    with browser.open(BASE_URL + "/api/csrf", timeout=5) as response:
        csrf = json.load(response)
    request = urllib.request.Request(BASE_URL + "/api/auth/login",
        data=urllib.parse.urlencode({"email": email, "password": password}).encode(),
        headers={"Content-Type": "application/x-www-form-urlencoded", csrf["headerName"]: csrf["token"]})
    with browser.open(request, timeout=5) as response:
        assert response.status == 204, f"Login failed for {email}"
    with browser.open(BASE_URL + "/api/account", timeout=5) as response:
        assert json.load(response)["email"] == email, f"Wrong account after login: {email}"


def edited_rows(database):
    user = sql(database, "SELECT row_to_json(u) FROM users u WHERE email='driver1@demo.test';")
    trip = sql(database, "SELECT row_to_json(t) FROM trips t WHERE id='ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc';")
    return json.loads(user), json.loads(trip)


def main():
    if DB_URL.hostname not in ("localhost", "127.0.0.1", "::1"):
        raise RuntimeError("Demo startup checks require a local test PostgreSQL server")
    emails = ",".join(f"'{email}'" for email in ACCOUNTS)
    assert sql(DB_URL.path.lstrip("/"), f"SELECT count(*) FROM users WHERE email IN ({emails});") == "0", \
        "Java tests must not seed demo accounts"
    print("Test database: no demo accounts", flush=True)
    prefix = "sapargo_demo_check_" + uuid.uuid4().hex[:12]
    created = []
    try:
        for suffix in ("demo", "prod"):
            database = prefix + "_" + suffix
            sql("postgres", f'CREATE DATABASE "{database}";')
            created.append(database)
        demo, prod = created
        with application(demo):
            assert counts(demo) == EXPECTED, "Default startup did not create the expected demo records"
            for email in ACCOUNTS:
                login(email, "qwer")
        print("Default startup: demo records and all four logins passed", flush=True)

        sql(demo, f"UPDATE users SET name='Changed demo name', password='{CHANGED_PASSWORD}' "
                  "WHERE email='driver1@demo.test'; "
                  "UPDATE trips SET comment='Changed demo publication', departure_at=CURRENT_TIMESTAMP + interval '30 days' "
                  "WHERE id='ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc';")
        before = edited_rows(demo)
        with application(demo, "mentor"):
            assert counts(demo) == EXPECTED, "Restart duplicated demo records"
            assert edited_rows(demo) == before, "Restart reset existing demo data"
            login("driver1@demo.test", "changed-demo-pass")
        print("Mentor restart: existing name, password, publication and date preserved", flush=True)

        with application(prod, "prod"):
            assert counts(prod) == dict.fromkeys(EXPECTED, 0), "Production profile seeded demo data"
        print("Production startup: schema created without demo records", flush=True)
    finally:
        for database in reversed(created):
            sql("postgres", f'DROP DATABASE "{database}" WITH (FORCE);')


if __name__ == "__main__":
    main()
