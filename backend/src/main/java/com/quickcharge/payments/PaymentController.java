package com.quickcharge.payments;

import com.quickcharge.audit.AuditService;
import com.quickcharge.common.ApiException;
import com.quickcharge.pricing.PricingService;
import com.quickcharge.security.SecurityUtils;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final NamedParameterJdbcTemplate jdbc;
    private final MockPaymentGateway mockGateway;
    private final PricingService pricingService;
    private final AuditService auditService;

    public PaymentController(NamedParameterJdbcTemplate jdbc,
                             MockPaymentGateway mockGateway,
                             PricingService pricingService,
                             AuditService auditService) {
        this.jdbc = jdbc;
        this.mockGateway = mockGateway;
        this.pricingService = pricingService;
        this.auditService = auditService;
    }

    public record CreateOrderRequest(@NotNull UUID sessionId, @NotBlank String method, String idempotencyKey) {}
    public record VerifyPaymentRequest(@NotNull UUID orderId, String providerPaymentId, String signature, boolean simulateFailure) {}

    @PostMapping("/orders")
    @Transactional
    public Map<String, Object> createOrder(@RequestBody CreateOrderRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        String idemKey = (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) ? req.idempotencyKey().trim() : null;
        if (idemKey != null) {
            List<Map<String, Object>> ex = jdbc.queryForList("SELECT * FROM payment_orders WHERE idempotency_key = :k", Map.of("k", idemKey));
            if (!ex.isEmpty()) return ex.getFirst();
        }

        // Compute authoritative bill strictly from backend session record (never trust frontend amounts!)
        Map<String, Object> s = jdbc.queryForMap("SELECT * FROM charging_sessions WHERE id = :sid", Map.of("sid", req.sessionId()));
        long energyWh = ((Number) s.get("energy_consumed_wh")).longValue();
        long tariff = ((Number) s.get("agreed_tariff_paise_per_kwh")).longValue();
        long parking = ((Number) s.get("agreed_parking_fee_paise")).longValue();
        long service = ((Number) s.get("agreed_service_fee_paise")).longValue();
        int commBps = ((Number) s.get("agreed_commission_bps")).intValue();

        PricingService.BillBreakdown bill = pricingService.calculate(energyWh, tariff, parking, service, commBps);
        String method = req.method().trim().toUpperCase();
        if (!List.of("UPI", "DEBIT_CARD", "CREDIT_CARD", "NET_BANKING", "WALLET").contains(method)) {
            throw ApiException.badRequest("Unsupported payment method.");
        }

        String orderRef = "QCORD-" + (100000 + new Random().nextInt(900000));
        Map<String, Object> gwOrder = mockGateway.createOrder(orderRef, bill.grossAmountPaise(), "INR");

        UUID orderId = jdbc.queryForObject("""
                INSERT INTO payment_orders (order_reference, provider, provider_order_id, idempotency_key, user_id, session_id, booking_id, amount_paise, currency, status, payment_method)
                VALUES (:ref, 'MOCK', :poid, :idem, :uid, :sid, :bid, :amt, 'INR', 'CREATED', :method)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("ref", orderRef)
                .addValue("poid", gwOrder.get("providerOrderId"))
                .addValue("idem", idemKey)
                .addValue("uid", userId)
                .addValue("sid", req.sessionId())
                .addValue("bid", s.get("booking_id"))
                .addValue("amt", bill.grossAmountPaise())
                .addValue("method", method), UUID.class);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("orderId", orderId);
        resp.put("orderReference", orderRef);
        resp.put("provider", "MOCK");
        resp.put("providerOrderId", gwOrder.get("providerOrderId"));
        resp.put("amountPaise", bill.grossAmountPaise());
        resp.put("energyAmountPaise", bill.energyAmountPaise());
        resp.put("parkingFeePaise", bill.parkingFeePaise());
        resp.put("serviceFeePaise", bill.serviceFeePaise());
        resp.put("platformCommissionPaise", bill.platformCommissionPaise());
        resp.put("hostSettlementPaise", bill.hostSettlementPaise());
        resp.put("currency", "INR");
        resp.put("method", method);
        return resp;
    }

    @PostMapping("/verify")
    @Transactional
    public Map<String, Object> verifyPayment(@RequestBody VerifyPaymentRequest req) {
        Map<String, Object> order = jdbc.queryForMap("SELECT * FROM payment_orders WHERE id = :id", Map.of("id", req.orderId()));
        if ("PAID".equals(order.get("status"))) {
            // Duplicate payment prevention: return existing payment & invoice
            List<Map<String, Object>> ex = jdbc.queryForList("""
                    SELECT p.*, inv.id AS invoice_id, inv.invoice_number
                    FROM payments p LEFT JOIN invoices inv ON inv.payment_id = p.id
                    WHERE p.payment_order_id = :oid LIMIT 1
                    """, Map.of("oid", req.orderId()));
            if (!ex.isEmpty()) return ex.getFirst();
        }

        UUID sessionId = (UUID) order.get("session_id");
        Map<String, Object> s = jdbc.queryForMap("SELECT * FROM charging_sessions WHERE id = :sid", Map.of("sid", sessionId));

        if (req.simulateFailure()) {
            jdbc.update("UPDATE payment_orders SET status = 'FAILED', updated_at = NOW() WHERE id = :id", Map.of("id", req.orderId()));
            return Map.of("success", false, "status", "FAILED", "message", "Simulated payment failure. You can retry payment.");
        }

        PricingService.BillBreakdown bill = pricingService.calculate(
                ((Number) s.get("energy_consumed_wh")).longValue(),
                ((Number) s.get("agreed_tariff_paise_per_kwh")).longValue(),
                ((Number) s.get("agreed_parking_fee_paise")).longValue(),
                ((Number) s.get("agreed_service_fee_paise")).longValue(),
                ((Number) s.get("agreed_commission_bps")).intValue()
        );

        String payRef = "QCPAY-" + (100000 + new Random().nextInt(900000));
        String invNum = "QCINV-2026-" + (100000 + new Random().nextInt(900000));
        String provPayId = (req.providerPaymentId() != null && !req.providerPaymentId().isBlank())
                ? req.providerPaymentId() : "mock_pay_" + UUID.randomUUID().toString().substring(0, 12);

        UUID paymentId = jdbc.queryForObject("""
                INSERT INTO payments (
                    payment_reference, payment_order_id, provider, provider_payment_id, user_id, session_id, booking_id,
                    host_profile_id, station_id, method, gross_amount_paise, platform_commission_paise, host_settlement_paise,
                    status, paid_at, reconciled
                ) VALUES (
                    :ref, :oid, 'MOCK', :ppid, :uid, :sid, :bid,
                    :hpid, :stid, :method, :gross, :comm, :hnet,
                    'SUCCESS', NOW(), TRUE
                ) RETURNING id
                """, new MapSqlParameterSource()
                .addValue("ref", payRef).addValue("oid", req.orderId()).addValue("ppid", provPayId)
                .addValue("uid", order.get("user_id")).addValue("sid", sessionId).addValue("bid", order.get("booking_id"))
                .addValue("hpid", s.get("host_profile_id")).addValue("stid", s.get("station_id"))
                .addValue("method", order.get("payment_method"))
                .addValue("gross", bill.grossAmountPaise())
                .addValue("comm", bill.platformCommissionPaise())
                .addValue("hnet", bill.hostSettlementPaise()), UUID.class);

        jdbc.update("UPDATE payment_orders SET status = 'PAID', updated_at = NOW() WHERE id = :id", Map.of("id", req.orderId()));

        UUID invoiceId = jdbc.queryForObject("""
                INSERT INTO invoices (invoice_number, payment_id, session_id, user_id, host_profile_id, station_id,
                    energy_consumed_wh, subtotal_paise, parking_fee_paise, service_fee_paise, tax_paise, total_paise)
                VALUES (:inv, :pid, :sid, :uid, :hpid, :stid, :ewh, :sub, :park, :srv, 0, :tot)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("inv", invNum).addValue("pid", paymentId).addValue("sid", sessionId)
                .addValue("uid", order.get("user_id")).addValue("hpid", s.get("host_profile_id")).addValue("stid", s.get("station_id"))
                .addValue("ewh", bill.energyWh()).addValue("sub", bill.energyAmountPaise())
                .addValue("park", bill.parkingFeePaise()).addValue("srv", bill.serviceFeePaise())
                .addValue("tot", bill.grossAmountPaise()), UUID.class);

        jdbc.update("""
                INSERT INTO invoice_items (invoice_id, description, quantity, unit, unit_price_paise, amount_paise)
                VALUES (:iid, 'EV Charging Energy Consumed', :qty, 'kWh', :rate, :amt)
                """, new MapSqlParameterSource()
                .addValue("iid", invoiceId).addValue("qty", bill.energyWh() / 1000.0)
                .addValue("rate", bill.tariffPaisePerKwh()).addValue("amt", bill.energyAmountPaise()));
        if (bill.serviceFeePaise() > 0) {
            jdbc.update("""
                    INSERT INTO invoice_items (invoice_id, description, quantity, unit, unit_price_paise, amount_paise)
                    VALUES (:iid, 'Platform Service Fee', 1, 'session', :fee, :fee)
                    """, new MapSqlParameterSource().addValue("iid", invoiceId).addValue("fee", bill.serviceFeePaise()));
        }
        if (bill.parkingFeePaise() > 0) {
            jdbc.update("""
                    INSERT INTO invoice_items (invoice_id, description, quantity, unit, unit_price_paise, amount_paise)
                    VALUES (:iid, 'Host Parking Fee', 1, 'session', :fee, :fee)
                    """, new MapSqlParameterSource().addValue("iid", invoiceId).addValue("fee", bill.parkingFeePaise()));
        }

        // Record immutable ledger entries + host earning + update rollups
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        jdbc.update("""
                INSERT INTO financial_ledger (entry_number, account_type, direction, amount_paise, reference_type, reference_id, host_profile_id, description)
                VALUES
                    (:e1, 'CUSTOMER_PAYMENT', 'CREDIT', :gross, 'PAYMENT', :pid, :hpid, 'Charging session payment received'),
                    (:e2, 'PLATFORM_COMMISSION', 'CREDIT', :comm, 'PAYMENT', :pid, :hpid, 'Platform marketplace commission'),
                    (:e3, 'HOST_PAYABLE', 'CREDIT', :hnet, 'PAYMENT', :pid, :hpid, 'Host net earning credited to payable')
                """, new MapSqlParameterSource()
                .addValue("e1", "LED-CP-" + suffix).addValue("e2", "LED-PC-" + suffix).addValue("e3", "LED-HP-" + suffix)
                .addValue("gross", bill.grossAmountPaise()).addValue("comm", bill.platformCommissionPaise())
                .addValue("hnet", bill.hostSettlementPaise()).addValue("pid", paymentId).addValue("hpid", s.get("host_profile_id")));

        jdbc.update("""
                INSERT INTO host_earnings (host_profile_id, station_id, session_id, payment_id, energy_consumed_wh, gross_amount_paise, commission_paise, net_earning_paise, status)
                VALUES (:hpid, :stid, :sid, :pid, :ewh, :gross, :comm, :hnet, 'PENDING_SETTLEMENT')
                ON CONFLICT (session_id) DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("hpid", s.get("host_profile_id")).addValue("stid", s.get("station_id"))
                .addValue("sid", sessionId).addValue("pid", paymentId)
                .addValue("ewh", bill.energyWh()).addValue("gross", bill.grossAmountPaise())
                .addValue("comm", bill.platformCommissionPaise()).addValue("hnet", bill.hostSettlementPaise()));

        jdbc.update("""
                UPDATE host_profiles SET
                    total_earnings_paise = total_earnings_paise + :hnet,
                    pending_settlement_paise = pending_settlement_paise + :hnet,
                    total_sessions_hosted = total_sessions_hosted + 1,
                    total_energy_delivered_wh = total_energy_delivered_wh + :ewh
                WHERE id = :hpid
                """, new MapSqlParameterSource().addValue("hnet", bill.hostSettlementPaise())
                .addValue("ewh", bill.energyWh()).addValue("hpid", s.get("host_profile_id")));

        jdbc.update("""
                UPDATE driver_profiles SET
                    total_sessions = total_sessions + 1,
                    total_energy_wh = total_energy_wh + :ewh,
                    total_spent_paise = total_spent_paise + :gross,
                    co2_saved_grams = co2_saved_grams + ((:ewh * 700) / 1000)
                WHERE user_id = :uid
                """, new MapSqlParameterSource().addValue("ewh", bill.energyWh())
                .addValue("gross", bill.grossAmountPaise()).addValue("uid", order.get("user_id")));

        auditService.log("PAYMENT_COMPLETED", "payments", "PAYMENT", paymentId.toString(),
                "Mock payment " + payRef + " completed for ₹" + String.format("%.2f", bill.grossAmountPaise() / 100.0),
                Map.of("grossPaise", bill.grossAmountPaise(), "commissionPaise", bill.platformCommissionPaise(), "hostSettlementPaise", bill.hostSettlementPaise()));

        return Map.of(
                "success", true,
                "status", "SUCCESS",
                "paymentId", paymentId,
                "paymentReference", payRef,
                "invoiceId", invoiceId,
                "invoiceNumber", invNum,
                "grossAmountPaise", bill.grossAmountPaise(),
                "platformCommissionPaise", bill.platformCommissionPaise(),
                "hostSettlementPaise", bill.hostSettlementPaise()
        );
    }

    @GetMapping("/history")
    public List<Map<String, Object>> history() {
        UUID userId = SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT p.id, p.payment_reference, p.method, p.provider, p.gross_amount_paise,
                       p.platform_commission_paise, p.host_settlement_paise, p.status, p.paid_at,
                       s.name AS station_name, cs.session_reference, cs.energy_consumed_wh,
                       inv.id AS invoice_id, inv.invoice_number
                FROM payments p
                LEFT JOIN charging_stations s ON s.id = p.station_id
                LEFT JOIN charging_sessions cs ON cs.id = p.session_id
                LEFT JOIN invoices inv ON inv.payment_id = p.id
                WHERE p.user_id = :uid
                ORDER BY p.created_at DESC LIMIT 100
                """, Map.of("uid", userId));
    }

    @PostMapping("/webhook")
    public Map<String, Object> webhook(@RequestBody Map<String, Object> payload) {
        return Map.of("received", true, "mode", "MOCK_WEBHOOK_ACCEPTED");
    }
}
