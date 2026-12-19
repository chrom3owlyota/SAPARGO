"""Phase 3: requests, offers, decisions, chats, favorites, top-ups for the 15-17.12 window."""
import random
import os
import sys
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from data import CHAT_LINES  # noqa: E402
from phase2_listings import SESSIONS, session  # noqa: E402
from seed_lib import ApiError, at, load_state, save_state  # noqa: E402

LOG = []
SKIP_ORPHAN = 0


def step(state, name, fn):
    done = state.setdefault("phase3", {})
    if done.get(name):
        return
    fn(state)
    done[name] = True
    save_state(state)
    print("done", name)


def details(state, kind, item):
    path = {"trip": "/api/trips/", "ride": "/api/ride-requests/", "parcel": "/api/parcel-orders/",
            "cargo": "/api/cargo-requests/", "animal": "/api/animal-requests/", "free": "/api/free-transports/"}[kind]
    return session(state, item["owner"]).get(path + item["id"])


def record(state, kind, **row):
    state.setdefault("actions", {}).setdefault(kind, []).append(row)


def passenger_requests(state):
    trips = state["listings"]["trip"]
    # (trip index, client, final status). Trips 0..8 are Bishkek-Naryn; keep #1, #4, #7 (11:00, 3 seats) mostly free.
    plan = [(1, "client01", "PENDING"), (0, "client02", "CONFIRMED"), (0, "client05", "PENDING"),
            (4, "client06", "PENDING"), (2, "client07", "CONFIRMED"), (3, "client03", "CONFIRMED"),
            (9, "client01", "CONFIRMED"), (10, "client01", "REJECTED"), (11, "client04", "CANCELLED"),
            (12, "client08", "CONFIRMED"), (12, "client09", "PENDING"), (13, "client10", "CONFIRMED"),
            (14, "client11", "PENDING"), (15, "client12", "REJECTED"), (16, "client13", "CONFIRMED"),
            (17, "client14", "PENDING"), (18, "client15", "CANCELLED"), (19, "client16", "CONFIRMED"),
            (20, "client17", "PENDING"), (21, "client18", "REJECTED"), (22, "client19", "PENDING"),
            (23, "client20", "CANCELLED"), (24, "client21", "PENDING"), (25, "client22", "CONFIRMED")]
    done = {r["client"] + str(n) for n, r in enumerate(state.get("actions", {}).get("passenger", []))}
    for n, (ti, client, status) in enumerate(plan):
        if n < len(state.get("actions", {}).get("passenger", [])):
            continue
        req = None
        for shift in range(0, 12):
            trip = trips[(ti + shift) % len(trips)]
            if trip["owner"] == client:
                continue
            try:
                req = session(state, client).post(f"/api/trips/{trip['id']}/passenger-requests")
                break
            except ApiError as e:
                if "no_seats" not in str(e) and "already" not in str(e) and "duplicate" not in str(e):
                    raise
        if req is None:
            continue
        driver = session(state, trip["owner"])
        if status == "CONFIRMED":
            driver.post(f"/api/passenger-requests/{req['id']}/confirm")
        elif status == "REJECTED":
            driver.post(f"/api/passenger-requests/{req['id']}/reject")
        elif status == "CANCELLED":
            session(state, client).post(f"/api/passenger-requests/{req['id']}/cancel")
        record(state, "passenger", id=req["id"], trip=trip["id"], client=client, driver=trip["owner"], status=status)


def parcel_requests(state):
    trips = [t for t in state["listings"]["trip"] if details(state, "trip", t).get("allowsParcels")]
    targets = ["WAITING_PRICE"] * 5 + ["QUOTED"] * 5 + ["ACCEPTED"] * 4 + ["REJECTED"] * 2
    for n, status in enumerate(targets):
        trip = trips[n % len(trips)]
        client = f"client{(n + 3) % 30 + 1:02d}" if n else "client01"
        req = session(state, client).post(f"/api/trips/{trip['id']}/parcel-requests",
                                          {"description": ["Коробка 2 кг, документы", "Пакет с одеждой, 3 кг",
                                                           "Посылка для мамы, хрупкое", "Тетиктер, 4 кг"][n % 4]})
        driver = session(state, trip["owner"])
        if status in ("QUOTED", "ACCEPTED"):
            driver.post(f"/api/parcel-requests/{req['id']}/quote", {"price": random.choice([200, 300, 400])})
        if status == "ACCEPTED":
            session(state, client).post(f"/api/parcel-requests/{req['id']}/accept")
        if status == "REJECTED":
            driver.post(f"/api/parcel-requests/{req['id']}/reject")
        record(state, "parcelRequest", id=req["id"], trip=trip["id"], client=client, driver=trip["owner"], status=status)


