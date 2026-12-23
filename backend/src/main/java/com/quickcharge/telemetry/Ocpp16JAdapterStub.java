package com.quickcharge.telemetry;

import org.springframework.stereotype.Component;
import java.util.Map;

/**
 * Placeholder adapter interface for future OCPP 1.6J charger integration.
 * Does NOT claim full OCPP 1.6J compliance until protocol conformance testing is completed.
 */
@Component
public class Ocpp16JAdapterStub implements HardwareProtocolAdapter {
    @Override public String protocolName() { return "OCPP_1_6J_ADAPTER"; }
    @Override public boolean supportsRemoteStart() { return false; }
    @Override public boolean sendStartCommand(String deviceCode, String sessionId, int maxPowerW) { return false; }
    @Override public boolean sendStopCommand(String deviceCode, String sessionId, String reason) { return false; }
    @Override public Map<String, Object> getCapabilities() {
        return Map.of("protocol", "OCPP 1.6J", "status", "INTERFACE_READY_NOT_IMPLEMENTED");
    }
}
