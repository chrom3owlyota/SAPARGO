"""Phase 2: 36 publications of each of the six types for the 15-17.12 window."""
import random
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from data import (ANIMALS, CARGO, CITY, DISTRICTS, FREE_CONDITIONS, INTERCITY, PARCELS, PLACES,  # noqa: E402
                  RIDE_COMMENTS, TRIP_COMMENTS)
from seed_lib import ApiError, Client, at, load_state, save_state  # noqa: E402

SESSIONS = {}
DAYS = [15] * 8 + [16] * 8 + [17] * 8 + [18] * 6 + [19] * 6
HOURS = [7, 8, 9, 10, 11, 13, 14, 15, 16, 17, 18, 19, 20]


def session(state, key):
    if key not in SESSIONS:
        c = Client()
        c.login(state["users"][key]["email"])
        SESSIONS[key] = c
    return SESSIONS[key]


def loc(key):
    if key in PLACES:
        name, lat, lon = PLACES[key]
        return {"label": name, "latitude": lat, "longitude": lon, "localityKey": f"kg:{key}", "localityName": name}
    label, lat, lon = DISTRICTS[key]
    return {"label": label, "latitude": lat, "longitude": lon, "localityKey": "kg:bishkek", "localityName": "Бишкек"}


def route(i, city_share=0):
    if city_share and i % city_share == 0:
        return CITY[(i // city_share) % len(CITY)]
    return INTERCITY[i % len(INTERCITY)]


def trips(state, out):
    passenger_drivers = [f"driver{i:02d}" for i in range(1, 21)]
    plan = []
    for day in (16, 17, 18):  # Bishkek -> Naryn "tomorrow" for each show day
        plan += [(day, 8, 0, 4, 650), (day, 11, 0, 3, 700), (day, 15, 30, 2, 800)]
    rest = [d for d in DAYS]
    for d, *_ in plan:
        rest.remove(d)
    for n, day in enumerate(rest):
        r = route(n + 1)
        if r == ("bishkek", "naryn"):
            r = ("naryn", "bishkek")
        plan.append((day, HOURS[n % len(HOURS)], (n * 10) % 60, None, None, r))
    for n, item in enumerate(plan):
        if n < len(out):
            continue
        day, hour, minute, seats, price = item[:5]
        frm, to = item[5] if len(item) > 5 else ("bishkek", "naryn")
        key = passenger_drivers[n % len(passenger_drivers)]
        u = state["users"][key]
        cap = u["seats"]
        seats = seats if seats is not None else max(1, min(cap, 1 + n % 4))
        price = price if price is not None else random.choice([300, 400, 500, 600, 700, 900, 1200, 1500])
        body = {"vehicleId": u["vehicleId"], "from": loc(frm), "to": loc(to), "departureAt": at(day, hour, minute),
                "offeredSeats": min(seats, cap), "allowsParcels": n % 3 == 0, "allowsBaggage": n % 2 == 0,
                "comment": TRIP_COMMENTS[n % len(TRIP_COMMENTS)], "pricePerPassenger": price,
                "allowsPickupAtAddress": n % 4 == 0, "pickupArea": "Центр Бишкека" if n % 4 == 0 else None,
                "allowsSmallCargo": n % 6 == 0, "allowsAnimals": n % 6 == 0, "contactMethod": "CALL",
                "parcelPrice": 300 if n % 3 == 0 else None}
        res = session(state, key).post("/api/trips", body)
        out.append({"type": "trip", "id": res["id"], "owner": key, "day": day})


def rides(state, out):
    for n, day in enumerate(DAYS):
        if n < len(out):
            continue
        key = f"client{(n % 30) + 1:02d}"
        frm, to = route(n, city_share=7)
        body = {"from": loc(frm), "to": loc(to), "departureAt": at(day, HOURS[(n + 3) % len(HOURS)], 30),
                "passengers": 1 + n % 3, "baggage": n % 2 == 0, "desiredPrice": random.choice([400, 500, 600, 800, 1000]),
                "comment": RIDE_COMMENTS[n % len(RIDE_COMMENTS)], "contactMethod": "CALL", "telegramContact": None,
                "vehicleType": None}
        res = session(state, key).post("/api/ride-requests", body)
        out.append({"type": "ride", "id": res["id"], "owner": key, "day": day})


def parcels(state, out):
    for n, day in enumerate(DAYS):
        if n < len(out):
            continue
        key = f"client{((n + 7) % 30) + 1:02d}"
        frm, to = route(n + 2, city_share=6)
        cat, desc, weight, dims, _ = PARCELS[n % len(PARCELS)]
        body = {"from": loc(frm), "to": loc(to), "category": cat, "description": desc, "weightKg": weight,
                "dimensions": dims, "date": f"2026-12-{day}", "budget": random.choice([200, 300, 400, 500]),
                "contactMethod": "CALL", "telegramContact": None, "vehicleType": None,
                "time": f"{HOURS[n % len(HOURS)]:02d}:00",
                "recipient": {"type": "OTHER", "name": "Айсулуу Токтогулова", "phone": f"77{n % 10}{n + 300:06d}",
                              "phoneCountry": "KG", "handoverComment": "Позвонить за час до приезда."}}
        res = session(state, key).post("/api/parcel-orders", body)
        out.append({"type": "parcel", "id": res["id"], "owner": key, "day": day})


def cargo(state, out):
    for n, day in enumerate(DAYS):
        if n < len(out):
            continue
        key = f"client{((n + 13) % 30) + 1:02d}"
        frm, to = route(n + 4, city_share=3)
        what, vtype, weight, dims, category = CARGO[n % len(CARGO)]
        body = {"from": loc(frm), "to": loc(to), "departureAt": at(day, HOURS[(n + 5) % len(HOURS)]),
                "cargoType": what, "vehicleType": vtype, "weightKg": weight, "dimensions": dims,
                "budget": random.choice([1500, 2000, 2500, 3500, 5000, 8000]), "comment": "Погрузка с 2 этажа, лифт есть." if n % 2 else None,
                "loaders": n % 3, "contactMethod": "CALL", "telegramContact": None, "serviceCategory": category}
        res = session(state, key).post("/api/cargo-requests", body)
        out.append({"type": "cargo", "id": res["id"], "owner": key, "day": day})


def animals(state, out):
    for n, day in enumerate(DAYS):
        if n < len(out):
            continue
        key = f"client{((n + 19) % 30) + 1:02d}"
        frm, to = route(n + 6)
        kind, count, vtype, comment = ANIMALS[n % len(ANIMALS)]
        body = {"from": loc(frm), "to": loc(to), "departureAt": at(day, HOURS[(n + 1) % len(HOURS)]),
                "animalType": kind, "animalCount": count, "vehicleType": vtype,
                "budget": random.choice([1500, 3000, 4500, 6000]), "comment": comment,
                "recipient": {"type": "SENDER"}, "contactMethod": "CALL", "telegramContact": None}
        res = session(state, key).post("/api/animal-requests", body)
        out.append({"type": "animal", "id": res["id"], "owner": key, "day": day})


def free(state, out):
    for n, day in enumerate(DAYS):
        if n < len(out):
            continue
        key = f"driver{21 + n % 10:02d}" if n % 4 else f"driver{11 + n % 10:02d}"
        area = n % 3 == 0
        frm, to = route(n + 3)
        start = HOURS[n % 8]
        unit = ["PER_TRIP", "PER_HOUR", "NEGOTIABLE"][n % 3]
        body = {"mode": "AREA" if area else "ROUTE", "from": None if area else loc(frm), "to": None if area else loc(to),
                "area": loc("bishkek") if area else None, "availableFrom": at(day, start),
                "availableUntil": at(day, min(start + 4 + n % 6, 22)), "conditions": FREE_CONDITIONS[n % len(FREE_CONDITIONS)],
                "priceUnit": unit, "price": None if unit == "NEGOTIABLE" else (800 if unit == "PER_HOUR" else 2500),
                "contactMethod": "CALL", "telegramContact": None, "allowsPets": n % 5 == 0}
        res = session(state, key).post("/api/free-transports", body)
        out.append({"type": "free", "id": res["id"], "owner": key, "day": day})


def main():
    random.seed(3322)
    state = load_state()
    listings = state.setdefault("listings", {})
    for name, fn in (("trip", trips), ("ride", rides), ("parcel", parcels), ("cargo", cargo), ("animal", animals),
                     ("free", free)):
        out = listings.setdefault(name, [])
        if len(out) >= 36:
            continue
        try:
            fn(state, out)
        except ApiError as e:
            save_state(state)
            print("FAIL", name, len(out), e)
            break
        save_state(state)
        print(name, len(out))


if __name__ == "__main__":
    main()