def offers(state, kind, listing_kind, drivers, total, prefix, accept_path, body):
    listings = state["listings"][listing_kind]
    # groups: (listing index, number of offers, accept first?)
    groups, used, i = [], 0, 0
    pattern = [(1, False), (2, True), (3, True), (1, False), (2, False), (1, True), (3, False)]
    while used < total:
        count, accept = pattern[i % len(pattern)]
        count = min(count, total - used)
        groups.append((i * 3 + (0 if listing_kind != "ride" else 1), count, accept))
        used += count
        i += 1
    for li, count, accept in groups:
        listing = listings[li % len(listings)]
        made = []
        for k in range(count):
            driver = drivers[(li + k) % len(drivers)]
            if driver == listing["owner"]:
                driver = drivers[(li + k + 1) % len(drivers)]
            try:
                offer = session(state, driver).post(f"/api/{prefix}/{listing['id']}/offers", body(listing, k))
            except ApiError as e:
                print("skip offer", kind, e)
                continue
            made.append((offer["id"], driver))
            record(state, kind, id=offer["id"], listing=listing["id"], driver=driver, client=listing["owner"],
                   status="PENDING")
        if accept and made:
            oid, driver = made[0]
            session(state, listing["owner"]).post(f"/api/{accept_path}/{oid}/accept")
            for row in state["actions"][kind]:
                if row["id"] == oid:
                    row["status"] = "ACCEPTED"


def ride_offers(state):
    drivers = [f"driver{i:02d}" for i in range(1, 21)]
    offers(state, "rideOffer", "ride", drivers, 20, "ride-requests", "ride-offers",
           lambda l, k: {"price": 500 + 100 * k, "comment": ["Выезжаю вовремя, есть место для багажа.",
                                                             "Могу забрать от дома.", "Машина чистая, кондиционер."][k % 3]})


def parcel_offers(state):
    drivers = [f"driver{i:02d}" for i in range(1, 31)]

    def body(listing, k):
        return {"price": 250 + 50 * k, "pickupAt": at(listing["day"], 9 + k), "comment": "Заберу лично, передам в руки."}
    offers(state, "parcelOffer", "parcel", drivers, 20, "parcel-orders", "parcel-offers", body)


def cargo_offers(state):
    by_type = {}
    for key, u in state["users"].items():
        if u.get("vehicleType"):
            by_type.setdefault(u["vehicleType"], []).append(key)
    for kind, listing_kind, total in (("cargoOffer", "cargo", 16), ("animalOffer", "animal", 12)):
        listings = state["listings"][listing_kind]
        made_total, n = 0, 0
        while made_total < total and n < len(listings):
            listing = listings[n]
            vt = details(state, listing_kind, listing)["vehicleType"]
            drivers = by_type.get(vt, [])
            count = min([1, 2, 3][n % 3], len(drivers), total - made_total)
            made = []
            for k in range(count):
                d = drivers[k]
                try:
                    o = session(state, d).post(f"/api/cargo-requests/{listing['id']}/offers",
                                               {"price": 2000 + 500 * k, "comment": "Есть ремни и тент, приеду заранее."})
                except ApiError as e:
                    print("skip", kind, e)
                    continue
                made.append(o["id"])
                record(state, kind, id=o["id"], listing=listing["id"], driver=d, client=listing["owner"], status="PENDING")
            if made and n % 3 == 1:
                session(state, listing["owner"]).post(f"/api/cargo-offers/{made[0]}/accept")
                state["actions"][kind][-len(made)]["status"] = "ACCEPTED"
            made_total += len(made)
            n += 1


