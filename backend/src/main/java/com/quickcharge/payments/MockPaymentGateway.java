package com.quickcharge.payments;

import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGatewayAdapter {

    @Override
    public String providerName() {
        return "MOCK";
    }

    @Override
    public Map<String, Object> createOrder(String orderReference, long amountPaise, String currency) {
        return Map.of(
                "provider", "MOCK",
                "providerOrderId", "mock_ord_" + UUID.randomUUID().toString().substring(0, 12),
                "orderReference", orderReference,
                "amountPaise", amountPaise,
                "currency", currency
        );
    }

    @Override
    public boolean verifyPayment(String providerOrderId, String providerPaymentId, String signature) {
        return providerOrderId != null && !providerOrderId.isBlank();
    }

    @Override
    public Map<String, Object> refund(String providerPaymentId, long amountPaise, String reason) {
        return Map.of(
                "providerRefundId", "mock_rfnd_" + UUID.randomUUID().toString().substring(0, 12),
                "status", "PROCESSED",
                "amountPaise", amountPaise
        );
    }
}
