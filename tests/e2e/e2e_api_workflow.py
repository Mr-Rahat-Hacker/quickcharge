#!/usr/bin/env python3
"""
End-to-End API Integration Verification for QuickCharge.
Runs the complete 23-step business lifecycle against the live Spring Boot + PostGIS stack.
"""
import json
import time
import urllib.request
import urllib.error
from datetime import datetime, timedelta, timezone

BASE = "http://localhost:8080/api/v1"


def req(method, path, body=None, token=None, headers=None):
    hdrs = {"Content-Type": "application/json"}
    if token:
        hdrs["Authorization"] = f"Bearer {token}"
    if headers:
        hdrs.update(headers)
    data = json.dumps(body).encode("utf-8") if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, headers=hdrs, method=method)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            ctype = resp.headers.get("Content-Type", "")
            raw = resp.read()
            if "application/pdf" in ctype or "text/csv" in ctype:
                return resp.status, raw
            return resp.status, json.loads(raw.decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="ignore")
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, {"raw": raw}


def run():
    ts = int(time.time())
    print("1. Registering new host...")
    st, host_reg = req("POST", "/auth/register", {
        "fullName": "E2E Host Tester",
        "email": f"e2e.host.{ts}@test.quickcharge.in",
        "mobileNumber": f"+9197{ts % 100000000:08d}",
        "password": "TestPassword@2026",
        "applyAsHost": True,
    })
    assert st == 201, f"Register failed: {st} {host_reg}"
    host_token = host_reg["accessToken"]

    print("2. Submitting host onboarding application...")
    st, app = req("POST", "/hosts/applications", {
        "onboardingType": "EXISTING_EQUIPMENT",
        "applicantName": "E2E Host Tester",
        "mobileNumber": f"+9197{ts % 100000000:08d}",
        "email": f"e2e.host.{ts}@test.quickcharge.in",
        "hostType": "BUSINESS",
        "businessName": f"E2E Wakad Plaza EV {ts}",
        "businessCategory": "COMMERCIAL_BUILDING",
        "propertyDetails": {"propertyType": "COMMERCIAL", "parkingSpaces": 4, "accessType": "PUBLIC"},
        "locationDetails": {"address": "Survey 42, Wakad", "area": "Wakad", "city": "Pimpri-Chinchwad", "pinCode": "411057", "latitude": 18.5992, "longitude": 73.7634},
        "electricityDetails": {"provider": "MSEDCL", "sanctionedLoadKw": 30, "availableCapacityKw": 22, "hasSolar": True},
        "equipmentDetails": {"manufacturer": "QuickCharge", "model": "QC-AC22", "ratedPowerKw": 22, "connectorType": "TYPE_2_AC", "ports": 1},
        "businessConfig": {"proposedTariffInr": 14.5, "open24x7": True},
        "settlementConfig": {"accountHolder": "E2E Host Tester", "maskedAccount": "XXXX-9999", "upi": "e2e@upi"},
        "declarationAccepted": True,
    }, token=host_token)
    assert st == 200 and app["status"] == "SUBMITTED", f"App submit failed: {st} {app}"
    app_id = app["id"]

    print("3. Logging in as Admin & approving host application -> station activated...")
    st, admin_login = req("POST", "/auth/login", {"email": "admin@quickcharge.in", "password": "QuickCharge@2026"})
    assert st == 200, f"Admin login failed: {st} {admin_login}"
    admin_token = admin_login["accessToken"]

    st, approved = req("POST", f"/admin/applications/{app_id}/approve", {"remarks": "E2E verified"}, token=admin_token)
    assert st == 200 and approved["status"] == "APPROVED", f"Approve failed: {st} {approved}"
    station_id = approved["stationId"]

    print("4. Logging in as EV driver & finding newly approved station...")
    st, drv_login = req("POST", "/auth/login", {"email": "driver@quickcharge.in", "password": "QuickCharge@2026"})
    assert st == 200, f"Driver login failed: {st}"
    drv_token = drv_login["accessToken"]

    st, station = req("GET", f"/stations/{station_id}", token=drv_token)
    assert st == 200 and station["status"] == "ACTIVE", f"Station fetch failed: {st}"
    port_id = station["ports"][0]["id"]

    st, vehicles = req("GET", "/vehicles", token=drv_token)
    assert st == 200 and len(vehicles) > 0
    car = next((v for v in vehicles if any(c["code"] == "TYPE_2_AC" for c in v.get("connectors", []))), None)
    if car is None:
        st_v, _ = req("POST", "/vehicles", {
            "manufacturerName": "Tata Motors",
            "modelName": "Nexon.ev Empowered+ LR",
            "category": "CAR",
            "registrationNumber": f"MH12TX{ts % 10000:04d}",
            "batteryCapacityWh": 40500,
            "maxAcPowerW": 7200,
            "maxDcPowerW": 50000,
            "isDefault": False,
            "connectorCodes": ["TYPE_2_AC", "CCS2_DC"]
        }, token=drv_token)
        assert st_v == 200, f"Add vehicle failed: {st_v}"
        _, vehicles = req("GET", "/vehicles", token=drv_token)
        car = next((v for v in vehicles if any(c["code"] == "TYPE_2_AC" for c in v.get("connectors", []))), None)
    assert car is not None, f"No TYPE_2_AC compatible vehicle found: {vehicles}"
    incompat = next((v for v in vehicles if not any(c["code"] == "TYPE_2_AC" for c in v.get("connectors", []))), None)

    print("5. Verifying connector compatibility check, booking creation & double-booking overlap prevention...")
    start = datetime.now(timezone.utc) + timedelta(minutes=15)
    end = start + timedelta(hours=1)
    if incompat:
        st_inc, inc_resp = req("POST", "/bookings", {
            "stationId": station_id, "portId": port_id, "vehicleId": incompat["id"],
            "startTime": start.isoformat(), "endTime": end.isoformat(),
        }, token=drv_token)
        assert st_inc == 400 and "not compatible" in inc_resp.get("message", ""), f"Expected incompatibility 400, got {st_inc}: {inc_resp}"

    st, bk = req("POST", "/bookings", {
        "stationId": station_id,
        "portId": port_id,
        "vehicleId": car["id"],
        "startTime": start.isoformat(),
        "endTime": end.isoformat(),
    }, token=drv_token, headers={"Idempotency-Key": f"e2e-bk-{ts}"})
    assert st == 201 and bk["status"] == "CONFIRMED", f"Booking failed: {st} {bk}"
    booking_id = bk["id"]

    # Attempt overlapping booking -> must return 409 CONFLICT
    st_dup, dup_resp = req("POST", "/bookings", {
        "stationId": station_id,
        "portId": port_id,
        "vehicleId": car["id"],
        "startTime": (start + timedelta(minutes=10)).isoformat(),
        "endTime": (end + timedelta(minutes=10)).isoformat(),
    }, token=drv_token)
    assert st_dup == 409, f"Expected 409 overlap conflict, got {st_dup}: {dup_resp}"

    print("6. QR check-in -> start charging -> simulate rural offline -> sync buffered readings -> stop...")
    st, _ = req("POST", f"/bookings/{booking_id}/check-in", {"qrCodeToken": bk["qr_code_token"]}, token=drv_token)
    assert st == 200

    st, sess = req("POST", "/charging/start", {"bookingId": booking_id}, token=drv_token)
    assert st == 200 and sess["status"] == "CHARGING", f"Start charging failed: {st} {sess}"
    sess_id = sess["id"]
    init_meter = sess["initial_meter_wh"]

    st, off = req("POST", f"/charging/{sess_id}/simulate-offline", {}, token=drv_token)
    assert st == 200 and off["network_status"] == "OFFLINE"

    st, synced = req("POST", f"/charging/{sess_id}/sync-offline", {
        "readings": [
            {"eventId": f"E2E-OFF-{ts}-1", "sequenceNumber": 2, "meterWh": init_meter + 5000, "powerW": 7200, "voltageV": 230.0, "currentA": 31.3, "temperatureC": 35.0, "estimatedSocPercent": 45.0, "recordedAt": datetime.now(timezone.utc).isoformat()},
            {"eventId": f"E2E-OFF-{ts}-2", "sequenceNumber": 3, "meterWh": init_meter + 10000, "powerW": 7200, "voltageV": 230.5, "currentA": 31.2, "temperatureC": 36.2, "estimatedSocPercent": 60.0, "recordedAt": datetime.now(timezone.utc).isoformat()},
        ]
    }, token=drv_token)
    assert st == 200 and synced["network_status"] == "ONLINE" and synced["syncSummary"]["accepted"] == 2

    st, stopped = req("POST", f"/charging/{sess_id}/stop", {"stopReason": "E2E_COMPLETE"}, token=drv_token)
    assert st == 200 and stopped["status"] == "COMPLETED" and stopped["energy_consumed_wh"] >= 10000

    print("7. Completing mock payment, verifying duplicate prevention & downloading PDF invoice...")
    st, order = req("POST", "/payments/orders", {"sessionId": sess_id, "method": "UPI", "idempotencyKey": f"e2e-ord-{ts}"}, token=drv_token)
    assert st == 200 and order["amountPaise"] > 0
    order_id = order["orderId"]

    st, pay = req("POST", "/payments/verify", {"orderId": order_id, "providerPaymentId": f"mock_e2e_{ts}"}, token=drv_token)
    assert st == 200 and pay["status"] == "SUCCESS"
    inv_id = pay["invoiceId"]
    assert pay["grossAmountPaise"] == pay["platformCommissionPaise"] + pay["hostSettlementPaise"]

    # Duplicate payment verify must be idempotent
    st, pay2 = req("POST", "/payments/verify", {"orderId": order_id}, token=drv_token)
    assert st == 200

    st, pdf_bytes = req("GET", f"/invoices/{inv_id}/download", token=drv_token)
    assert st == 200 and pdf_bytes[:4] == b"%PDF", "Invoice download did not return a valid PDF"

    print("8. Verifying host earnings, admin executive dashboard, CSV export & audit logs...")
    st, earnings = req("GET", "/hosts/earnings", token=host_token)
    assert st == 200 and len(earnings) == 1

    st, adm_dash = req("GET", "/admin/dashboard", token=admin_token)
    assert st == 200 and adm_dash["kpis"]["active_stations"] >= 39

    st, csv_bytes = req("GET", "/admin/transactions/export", token=admin_token)
    assert st == 200 and b"PaymentRef" in csv_bytes

    st, audits = req("GET", "/admin/audit-logs", token=admin_token)
    assert st == 200 and len(audits) >= 4

    print("\nALL 8 END-TO-END WORKFLOW STAGES PASSED 100%!")
    print(f"  Approved Station: {approved['stationCode']} | Energy: {stopped['energy_consumed_wh']} Wh | Bill: ₹{pay['grossAmountPaise']/100:.2f} | Commission: ₹{pay['platformCommissionPaise']/100:.2f} | Host Net: ₹{pay['hostSettlementPaise']/100:.2f} | PDF Size: {len(pdf_bytes)} bytes")


if __name__ == "__main__":
    run()
