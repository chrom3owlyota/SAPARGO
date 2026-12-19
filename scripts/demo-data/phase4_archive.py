"""Phase 4: archive publications (10 per type) that depart within minutes, get agreed and then completed."""
import random
import os
import sys
import time
from datetime import datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from data import ANIMALS, CARGO, INTERCITY, PARCELS, REVIEWS  # noqa: E402
from phase2_listings import loc, session  # noqa: E402
from seed_lib import TZ, ApiError, load_state, save_state  # noqa: E402


def soon(minutes):
    return (datetime.now(TZ) + timedelta(minutes=minutes)).replace(second=0, microsecond=0)


def create(state):
    arch = state.setdefault("archive", [])
    if arch:
        return
    random.seed(44)
    for n in range(10):
        frm, to = INTERCITY[n % len(INTERCITY)]
        dep = soon(6 + n)
        driver = f"driver{n + 1:02d}"
        u = state["users"][driver]
        trip = session(state, driver).post("/api/trips", {
            "vehicleId": u["vehicleId"], "from": loc(frm), "to": loc(to), "departureAt": dep.isoformat(),
            "offeredSeats": min(3, u["seats"]), "allowsParcels": True, "allowsBaggage": True,
            "comment": "Архивная поездка", "pricePerPassenger": 500 + 50 * n, "contactMethod": "CALL", "parcelPrice": 300})
        clients = [f"client{(n * 2) % 30 + 1:02d}", f"client{(n * 2 + 1) % 30 + 1:02d}"]
        reqs = []
        for c in clients[: 1 + n % 2]:
            r = session(state, c).post(f"/api/trips/{trip['id']}/passenger-requests")
            session(state, driver).post(f"/api/passenger-requests/{r['id']}/confirm")
            reqs.append({"id": r["id"], "client": c})
        arch.append({"type": "trip", "id": trip["id"], "owner": driver, "cancel": n in (2, 6), "requests": reqs})

        # ride request accepted by a driver
        client = f"client{(n + 4) % 30 + 1:02d}"
        ride = session(state, client).post("/api/ride-requests", {
            "from": loc(to), "to": loc(frm), "departureAt": soon(7 + n).isoformat(), "passengers": 1, "baggage": True,
            "desiredPrice": 600, "comment": "Архивная заявка", "contactMethod": "CALL"})
        d2 = f"driver{(n + 5) % 20 + 1:02d}"
        offer = session(state, d2).post(f"/api/ride-requests/{ride['id']}/offers", {"price": 650, "comment": "Заберу вовремя."})
        session(state, client).post(f"/api/ride-offers/{offer['id']}/accept")
        arch.append({"type": "ride", "id": ride["id"], "owner": client, "driver": d2, "cancel": n in (3, 7)})

        # parcel order with accepted offer
        sender = f"client{(n + 11) % 30 + 1:02d}"
        cat, desc, weight, dims, _ = PARCELS[n % len(PARCELS)]
        pdep = soon(8 + n)
        parcel = session(state, sender).post("/api/parcel-orders", {
            "from": loc(frm), "to": loc(to), "category": cat, "description": desc, "weightKg": weight, "dimensions": dims,
            "date": pdep.date().isoformat(), "time": pdep.strftime("%H:%M"), "budget": 300, "contactMethod": "CALL",
            "recipient": {"type": "SENDER"}})
        d3 = f"driver{(n + 9) % 30 + 1:02d}"
        po = session(state, d3).post(f"/api/parcel-orders/{parcel['id']}/offers",
                                     {"price": 300, "pickupAt": pdep.isoformat(), "comment": "Передам лично."})
        session(state, sender).post(f"/api/parcel-offers/{po['id']}/accept")
        arch.append({"type": "parcel", "id": parcel["id"], "owner": sender, "driver": d3, "cancel": n == 4})

        # cargo and animal requests with accepted offer from a matching vehicle
        for kind, path, spec in (("cargo", "/api/cargo-requests", CARGO[n % len(CARGO)]),
                                 ("animal", "/api/animal-requests", ANIMALS[n % len(ANIMALS)])):
            client = f"client{(n + (17 if kind == 'cargo' else 23)) % 30 + 1:02d}"
            vt = spec[1] if kind == "cargo" else spec[2]
            drivers = [k for k, v in state["users"].items() if v.get("vehicleType") == vt]
            if kind == "cargo":
                body = {"from": loc(frm), "to": loc(to), "departureAt": soon(9 + n).isoformat(), "cargoType": spec[0],
                        "vehicleType": vt, "weightKg": spec[2], "dimensions": spec[3], "budget": 3000, "loaders": 1,
                        "contactMethod": "CALL", "serviceCategory": spec[4]}
            else:
                body = {"from": loc(frm), "to": loc(to), "departureAt": soon(9 + n).isoformat(), "animalType": spec[0],
                        "animalCount": spec[1], "vehicleType": vt, "budget": 4000, "comment": spec[3],
                        "recipient": {"type": "SENDER"}, "contactMethod": "CALL"}
            listing = session(state, client).post(path, body)
            d4 = drivers[n % len(drivers)]
            o = session(state, d4).post(f"/api/cargo-requests/{listing['id']}/offers", {"price": 3200, "comment": "Приеду заранее."})
            session(state, client).post(f"/api/cargo-offers/{o['id']}/accept")
            arch.append({"type": kind, "id": listing["id"], "owner": client, "driver": d4, "cancel": n == 5})

        # free transport with an accepted request
        fd = f"driver{21 + n % 10:02d}"
        start = soon(6 + n)
        free = session(state, fd).post("/api/free-transports", {
            "mode": "ROUTE", "from": loc(frm), "to": loc(to), "area": None, "availableFrom": start.isoformat(),
            "availableUntil": (start + timedelta(hours=3)).isoformat(), "conditions": "Архивный рейс",
            "priceUnit": "PER_TRIP", "price": 2500, "contactMethod": "CALL", "allowsPets": False})
        fc = f"client{(n + 27) % 30 + 1:02d}"
        fr = session(state, fc).post(f"/api/free-transports/{free['id']}/requests",
                                     {"date": start.date().isoformat(), "description": "Перевезти холодильник", "comment": None})
        session(state, fd).post(f"/api/free-transport-requests/{fr['id']}/accept", {"agreedPrice": 2500})
        arch.append({"type": "free", "id": free["id"], "request": fr["id"], "owner": fd, "client": fc, "cancel": n == 8})
        save_state(state)
    print("archive created", len(arch), "last departure", soon(20).isoformat())


