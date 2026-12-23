package com.quickcharge.pricing;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PricingServiceTest {

    @Test
    void calculatesExactIntegerPaiseAndCommissionExampleFromSpec() {
        PricingService service = new PricingService(null, 1000);
        // Example from spec: 10 kWh @ ₹15/kWh = ₹150, 10% commission = ₹15, Host = ₹135
        PricingService.BillBreakdown bill = service.calculate(10_000L, 1_500L, 0L, 0L, 1000);

        assertEquals(10_000L, bill.energyWh());
        assertEquals(15_000L, bill.energyAmountPaise());
        assertEquals(15_000L, bill.grossAmountPaise());
        assertEquals(1_500L, bill.platformCommissionPaise());
        assertEquals(13_500L, bill.hostSettlementPaise());
        assertEquals(bill.grossAmountPaise(), bill.platformCommissionPaise() + bill.hostSettlementPaise());
    }

    @Test
    void includesParkingAndServiceFeesConsistently() {
        PricingService service = new PricingService(null, 1000);
        PricingService.BillBreakdown bill = service.calculate(5_500L, 1_400L, 2_000L, 500L, 1000);

        assertEquals(7_700L, bill.energyAmountPaise());
        assertEquals(10_200L, bill.grossAmountPaise());
        assertEquals(1_020L, bill.platformCommissionPaise());
        assertEquals(9_180L, bill.hostSettlementPaise());
    }
}
