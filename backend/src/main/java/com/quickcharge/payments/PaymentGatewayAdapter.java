package com.quickcharge.payments;

import java.util.Map;

public interface PaymentGatewayAdapter {
    String providerName();
    Map<String, Object> createOrder(String orderReference, long amountPaise, String currency);
    boolean verifyPayment(String providerOrderId, String providerPaymentId, String signature);
    Map<String, Object> refund(String providerPaymentId, long amountPaise, String reason);
}