def finish(state):
    arch = state["archive"]
    done = state.setdefault("archiveDone", [])
    rv = 0
    for a in arch:
        if a["id"] in done:
            continue
        t = a["type"]
        try:
            if t == "trip":
                if a["cancel"]:
                    session(state, a["owner"]).post(f"/api/trips/{a['id']}/cancel")
                else:
                    session(state, a["owner"]).post(f"/api/trips/{a['id']}/complete")
                    for r in a["requests"][:1]:
                        rating, text = REVIEWS[rv % len(REVIEWS)]
                        session(state, r["client"]).post(f"/api/passenger-requests/{r['id']}/reviews", {"rating": rating, "text": text})
                        rv += 1
            elif t == "free":
                if a["cancel"]:
                    session(state, a["client"]).post(f"/api/free-transport-requests/{a['request']}/cancel")
                else:
                    session(state, a["owner"]).post(f"/api/free-transport-requests/{a['request']}/complete")
            else:
                base = {"ride": "ride-requests", "parcel": "parcel-orders", "cargo": "cargo-requests", "animal": "animal-requests"}[t]
                if a["cancel"]:
                    session(state, a["owner"]).post(f"/api/{base}/{a['id']}/cancel")
                else:
                    session(state, a["driver"]).post(f"/api/{base}/{a['id']}/complete")
                    if t in ("ride", "parcel", "cargo") and rv < 15:
                        rating, text = REVIEWS[rv % len(REVIEWS)]
                        review_base = "cargo-requests" if t == "cargo" else base
                        session(state, a["owner"]).post(f"/api/{review_base}/{a['id']}/reviews", {"rating": rating, "text": text})
                        rv += 1
        except ApiError as e:
            print("finish skip", t, e)
            continue
        done.append(a["id"])
        save_state(state)
    print("finished", len(done), "reviews", rv)


if __name__ == "__main__":
    st = load_state()
    if sys.argv[1:] == ["create"]:
        create(st)
    else:
        finish(st)
