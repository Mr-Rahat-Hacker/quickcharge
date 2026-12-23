package com.quickcharge.charging;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/charging")
public class ChargingController {

    private final ChargingService chargingService;

    public ChargingController(ChargingService chargingService) {
        this.chargingService = chargingService;
    }

    @PostMapping("/start")
    public Map<String, Object> start(@RequestBody ChargingService.StartChargingRequest req) {
        return chargingService.startSession(req);
    }

    @PostMapping("/{id}/stop")
    public Map<String, Object> stop(@PathVariable UUID id,
                                    @RequestBody(required = false) ChargingService.StopChargingRequest req) {
        return chargingService.stopSession(id, req);
    }

    @PostMapping("/{id}/simulate-offline")
    public Map<String, Object> simulateOffline(@PathVariable UUID id) {
        return chargingService.simulateNetworkFailure(id);
    }

    @PostMapping("/{id}/sync-offline")
    public Map<String, Object> syncOffline(@PathVariable UUID id,
                                           @RequestBody ChargingService.OfflineSyncBatchRequest req) {
        return chargingService.syncOfflineReadings(id, req);
    }

    @GetMapping("/history")
    public List<Map<String, Object>> history() {
        return chargingService.getHistory();
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) {
        return chargingService.getSession(id);
    }

    @GetMapping("/{id}/readings")
    public List<Map<String, Object>> readings(@PathVariable UUID id) {
        return chargingService.getReadings(id);
    }
}
