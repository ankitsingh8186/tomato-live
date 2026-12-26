#!/usr/bin/env python3
"""Create a dispatch load simulation: 200 orders and 100 moving riders."""
import concurrent.futures
import hashlib
import hmac
import json
import os
import random
import threading
import time
import uuid

import requests

BASE_URL = os.getenv("BASE_URL", "http://localhost:8080").rstrip("/")
WEBHOOK_SECRET = os.getenv("WEBHOOK_SECRET", "whsec_aiopen_r2_test")
ORDER_COUNT = int(os.getenv("ORDER_COUNT", "200"))
RIDER_COUNT = int(os.getenv("RIDER_COUNT", "100"))
CUSTOMER_COUNT = ORDER_COUNT
BASE_LAT = float(os.getenv("BASE_LAT", "30.9010"))
BASE_LNG = float(os.getenv("BASE_LNG", "75.8573"))
stop_event = threading.Event()


def request(method, path, token=None, **kwargs):
    headers = kwargs.pop("headers", {})
    if token:
        headers["Authorization"] = f"Bearer {token}"
    response = requests.request(method, BASE_URL + path, headers=headers, timeout=15, **kwargs)
    response.raise_for_status()
    if response.status_code == 204 or not response.content:
        return None
    return response.json()


def create_actors():
    return request("POST", "/api/eval/actors", json={
        "riders": RIDER_COUNT,
        "restaurants": 1,
        "customers": CUSTOMER_COUNT,
        "near": {"lat": BASE_LAT, "lng": BASE_LNG},
        "rider_capacity": 2,
    })


def sign_webhook(raw_body):
    timestamp = str(int(time.time()))
    signed = f"{timestamp}.{raw_body}".encode("utf-8")
    digest = hmac.new(WEBHOOK_SECRET.encode("utf-8"), signed, hashlib.sha256).hexdigest()
    return f"t={timestamp},v1={digest}"


def rider_agent(actor):
    rider_id, token = actor["id"], actor["token"]
    lat, lng = BASE_LAT, BASE_LNG
    last_ping = 0.0
    while not stop_event.is_set():
        try:
            now = time.monotonic()
            if now - last_ping >= 5.0:
                lat += random.uniform(-0.0002, 0.0002)
                lng += random.uniform(-0.0002, 0.0002)
                request("POST", f"/api/riders/{rider_id}/location", token,
                        json={"lat": lat, "lng": lng})
                last_ping = now
            offers = request("GET", f"/api/riders/{rider_id}/offers", token).get("offers", [])
            for offer in offers:
                try:
                    request("POST", f"/api/riders/{rider_id}/offers/{offer['offer_id']}/accept", token)
                except requests.HTTPError:
                    pass  # Offer may expire or another state transition may win the race.
        except requests.RequestException as exc:
            print(f"rider {rider_id}: {exc}")
        stop_event.wait(1.0)


def create_one_order(index, customer, restaurant):
    customer_id, customer_token = customer["id"], customer["token"]
    restaurant_id, restaurant_token = restaurant["id"], restaurant["token"]
    payload = {
        "restaurantId": restaurant_id,
        "total": "249.00",
        "deliveryLat": BASE_LAT + random.uniform(-0.01, 0.01),
        "deliveryLng": BASE_LNG + random.uniform(-0.01, 0.01),
    }
    created = request("POST", "/api/orders", customer_token, json=payload,
                      headers={"Idempotency-Key": f"sim-{uuid.uuid4()}"})
    order_id = created["id"]
    webhook = {"id": f"evt_{uuid.uuid4().hex}", "type": "payment.succeeded",
               "data": {"order_id": order_id, "amount": 249.00}}
    raw = json.dumps(webhook, separators=(",", ":"))
    requests.post(BASE_URL + "/api/payments/webhook", data=raw.encode("utf-8"),
                  headers={"Content-Type": "application/json", "X-Signature": sign_webhook(raw)}, timeout=15).raise_for_status()
    request("POST", f"/api/orders/{order_id}/status", restaurant_token, json={"status": "ACCEPTED"})
    request("POST", f"/api/orders/{order_id}/status", restaurant_token, json={"status": "READY"})
    return order_id


def main():
    actors = create_actors()
    print(f"Created {len(actors['riders'])} riders, {len(actors['restaurants'])} restaurant, {len(actors['customers'])} customers")
    rider_actors = actors["riders"]
    agents = [threading.Thread(target=rider_agent, args=(actor,), daemon=True) for actor in rider_actors]
    for thread in agents:
        thread.start()
    completed = []
    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=40) as pool:
            futures = [pool.submit(create_one_order, i, actors["customers"][i], actors["restaurants"][0])
                       for i in range(ORDER_COUNT)]
            for future in concurrent.futures.as_completed(futures):
                try:
                    completed.append(future.result())
                    if len(completed) % 20 == 0:
                        print(f"Orders made READY: {len(completed)}/{ORDER_COUNT}")
                except Exception as exc:
                    print(f"order creation failed: {exc}")
        print(f"Created and queued {len(completed)} READY orders. Rider agents will continue accepting offers.")
        time.sleep(45)
        print("Simulation window finished.")
    finally:
        stop_event.set()
        for thread in agents:
            thread.join(timeout=2)


if __name__ == "__main__":
    main()
