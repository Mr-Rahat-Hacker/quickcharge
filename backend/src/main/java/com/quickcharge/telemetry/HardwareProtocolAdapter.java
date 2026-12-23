package com.quickcharge.telemetry;

import java.util.Map;

/**
 * Hardware protocol adapter interface preparing QuickCharge for future
 * ESP32 demonstration hardware, OCPP 1.6J, and OCPP 2.0.1 chargers.
 * NOTE: Current MVP uses SIMULATED_MQTT only; full OCPP certification is NOT claimed.
 */
public interface HardwareProtocolAdapter {
    String protocolName();
    boolean supportsRemoteStart();
    boolean sendStartCommand(String deviceCode, String sessionId, int maxPowerW);
    boolean sendStopCommand(String deviceCode, String sessionId, String reason);
    Map<String, Object> getCapabilities();
}
