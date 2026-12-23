package com.quickcharge.pricing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class PricingService {

    private final NamedParameterJdbcTemplate jdbc;
    private final int defaultCommissionBps;

    public PricingService(NamedParameterJdbcTemplate jdbc,
                          @Value("${quickcharge.payment.default-commission-bps:1000}") int defaultCommissionBps) {
        this.jdbc = jdbc;
        this.defaultCommissionBps = defaultCommissionBps;
    }

    public int resolveCommissionBps(String stationType) {
        List<Integer> list = jdbc.queryForList("""
                SELECT commission_bps FROM commission_rules
                WHERE active = TRUE AND (station_type = :type OR station_type IS NULL)
                ORDER BY CASE WHEN station_type = :type THEN 0 ELSE 1 END
                LIMIT 1
                """, Map.of("type", stationType == null ? "" : stationType), Integer.class);
        return list.isEmpty() ? defaultCommissionBps : list.getFirst();
    }

    public record BillBreakdown(
            long energyWh,
            long tariffPaisePerKwh,
            long energyAmountPaise,
            long parkingFeePaise,
            long serviceFeePaise,
            long grossAmountPaise,
            int commissionBps,
            long platformCommissionPaise,
            long hostSettlementPaise
    ) {}

    /**
     * All calculations strictly use integer arithmetic (Wh and paise) on the backend.
     * Half-up rounding: (energyWh * tariffPaisePerKwh + 500) / 1000.
     */
    public BillBreakdown calculate(long energyWh,
                                   long tariffPaisePerKwh,
                                   long parkingFeePaise,
                                   long serviceFeePaise,
                                   int commissionBps) {
        long safeEnergy = Math.max(0L, energyWh);
        long energyAmount = (safeEnergy * tariffPaisePerKwh + 500L) / 1000L;
        long gross = energyAmount + Math.max(0L, parkingFeePaise) + Math.max(0L, serviceFeePaise);
        long commission = (gross * commissionBps + 5000L) / 10000L;
        long hostSettlement = gross - commission;
        return new BillBreakdown(safeEnergy, tariffPaisePerKwh, energyAmount, parkingFeePaise,
                serviceFeePaise, gross, commissionBps, commission, hostSettlement);
    }
}
