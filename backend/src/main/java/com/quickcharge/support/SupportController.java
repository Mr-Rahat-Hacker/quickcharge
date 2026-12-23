package com.quickcharge.support;

import com.quickcharge.security.SecurityUtils;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class SupportController {

    private final NamedParameterJdbcTemplate jdbc;

    public SupportController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record CreateTicketRequest(UUID stationId, UUID sessionId, @NotBlank String category, String priority, @NotBlank String subject, @NotBlank String description) {}
    public record TicketReplyRequest(@NotBlank String message) {}
    public record CreateReviewRequest(@NotNull UUID stationId, UUID sessionId, @Min(1) @Max(5) int rating, String title, String comment) {}
    public record CreateDisputeRequest(UUID stationId, UUID sessionId, UUID paymentId, @NotBlank String disputeType, Long amountDisputedPaise, @NotBlank String description) {}
    public record ContactRequest(@NotBlank String name, @NotBlank String email, String phone, String topic, @NotBlank String message) {}

    @GetMapping("/support/tickets")
    public List<Map<String, Object>> myTickets() {
        UUID userId = SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT t.*, s.name AS station_name
                FROM support_tickets t
                LEFT JOIN charging_stations s ON s.id = t.station_id
                WHERE t.user_id = :uid
                ORDER BY t.created_at DESC
                """, Map.of("uid", userId));
    }

    @PostMapping("/support/tickets")
    @Transactional
    public Map<String, Object> createTicket(@RequestBody CreateTicketRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        String tnum = "QCTKT-2026-" + (1000 + new Random().nextInt(9000));
        UUID id = jdbc.queryForObject("""
                INSERT INTO support_tickets (ticket_number, user_id, station_id, session_id, category, priority, subject, description)
                VALUES (:num, :uid, :sid, :sessId, :cat, :prio, :subj, :desc)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("num", tnum).addValue("uid", userId).addValue("sid", req.stationId())
                .addValue("sessId", req.sessionId()).addValue("cat", req.category().toUpperCase())
                .addValue("prio", req.priority() == null ? "MEDIUM" : req.priority().toUpperCase())
                .addValue("subj", req.subject()).addValue("desc", req.description()), UUID.class);
        return Map.of("id", id, "ticketNumber", tnum, "status", "OPEN");
    }

    @PostMapping("/support/tickets/{id}/messages")
    public Map<String, Object> replyTicket(@PathVariable UUID id, @RequestBody TicketReplyRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        jdbc.update("""
                INSERT INTO ticket_messages (ticket_id, sender_user_id, message) VALUES (:tid, :uid, :msg)
                """, new MapSqlParameterSource().addValue("tid", id).addValue("uid", userId).addValue("msg", req.message()));
        return Map.of("success", true);
    }

    @PostMapping("/reviews")
    @Transactional
    public Map<String, Object> createReview(@RequestBody CreateReviewRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        UUID id = jdbc.queryForObject("""
                INSERT INTO reviews (station_id, user_id, session_id, rating, title, comment, is_verified_session)
                VALUES (:sid, :uid, :sess, :rat, :title, :comment, :ver)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("sid", req.stationId()).addValue("uid", userId).addValue("sess", req.sessionId())
                .addValue("rat", req.rating()).addValue("title", req.title()).addValue("comment", req.comment())
                .addValue("ver", req.sessionId() != null), UUID.class);
        jdbc.update("""
                UPDATE charging_stations SET
                    average_rating = COALESCE((SELECT ROUND(AVG(rating)::NUMERIC, 2) FROM reviews WHERE station_id = :sid AND status = 'PUBLISHED'), 0),
                    total_reviews = (SELECT COUNT(*) FROM reviews WHERE station_id = :sid AND status = 'PUBLISHED')
                WHERE id = :sid
                """, Map.of("sid", req.stationId()));
        return Map.of("id", id, "success", true);
    }

    @PostMapping("/disputes")
    public Map<String, Object> createDispute(@RequestBody CreateDisputeRequest req) {
        UUID userId = SecurityUtils.requireUserId();
        String dnum = "QCDISP-2026-" + (1000 + new Random().nextInt(9000));
        UUID id = jdbc.queryForObject("""
                INSERT INTO disputes (dispute_number, raised_by, station_id, session_id, payment_id, dispute_type, amount_disputed_paise, description)
                VALUES (:num, :uid, :sid, :sess, :pid, :type, :amt, :desc)
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("num", dnum).addValue("uid", userId).addValue("sid", req.stationId())
                .addValue("sess", req.sessionId()).addValue("pid", req.paymentId())
                .addValue("type", req.disputeType().toUpperCase())
                .addValue("amt", req.amountDisputedPaise() == null ? 0L : req.amountDisputedPaise())
                .addValue("desc", req.description()), UUID.class);
        return Map.of("id", id, "disputeNumber", dnum, "status", "OPEN");
    }

    @GetMapping("/notifications")
    public List<Map<String, Object>> notifications() {
        UUID userId = SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT * FROM notifications WHERE user_id = :uid ORDER BY created_at DESC LIMIT 50
                """, Map.of("uid", userId));
    }

    @PostMapping("/notifications/{id}/read")
    public Map<String, Object> markRead(@PathVariable UUID id) {
        UUID userId = SecurityUtils.requireUserId();
        jdbc.update("UPDATE notifications SET is_read = TRUE, read_at = NOW() WHERE id = :id AND user_id = :uid",
                Map.of("id", id, "uid", userId));
        return Map.of("success", true);
    }

    @PostMapping("/public/contact")
    public Map<String, Object> submitContact(@RequestBody ContactRequest req) {
        return Map.of("success", true, "reference", "QCINQ-" + (10000 + new Random().nextInt(90000)),
                "message", "Thank you for contacting QuickCharge Pune. Our team will respond within 1 business day.");
    }

    @GetMapping("/public/network-summary")
    public Map<String, Object> publicNetworkSummary() {
        return jdbc.queryForMap("""
                SELECT
                    (SELECT COUNT(*) FROM charging_stations WHERE status = 'ACTIVE') AS active_stations,
                    (SELECT COUNT(*) FROM charging_ports) AS total_ports,
                    (SELECT COUNT(*) FROM charging_ports WHERE status = 'AVAILABLE') AS available_ports,
                    (SELECT COUNT(*) FROM charging_stations WHERE corridor_tag IN ('Pune-Mumbai Highway','Pune-Nashik Highway')) AS highway_stations,
                    (SELECT COUNT(*) FROM charging_stations WHERE corridor_tag = 'Rural Pune') AS rural_stations,
                    (SELECT COUNT(*) FROM host_profiles WHERE verification_status = 'VERIFIED') AS verified_hosts,
                    (SELECT COALESCE(SUM(energy_consumed_wh), 0) FROM charging_sessions WHERE status = 'COMPLETED') AS total_energy_wh
                """, Map.of());
    }
}
