package com.quickcharge.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class MqttBridgeService {

    private static final Logger log = LoggerFactory.getLogger(MqttBridgeService.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate wsTemplate;

    @Value("${quickcharge.mqtt.enabled:true}")
    private boolean mqttEnabled;

    @Value("${quickcharge.mqtt.broker-url:tcp://localhost:1883}")
    private String brokerUrl;

    @Value("${quickcharge.mqtt.client-id-prefix:quickcharge-backend}")
    private String clientIdPrefix;

    private MqttClient client;

    public MqttBridgeService(NamedParameterJdbcTemplate jdbc,
                             ObjectMapper objectMapper,
                             SimpMessagingTemplate wsTemplate) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.wsTemplate = wsTemplate;
    }

    @PostConstruct
    public void connect() {
        if (!mqttEnabled) {
            log.info("MQTT bridge disabled by configuration");
            return;
        }
        try {
            String clientId = clientIdPrefix + "-" + UUID.randomUUID().toString().substring(0, 8);
            client = new MqttClient(brokerUrl, clientId, new MemoryPersistence());
            MqttConnectOptions opts = new MqttConnectOptions();
            opts.setAutomaticReconnect(true);
            opts.setCleanSession(true);
            opts.setConnectionTimeout(5);
            opts.setKeepAliveInterval(30);
            client.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean reconnect, String serverURI) {
                    subscribeTopics();
                    log.info("Connected to MQTT broker {} (reconnect={})", serverURI, reconnect);
                }

                @Override
                public void connectionLost(Throwable cause) {
                    log.warn("MQTT connection lost: {}", cause == null ? "unknown" : cause.getMessage());
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    handleIncoming(topic, new String(message.getPayload(), StandardCharsets.UTF_8));
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {}
            });
            client.connect(opts);
        } catch (Exception e) {
            log.warn("Could not connect to MQTT broker {} at startup (will operate in fallback simulation mode): {}", brokerUrl, e.getMessage());
        }
    }

    private void subscribeTopics() {
        try {
            if (client != null && client.isConnected()) {
                client.subscribe("quickcharge/devices/+/status", 1);
                client.subscribe("quickcharge/devices/+/telemetry", 1);
                client.subscribe("quickcharge/devices/+/events", 1);
                client.subscribe("quickcharge/devices/+/acknowledgements", 1);
            }
        } catch (Exception e) {
            log.warn("Failed subscribing MQTT topics: {}", e.getMessage());
        }
    }

    public boolean publishCommand(String deviceCode, String commandType, UUID sessionId, Map<String, Object> extra) {
        String commandId = "CMD-" + UUID.randomUUID().toString().substring(0, 12);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("commandId", commandId);
        payload.put("deviceId", deviceCode);
        payload.put("commandType", commandType);
        if (sessionId != null) payload.put("sessionId", sessionId.toString());
        payload.put("issuedAt", Instant.now().toString());
        if (extra != null) payload.putAll(extra);

        List<UUID> devIds = jdbc.queryForList("SELECT id FROM charging_devices WHERE device_code = :code",
                Map.of("code", deviceCode), UUID.class);
        if (!devIds.isEmpty()) {
            try {
                jdbc.update("""
                        INSERT INTO device_commands (command_id, device_id, session_id, command_type, payload, status, sent_at)
                        VALUES (:cid, :did, :sid, :ctype, CAST(:payload AS jsonb), 'SENT', NOW())
                        """, new MapSqlParameterSource()
                        .addValue("cid", commandId)
                        .addValue("did", devIds.getFirst())
                        .addValue("sid", sessionId)
                        .addValue("ctype", commandType)
                        .addValue("payload", objectMapper.writeValueAsString(payload)));
            } catch (Exception e) {
                log.warn("Could not persist command {}: {}", commandId, e.getMessage());
            }
        }

        if (client == null || !client.isConnected()) {
            return false;
        }
        try {
            String topic = "quickcharge/devices/" + deviceCode + "/commands";
            MqttMessage msg = new MqttMessage(objectMapper.writeValueAsBytes(payload));
            msg.setQos(1);
            client.publish(topic, msg);
            return true;
        } catch (Exception e) {
            log.warn("Failed to publish MQTT command to {}: {}", deviceCode, e.getMessage());
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private void handleIncoming(String topic, String body) {
        try {
            String[] parts = topic.split("/");
            if (parts.length < 4) return;
            String deviceCode = parts[2];
            String kind = parts[3];
            Map<String, Object> data = objectMapper.readValue(body, Map.class);

            List<UUID> devIds = jdbc.queryForList("SELECT id FROM charging_devices WHERE device_code = :code",
                    Map.of("code", deviceCode), UUID.class);
            if (devIds.isEmpty()) return;
            UUID deviceId = devIds.getFirst();

            if ("status".equals(kind)) {
                String status = String.valueOf(data.getOrDefault("status", "ONLINE")).toUpperCase();
                if (!List.of("ONLINE", "OFFLINE", "FAULTED", "MAINTENANCE", "RECONNECTING").contains(status)) {
                    status = "ONLINE";
                }
                double temp = data.get("temperatureC") instanceof Number n ? n.doubleValue() : 33.0;
                jdbc.update("""
                        UPDATE charging_devices SET online_status = :st, temperature_c = :temp, last_heartbeat_at = NOW(), updated_at = NOW()
                        WHERE id = :id
                        """, new MapSqlParameterSource().addValue("st", status).addValue("temp", temp).addValue("id", deviceId));
                jdbc.update("""
                        INSERT INTO device_heartbeats (device_id, status, temperature_c, uptime_seconds, firmware_version)
                        VALUES (:id, :st, :temp, :up, :fw)
                        """, new MapSqlParameterSource()
                        .addValue("id", deviceId).addValue("st", status).addValue("temp", temp)
                        .addValue("up", data.get("uptimeSeconds") instanceof Number u ? u.longValue() : 0L)
                        .addValue("fw", String.valueOf(data.getOrDefault("firmwareVersion", "1.0.0-sim"))));
                wsTemplate.convertAndSend("/topic/devices/" + deviceCode + "/status", data);
            } else if ("telemetry".equals(kind)) {
                String eventId = String.valueOf(data.getOrDefault("eventId", "MQTT-" + UUID.randomUUID()));
                long meterWh = data.get("meterWh") instanceof Number n ? n.longValue() : 0L;
                int powerW = data.get("powerW") instanceof Number n ? n.intValue() : 0;
                double voltageV = data.get("voltageV") instanceof Number n ? n.doubleValue() : 230.0;
                double currentA = data.get("currentA") instanceof Number n ? n.doubleValue() : 0.0;
                double tempC = data.get("temperatureC") instanceof Number n ? n.doubleValue() : 34.0;
                boolean buffered = Boolean.TRUE.equals(data.get("isOfflineBuffered"));

                jdbc.update("""
                        INSERT INTO device_telemetry (event_id, device_id, meter_wh, power_w, voltage_v, current_a, temperature_c, is_offline_buffered, recorded_at)
                        VALUES (:eid, :did, :mwh, :pw, :v, :a, :t, :buf, NOW())
                        ON CONFLICT (event_id) DO NOTHING
                        """, new MapSqlParameterSource()
                        .addValue("eid", eventId).addValue("did", deviceId)
                        .addValue("mwh", meterWh).addValue("pw", powerW)
                        .addValue("v", voltageV).addValue("a", currentA)
                        .addValue("t", tempC).addValue("buf", buffered));
                jdbc.update("UPDATE charging_devices SET last_meter_wh = GREATEST(last_meter_wh, :mwh), temperature_c = :t, last_heartbeat_at = NOW(), online_status = 'ONLINE' WHERE id = :id",
                        new MapSqlParameterSource().addValue("mwh", meterWh).addValue("t", tempC).addValue("id", deviceId));
                wsTemplate.convertAndSend("/topic/devices/" + deviceCode + "/telemetry", data);
            } else if ("acknowledgements".equals(kind)) {
                String commandId = String.valueOf(data.getOrDefault("commandId", ""));
                if (!commandId.isBlank()) {
                    jdbc.update("""
                            UPDATE device_commands SET status = 'ACKNOWLEDGED', ack_payload = CAST(:ack AS jsonb), acknowledged_at = NOW()
                            WHERE command_id = :cid
                            """, new MapSqlParameterSource().addValue("cid", commandId).addValue("ack", body));
                }
            } else if ("events".equals(kind)) {
                String eventId = String.valueOf(data.getOrDefault("eventId", "EVT-" + UUID.randomUUID()));
                String eventType = String.valueOf(data.getOrDefault("eventType", "GENERIC"));
                String severity = String.valueOf(data.getOrDefault("severity", "INFO")).toUpperCase();
                if (!List.of("INFO", "WARN", "ERROR", "CRITICAL").contains(severity)) severity = "INFO";
                jdbc.update("""
                        INSERT INTO device_events (event_id, device_id, event_type, severity, payload, occurred_at)
                        VALUES (:eid, :did, :etype, :sev, CAST(:payload AS jsonb), NOW())
                        ON CONFLICT (event_id) DO NOTHING
                        """, new MapSqlParameterSource()
                        .addValue("eid", eventId).addValue("did", deviceId)
                        .addValue("etype", eventType).addValue("sev", severity)
                        .addValue("payload", body));
            }
        } catch (Exception e) {
            log.warn("Failed handling MQTT message on {}: {}", topic, e.getMessage());
        }
    }

    public boolean isConnected() {
        return client != null && client.isConnected();
    }

    @PreDestroy
    public void disconnect() {
        try {
            if (client != null && client.isConnected()) {
                client.disconnect();
                client.close();
            }
        } catch (Exception ignored) {}
    }
}