def free_requests(state):
    frees = state["listings"]["free"]
    plan = [(0, "client01", "PENDING"), (0, "client04", "PENDING")]  # one listing with two waiting requests
    statuses = ["ACCEPTED"] * 6 + ["REJECTED"] * 3 + ["PENDING"] * 5
    for n, status in enumerate(statuses):
        plan.append((n + 1, f"client{(n + 9) % 30 + 1:02d}", status))
    for n, (fi, client, status) in enumerate(plan):
        if n < len(state.get("actions", {}).get("freeRequest", [])) + SKIP_ORPHAN:
            continue
        listing = frees[fi]
        d = details(state, "free", listing)
        req = session(state, client).post(f"/api/free-transports/{listing['id']}/requests",
                                          {"date": d["availableFrom"][:10], "description": "Перевезти диван и 5 коробок",
                                           "comment": "Подъезд со двора, 3 этаж."})
        owner = session(state, listing["owner"])
        if status == "ACCEPTED":
            price = d.get("price") or 2000
            owner.post(f"/api/free-transport-requests/{req['id']}/accept", {"agreedPrice": price})
        elif status == "REJECTED":
            owner.post(f"/api/free-transport-requests/{req['id']}/reject")
        record(state, "freeRequest", id=req["id"], listing=listing["id"], client=client, driver=listing["owner"],
               status=status)


def chats(state):
    acts = state["actions"]
    convs = [("PASSENGER", r) for r in acts["passenger"] if r["status"] == "CONFIRMED"]
    convs += [("RIDE", r) for r in acts["rideOffer"] if r["status"] == "ACCEPTED"]
    convs += [("CARGO", r) for r in acts["cargoOffer"] if r["status"] == "ACCEPTED"]
    convs += [("PARCEL", r) for r in acts["parcelRequest"] if r["status"] == "ACCEPTED"]
    # keep client03 -> driver confirmed passenger request silent for the auto-reply demo
    convs = [c for c in convs if c[1].get("client") != "client03"][:12]
    sent = 0
    for n, (otype, row) in enumerate(convs):
        order = row["id"] if otype in ("PASSENGER", "PARCEL") else row["listing"]
        lines = 3 + n % 4
        for k in range(lines):
            who = row["client"] if k % 2 == 0 else row["driver"]
            text = CHAT_LINES[(n * 3 + k) % len(CHAT_LINES)]
            try:
                session(state, who).post(f"/api/chats/{otype}/{order}/messages",
                                         {"clientMessageId": str(uuid.uuid4()), "text": text})
                sent += 1
            except ApiError as e:
                print("chat skip", otype, e)
                break
        record(state, "chat", type=otype, order=order, client=row["client"], driver=row["driver"], lines=lines)
    print("messages", sent)


def extras(state):
    # auto-reply for the main driver
    session(state, "driver01").put("/api/chats/auto-reply",
                                   {"enabled": True, "text": "Здравствуйте! Я за рулём, отвечу на остановке."})
    # favorites: main client 7 cards, others spread
    kinds = {"trip": "TRIP", "ride": "RIDE_REQUEST", "parcel": "PARCEL_ORDER", "cargo": "CARGO_REQUEST",
             "animal": "CARGO_REQUEST", "free": "FREE_TRANSPORT"}
    fav = 0
    for n in range(42):
        kind = list(kinds)[n % 6]
        listing = state["listings"][kind][(n * 5) % 36]
        who = "client01" if n < 7 else f"client{(n % 29) + 2:02d}" if kind != "ride" else f"driver{n % 20 + 1:02d}"
        if who == listing["owner"]:
            continue
        try:
            session(state, who).post("/api/favorites", {"listingType": kinds[kind], "listingId": listing["id"]})
            fav += 1
        except ApiError as e:
            print("fav skip", e)
    print("favorites", fav)
    # demo top-ups for drivers (balance history)
    for i in range(1, 31, 2):
        session(state, f"driver{i:02d}").post("/api/balance/top-ups",
                                              {"amount": random.choice([500, 1000, 1500, 2000]), "requestId": str(uuid.uuid4())})


def main():
    random.seed(33233)
    state = load_state()
    for name, fn in (("passenger", passenger_requests), ("parcelRequest", parcel_requests), ("rideOffer", ride_offers),
                     ("parcelOffer", parcel_offers), ("cargoOffer", cargo_offers), ("freeRequest", free_requests),
                     ("chats", chats), ("extras", extras)):
        try:
            step(state, name, fn)
        except ApiError as e:
            save_state(state)
            print("FAIL", name, e)
            break


if __name__ == "__main__":
    main()
