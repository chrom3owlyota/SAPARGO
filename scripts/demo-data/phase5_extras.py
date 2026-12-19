"""Phase 5: promotions, complaints, restrictions and read state of notifications."""
import os
import sys
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from phase2_listings import session  # noqa: E402
from seed_lib import ApiError, Client, load_state, save_state  # noqa: E402

ADMIN = "admin@demo.test"


def promotions(state):
    # (listing kind, index, owner kind for promotion type, kinds, method)
    plan = [("trip", 4, "TRIP", ["BOOST"], "BALANCE"), ("trip", 13, "TRIP", ["HIGHLIGHT"], "BALANCE"),
            ("trip", 20, "TRIP", ["URGENT"], "BALANCE"), ("free", 7, "FREE_TRANSPORT", ["BOOST"], "BALANCE"), ("trip", 27, "TRIP", ["BOOST"], "BALANCE"),
            ("cargo", 2, "CARGO", ["HIGHLIGHT", "URGENT"], "DIRECT_DEMO"), ("ride", 6, "RIDE_REQUEST", ["BOOST"], "DIRECT_DEMO"),
            ("parcel", 9, "PARCEL_ORDER", ["URGENT"], "DIRECT_DEMO")]
    made = 0
    for kind, idx, ptype, kinds, method in plan:
        listing = state["listings"][kind][idx]
        c = session(state, listing["owner"])
        items = []
        try:
            if method == "BALANCE":
                c.post("/api/balance/top-ups", {"amount": 500, "requestId": str(uuid.uuid4())})
            for k in kinds:
                p = c.post(f"/api/promotions/listings/{ptype}/{listing['id']}", {"kind": k, "expectedPrice": 50})
                items.append({"promotionId": p["id"], "requestId": str(uuid.uuid4())})
            c.post("/api/promotions/payments", {"items": items, "method": method, "outcome": "SUCCESS"})
            made += len(items)
        except ApiError as e:
            print("promotion skip", e)
    print("promotions", made)


def admin_client():
    c = Client()
    c.login(ADMIN)
    return c


def complaints(state):
    acts = state["actions"]
    rows = []
    for r in acts["passenger"]:
        if r["status"] == "CONFIRMED":
            rows.append(("PASSENGER", r["id"], r["client"]))
    for r in acts["rideOffer"]:
        if r["status"] == "ACCEPTED":
            rows.append(("RIDE", r["listing"], r["client"]))
    for r in acts["cargoOffer"]:
        if r["status"] == "ACCEPTED":
            rows.append(("CARGO", r["listing"], r["client"]))
    reasons = ["NO_SHOW", "AGREEMENT", "BEHAVIOR", "PAYMENT", "OTHER"]
    texts = ["Водитель не приехал в назначенное время.", "Цену изменили после договорённости.",
             "Грубо разговаривал в чате.", "Попросили доплату за багаж.", "Машина не совпадает с указанной."]
    made = []
    for n, (otype, oid, who) in enumerate(rows[:10]):
        try:
            c = session(state, who).post("/api/complaints", {"orderType": otype, "orderId": oid,
                                                              "reason": reasons[n % 5], "description": texts[n % 5]})
        except ApiError as e:
            print("complaint skip", e)
            continue
        made.append(c["id"])
    state["complaints"] = made
    print("complaints", len(made))


def restrictions(state):
    admin = admin_client()
    active = state["users"]["client29"]["id"]
    lifted = state["users"]["driver29"]["id"]
    admin.post(f"/api/admin/users/{active}/restrictions", {"type": "ACTIONS", "reason": "Жалобы от водителей, проверка.", "until": None})
    r = admin.post(f"/api/admin/users/{lifted}/restrictions", {"type": "ACTIONS", "reason": "Неоплаченная комиссия.", "until": None})
    admin.post(f"/api/admin/restrictions/{r['id']}/lift", {"reason": "Комиссия оплачена."})
    print("restrictions ok")


def read_some(state):
    for key in ("client01", "driver01", "client02", "driver02"):
        c = session(state, key)
        page = c.get("/api/notifications", page=0, size=50)
        items = page.get("items") or page.get("content") or []
        for item in items[len(items) // 2:]:
            c.post(f"/api/notifications/{item['id']}/read")
    print("notifications read")


if __name__ == "__main__":
    st = load_state()
    done = st.setdefault("phase5", {})
    for name, fn in (("promotions", promotions), ("complaints", complaints), ("read", read_some)):
        if done.get(name):
            continue
        try:
            fn(st)
        except ApiError as e:
            print("FAIL", name, e)
            save_state(st)
            break
        done[name] = True
        save_state(st)
