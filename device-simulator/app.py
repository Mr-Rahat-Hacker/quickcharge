"""
QuickCharge Virtual EV Charger IoT Simulator
Connects to Eclipse Mosquitto MQTT broker, simulates heartbeats, telemetry,
charging start/stop, faults, network failure with persistent SQLite offline queue,
reconnection sync, command acknowledgements, and provides a web control panel.
"""
import json
import os
import random
import sqlite3
import threading
import time
import uuid
from datetime import datetime, timezone
from typing import Dict, List, Optional

import paho.mqtt.client as mqtt
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse
from pydantic import BaseModel

MQTT_HOST = os.getenv("MQTT_BROKER_HOST", "localhost")
MQTT_PORT = int(os.getenv("MQTT_BROKER_PORT", "1883"))
DB_PATH = os.getenv("SIMULATOR_DB_PATH", "simulator_queue.db")

app = FastAPI(title="QuickCharge Virtual IoT Device Simulator", version="1.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


def init_db():
    os.makedirs(os.path.dirname(DB_PATH) or ".", exist_ok=True)
    with sqlite3.connect(DB_PATH) as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS offline_queue (
                event_id TEXT PRIMARY KEY,
                device_id TEXT NOT NULL,
                topic TEXT NOT NULL,
                payload TEXT NOT NULL,
                created_at TEXT NOT NULL
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS telemetry_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                device_id TEXT NOT NULL,
                topic TEXT NOT NULL,
                payload TEXT NOT NULL,
                buffered INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
        """)
        conn.commit()


class VirtualCharger:
    def __init__(self, device_id: str, model: str, rated_power_w: int, initial_meter_wh: int = 125000):
        self.device_id = device_id
        self.model = model
        self.rated_power_w = rated_power_w
        self.meter_wh = initial_meter_wh
        self.status = "ONLINE"  # ONLINE, CHARGING, OFFLINE, FAULTED
        self.network_online = True
        self.active_session_id: Optional[str] = None
        self.voltage_v = 231.0
        self.current_a = 0.0
        self.power_w = 0
        self.temperature_c = 32.5
        self.started_at = time.time()
        self.last_heartbeat = None
        self.last_command_ack = None
        self.sequence = 0

    def to_dict(self):
        return {
            "deviceId": self.device_id,
            "model": self.model,
            "ratedPowerW": self.rated_power_w,
            "status": self.status,
            "networkOnline": self.network_online,
            "meterWh": self.meter_wh,
            "powerW": self.power_w,
            "voltageV": self.voltage_v,
            "currentA": self.current_a,
            "temperatureC": round(self.temperature_c, 1),
            "activeSessionId": self.active_session_id,
            "uptimeSeconds": int(time.time() - self.started_at),
            "lastHeartbeat": self.last_heartbeat,
            "lastCommandAck": self.last_command_ack,
        }


DEVICES: Dict[str, VirtualCharger] = {
    "QC-DEV-001": VirtualCharger("QC-DEV-001", "QC-AC7.4 Lite", 7400, 129500),
    "QC-DEV-002": VirtualCharger("QC-DEV-002", "QC-AC22 Smart", 22000, 134000),
    "QC-DEV-003": VirtualCharger("QC-DEV-003", "QC-DC60 Fast", 60000, 138500),
    "QC-DEV-018": VirtualCharger("QC-DEV-018", "QC-DC60 Fast", 60000, 206000),
    "QC-DEV-034": VirtualCharger("QC-DEV-034", "QC-AC7.4 Lite", 7400, 278000),
}

mqtt_client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=f"qc-simulator-{uuid.uuid4().hex[:6]}")
mqtt_connected = False


def queue_offline(device_id: str, topic: str, payload: dict, event_id: str):
    with sqlite3.connect(DB_PATH) as conn:
        conn.execute(
            "INSERT OR IGNORE INTO offline_queue (event_id, device_id, topic, payload, created_at) VALUES (?, ?, ?, ?, ?)",
            (event_id, device_id, topic, json.dumps(payload), datetime.now(timezone.utc).isoformat()),
        )
        conn.execute(
            "INSERT INTO telemetry_log (device_id, topic, payload, buffered, created_at) VALUES (?, ?, ?, 1, ?)",
            (device_id, topic, json.dumps(payload), datetime.now(timezone.utc).isoformat()),
        )
        conn.commit()


def publish_or_buffer(dev: VirtualCharger, channel: str, payload: dict):
    topic = f"quickcharge/devices/{dev.device_id}/{channel}"
    event_id = payload.get("eventId") or f"EVT-{uuid.uuid4().hex[:12]}"
    payload["eventId"] = event_id
    if dev.network_online and mqtt_connected:
        mqtt_client.publish(topic, json.dumps(payload), qos=1)
        with sqlite3.connect(DB_PATH) as conn:
            conn.execute(
                "INSERT INTO telemetry_log (device_id, topic, payload, buffered, created_at) VALUES (?, ?, ?, 0, ?)",
                (dev.device_id, topic, json.dumps(payload), datetime.now(timezone.utc).isoformat()),
            )
            conn.commit()
    else:
        payload["isOfflineBuffered"] = True
        queue_offline(dev.device_id, topic, payload, event_id)


def flush_offline_queue(device_id: str) -> int:
    if not mqtt_connected:
        return 0
    flushed = 0
    with sqlite3.connect(DB_PATH) as conn:
        rows = conn.execute(
            "SELECT event_id, topic, payload FROM offline_queue WHERE device_id = ? ORDER BY created_at ASC",
            (device_id,),
        ).fetchall()
        for event_id, topic, payload_str in rows:
            mqtt_client.publish(topic, payload_str, qos=1)
            conn.execute("DELETE FROM offline_queue WHERE event_id = ?", (event_id,))
            flushed += 1
        conn.commit()
    return flushed


def on_connect(client, userdata, flags, rc, properties=None):
    global mqtt_connected
    mqtt_connected = (rc == 0)
    if mqtt_connected:
        client.subscribe("quickcharge/devices/+/commands", qos=1)
        for dev in DEVICES.values():
            publish_or_buffer(dev, "events", {"eventType": "DEVICE_REGISTERED", "severity": "INFO", "model": dev.model})


def on_message(client, userdata, msg):
    try:
        parts = msg.topic.split("/")
        if len(parts) < 4:
            return
        dev_id = parts[2]
        dev = DEVICES.get(dev_id)
        if not dev:
            return
        cmd = json.loads(msg.payload.decode("utf-8"))
        ctype = cmd.get("commandType", "")
        cid = cmd.get("commandId", "")
        if ctype == "START_CHARGING":
            dev.status = "CHARGING"
            dev.active_session_id = cmd.get("sessionId")
            dev.power_w = min(dev.rated_power_w, 22000)
            dev.current_a = round(dev.power_w / dev.voltage_v, 1)
        elif ctype == "STOP_CHARGING":
            dev.status = "ONLINE"
            dev.active_session_id = None
            dev.power_w = 0
            dev.current_a = 0.0
        elif ctype == "SIMULATE_FAULT":
            dev.status = "FAULTED"
            dev.power_w = 0
            dev.current_a = 0.0

        ack = {
            "commandId": cid,
            "deviceId": dev_id,
            "status": "ACCEPTED",
            "commandType": ctype,
            "ackAt": datetime.now(timezone.utc).isoformat(),
        }
        dev.last_command_ack = ack
        publish_or_buffer(dev, "acknowledgements", ack)
    except Exception as e:
        print(f"Command parse error: {e}")


def simulator_loop():
    while True:
        now = datetime.now(timezone.utc).isoformat()
        for dev in list(DEVICES.values()):
            if dev.status == "CHARGING":
                dev.sequence += 1
                delta_wh = max(50, int(dev.power_w * (15.0 / 3600.0)))
                dev.meter_wh += delta_wh
                dev.voltage_v = round(229.0 + random.random() * 4.0, 1)
                dev.current_a = round(dev.power_w / dev.voltage_v, 1)
                dev.temperature_c = min(52.0, dev.temperature_c + random.uniform(-0.2, 0.5))
                publish_or_buffer(dev, "telemetry", {
                    "deviceId": dev.device_id,
                    "sessionId": dev.active_session_id,
                    "sequenceNumber": dev.sequence,
                    "meterWh": dev.meter_wh,
                    "powerW": dev.power_w,
                    "voltageV": dev.voltage_v,
                    "currentA": dev.current_a,
                    "temperatureC": round(dev.temperature_c, 1),
                    "recordedAt": now,
                })
            dev.last_heartbeat = now
            publish_or_buffer(dev, "status", {
                "deviceId": dev.device_id,
                "status": "OFFLINE" if not dev.network_online else dev.status,
                "temperatureC": round(dev.temperature_c, 1),
                "uptimeSeconds": int(time.time() - dev.started_at),
                "firmwareVersion": "1.0.0-sim",
            })
        time.sleep(5)


@app.on_event("startup")
def startup():
    init_db()
    mqtt_client.on_connect = on_connect
    mqtt_client.on_message = on_message
    try:
        mqtt_client.connect_async(MQTT_HOST, MQTT_PORT, 60)
        mqtt_client.loop_start()
    except Exception as e:
        print(f"MQTT initial connect deferred: {e}")
    threading.Thread(target=simulator_loop, daemon=True).start()


class DeviceAction(BaseModel):
    reason: Optional[str] = None


@app.get("/api/devices")
def list_devices():
    with sqlite3.connect(DB_PATH) as conn:
        counts = dict(conn.execute("SELECT device_id, COUNT(*) FROM offline_queue GROUP BY device_id").fetchall())
    result = []
    for d in DEVICES.values():
        item = d.to_dict()
        item["queuedOfflineEvents"] = counts.get(d.device_id, 0)
        result.append(item)
    return {"mqttConnected": mqtt_connected, "broker": f"{MQTT_HOST}:{MQTT_PORT}", "devices": result}


@app.post("/api/devices/{device_id}/start")
def start_device(device_id: str):
    dev = DEVICES.get(device_id)
    if not dev:
        raise HTTPException(404, "Device not found")
    dev.status = "CHARGING"
    dev.power_w = min(dev.rated_power_w, 22000)
    dev.current_a = round(dev.power_w / dev.voltage_v, 1)
    publish_or_buffer(dev, "events", {"eventType": "CHARGING_STARTED", "severity": "INFO"})
    return dev.to_dict()


@app.post("/api/devices/{device_id}/stop")
def stop_device(device_id: str):
    dev = DEVICES.get(device_id)
    if not dev:
        raise HTTPException(404, "Device not found")
    dev.status = "ONLINE"
    dev.power_w = 0
    dev.current_a = 0.0
    dev.active_session_id = None
    publish_or_buffer(dev, "events", {"eventType": "CHARGING_STOPPED", "severity": "INFO"})
    return dev.to_dict()


@app.post("/api/devices/{device_id}/network-fail")
def simulate_network_fail(device_id: str):
    dev = DEVICES.get(device_id)
    if not dev:
        raise HTTPException(404, "Device not found")
    dev.network_online = False
    return dev.to_dict()


@app.post("/api/devices/{device_id}/reconnect")
def restore_network(device_id: str):
    dev = DEVICES.get(device_id)
    if not dev:
        raise HTTPException(404, "Device not found")
    dev.network_online = True
    flushed = flush_offline_queue(device_id)
    publish_or_buffer(dev, "events", {"eventType": "RECONNECTED", "severity": "INFO", "flushedEvents": flushed})
    return {"device": dev.to_dict(), "flushedEvents": flushed}


@app.post("/api/devices/{device_id}/fault")
def simulate_fault(device_id: str):
    dev = DEVICES.get(device_id)
    if not dev:
        raise HTTPException(404, "Device not found")
    dev.status = "FAULTED"
    dev.power_w = 0
    dev.current_a = 0.0
    dev.temperature_c = 69.5
    publish_or_buffer(dev, "events", {"eventType": "ERR_OVER_TEMP", "severity": "CRITICAL"})
    return dev.to_dict()


@app.get("/api/telemetry")
def telemetry_history(device_id: Optional[str] = None, limit: int = 40):
    with sqlite3.connect(DB_PATH) as conn:
        if device_id:
            rows = conn.execute(
                "SELECT device_id, topic, payload, buffered, created_at FROM telemetry_log WHERE device_id = ? ORDER BY id DESC LIMIT ?",
                (device_id, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                "SELECT device_id, topic, payload, buffered, created_at FROM telemetry_log ORDER BY id DESC LIMIT ?",
                (limit,),
            ).fetchall()
    return [{"deviceId": r[0], "topic": r[1], "payload": json.loads(r[2]), "buffered": bool(r[3]), "createdAt": r[4]} for r in rows]


@app.get("/", response_class=HTMLResponse)
def control_panel():
    return """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>QuickCharge IoT Device Simulator</title>
<style>
  body{font-family:Inter,system-ui,sans-serif;background:#F5F7F9;color:#182230;margin:0;padding:24px}
  .hdr{display:flex;justify-content:space-between;align-items:center;max-width:1200px;margin:0 auto 20px}
  h1{font-size:20px;color:#102A43;margin:0} .sub{font-size:13px;color:#475467}
  .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(320px,1fr));gap:16px;max-width:1200px;margin:0 auto}
  .card{background:#fff;border:1px solid #E4E7EC;border-radius:10px;padding:16px}
  .row{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}
  .badge{padding:3px 8px;border-radius:999px;font-size:11px;font-weight:600}
  .ONLINE{background:#ECFDF3;color:#006B4F}.CHARGING{background:#EFF8FF;color:#175CD3}
  .OFFLINE{background:#F2F4F7;color:#475467}.FAULTED{background:#FEF3F2;color:#B42318}
  .btns{display:flex;flex-wrap:wrap;gap:6px;margin-top:12px}
  button{border:1px solid #D0D5DD;background:#fff;color:#182230;padding:6px 10px;border-radius:6px;cursor:pointer;font-size:12px;font-weight:500}
  button.pri{background:#006B4F;color:#fff;border-color:#006B4F}
  button.warn{background:#FEF0C7;border-color:#F79009;color:#93370D}
  button.err{background:#FEE4E2;border-color:#F04438;color:#B42318}
  .mono{font-family:monospace;font-size:12px;color:#344054}
</style>
</head>
<body>
  <div class="hdr">
    <div><h1>QuickCharge Virtual EV Charger Control Panel</h1><div class="sub" id="broker">Connecting to MQTT...</div></div>
    <button class="pri" onclick="load()">Refresh</button>
  </div>
  <div class="grid" id="grid"></div>
<script>
async function act(id, op){ await fetch(`api/devices/${id}/${op}`, {method:'POST'}); load(); }
async function load(){
  const res = await fetch('api/devices'); const data = await res.json();
  document.getElementById('broker').textContent = `MQTT Broker: ${data.broker} · Connected: ${data.mqttConnected}`;
  document.getElementById('grid').innerHTML = data.devices.map(d => `
    <div class="card">
      <div class="row"><strong>${d.deviceId}</strong><span class="badge ${d.networkOnline ? d.status : 'OFFLINE'}">${d.networkOnline ? d.status : 'OFFLINE (BUFFERED)'}</span></div>
      <div class="sub">${d.model} · ${(d.ratedPowerW/1000).toFixed(1)} kW</div>
      <div class="mono" style="margin-top:10px;line-height:1.7">
        Meter: ${(d.meterWh/1000).toFixed(3)} kWh (${d.meterWh} Wh)<br>
        Power: ${(d.powerW/1000).toFixed(2)} kW · ${d.voltageV}V · ${d.currentA}A<br>
        Temp: ${d.temperatureC}°C · Offline Queue: ${d.queuedOfflineEvents}
      </div>
      <div class="btns">
        <button class="pri" onclick="act('${d.deviceId}','start')">Start Charge</button>
        <button onclick="act('${d.deviceId}','stop')">Stop</button>
        <button class="warn" onclick="act('${d.deviceId}','network-fail')">Drop Net</button>
        <button onclick="act('${d.deviceId}','reconnect')">Reconnect & Sync</button>
        <button class="err" onclick="act('${d.deviceId}','fault')">Fault</button>
      </div>
    </div>`).join('');
}
load(); setInterval(load, 4000);
</script>
</body></html>"""
