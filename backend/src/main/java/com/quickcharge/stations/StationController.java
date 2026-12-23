package com.quickcharge.stations;

import com.quickcharge.common.PageResponse;
import com.quickcharge.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/stations")
public class StationController {

    private final StationService stationService;

    public StationController(StationService stationService) {
        this.stationService = stationService;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String connector,
            @RequestParam(required = false) String currentType,
            @RequestParam(required = false) Boolean availableNow,
            @RequestParam(required = false) Boolean open24x7,
            @RequestParam(required = false) Boolean hasSolar,
            @RequestParam(required = false) Long maxTariffPaise,
            @RequestParam(required = false) String corridor,
            @RequestParam(required = false) String amenity,
            @RequestParam(required = false) String vehicleCategory,
            @RequestParam(required = false) Integer minPowerKw,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return stationService.searchStations(q, lat, lng, radiusKm, connector, currentType,
                availableNow, open24x7, hasSolar, maxTariffPaise, corridor, amenity,
                vehicleCategory, minPowerKw, page, size);
    }

    @GetMapping("/nearby")
    public PageResponse<Map<String, Object>> nearby(
            @RequestParam(defaultValue = "18.5904") Double lat,
            @RequestParam(defaultValue = "73.7997") Double lng,
            @RequestParam(defaultValue = "25") Double radiusKm,
            @RequestParam(required = false) String connector,
            @RequestParam(required = false) String currentType,
            @RequestParam(required = false) Boolean availableNow,
            @RequestParam(required = false) Boolean hasSolar,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size
    ) {
        return stationService.searchStations(null, lat, lng, radiusKm, connector, currentType,
                availableNow, null, hasSolar, null, null, null, null, null, page, size);
    }

    @GetMapping("/favourites")
    public List<Map<String, Object>> favourites() {
        return stationService.listFavourites(SecurityUtils.requireUserId());
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) {
        return stationService.getStationDetail(id);
    }

    @GetMapping("/{id}/availability")
    public Map<String, Object> availability(
            @PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return stationService.getAvailability(id, date);
    }

    @GetMapping("/{id}/reviews")
    public List<Map<String, Object>> reviews(@PathVariable UUID id) {
        return stationService.getReviews(id);
    }

    @PostMapping("/{id}/favourite")
    public Map<String, Object> toggleFavourite(@PathVariable UUID id) {
        return stationService.toggleFavourite(id, SecurityUtils.requireUserId());
    }

    @PostMapping("/{id}/estimate")
    public Map<String, Object> estimate(@PathVariable UUID id, @Valid @RequestBody StationService.CostEstimateRequest req) {
        return stationService.estimateCost(id, req);
    }
}
