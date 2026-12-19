"""Phase 1: 30 clients and 30 drivers with vehicles, registered through the API."""
import random
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from data import COLORS, FEMALE, MALE, SURNAMES, VEHICLES  # noqa: E402
from seed_lib import LOCAL_PASSWORD, ApiError, Client, load_state, save_state  # noqa: E402

TR = dict(zip("абвгдеёжзийклмнопрстуфхцчшщъыьэюяңөү",
              ["a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "i", "k", "l", "m", "n", "o", "p", "r", "s", "t",
               "u", "f", "h", "ts", "ch", "sh", "sh", "", "y", "", "e", "yu", "ya", "n", "o", "u"]))


def translit(word):
    return "".join(TR.get(ch, ch) for ch in word.lower())


def person(i, female):
    first = (FEMALE if female else MALE)[i % 30]
    last = SURNAMES[(i * 7) % len(SURNAMES)]
    if female:
        last = last + "а" if last.endswith("ов") or last.endswith("ев") else last
    return first, last


def main():
    random.seed(332)
    state = load_state()
    users = state.setdefault("users", {})
    for kind in ("client", "driver"):
        for i in range(1, 31):
            key = f"{kind}{i:02d}"
            if key in users:
                continue
            female = (i % 2 == 0) if kind == "client" else (i % 7 == 0)
            first, last = person(i + (0 if kind == "client" else 11), female)
            email = f"{translit(first)}.{translit(last)}.{kind[0]}{i:02d}@demo.test"
            phone = f"70{1 if kind == 'client' else 2}{i:06d}"
            body = {"name": f"{first} {last}", "email": email, "password": LOCAL_PASSWORD,
                    "passwordConfirmation": LOCAL_PASSWORD, "language": "ky" if i % 6 == 0 else "ru",
                    "phone": phone, "phoneCountry": "KG", "vehicle": None}
            if kind == "driver":
                vtype, brand, model, seats, load, body_type = VEHICLES[i - 1]
                plate = f"{(i % 9) + 1:02d}{500 + i:03d}DMQ"
                body["vehicle"] = {"type": vtype, "brand": brand, "model": model, "licensePlate": plate,
                                   "color": COLORS[i % len(COLORS)], "passengerCapacity": seats,
                                   "loadCapacityKg": load, "bodyType": body_type,
                                   "supportsAnimalTransport": vtype in ("PORTER", "TRUCK", "GAZELLE")}
            c = Client()
            try:
                acc = c.register(body)
            except ApiError as e:
                print("FAIL", key, e)
                save_state(state)
                return
            users[key] = {"id": acc["id"], "email": email, "name": body["name"],
                          "vehicleId": (acc.get("vehicle") or {}).get("id"),
                          "vehicleType": body["vehicle"]["type"] if body["vehicle"] else None,
                          "seats": body["vehicle"]["passengerCapacity"] if body["vehicle"] else 0}
    save_state(state)
    print("users", len(users))


if __name__ == "__main__":
    main()
