package com.quickcharge.drivers;

import com.quickcharge.security.SecurityUtils;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverController {

    private final NamedParameterJdbcTemplate jdbc;

    public DriverController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        UUID userId = SecurityUtils.requireUserId();
        Map<String, Object> stats = jdbc.queryForMap("""
                SELECT
                    COALESCE((SELECT COUNT(*) FROM vehicles WHERE user_id = :uid AND active = TRUE), 0) AS saved_vehicles,
                    COALESCE((SELECT COUNT(*) FROM bookings WHERE driver_user_id = :uid AND status IN ('CONFIRMED','CHECKED_IN')), 0) AS upcoming_bookings,
                    COALESCE((SELECT COUNT(*) FROM charging_sessions WHERE driver_user_id = :uid AND status = 'COMPLETED'), 0) AS completed_sessions,
                    COALESCE((SELECT SUM(energy_consumed_wh) FROM charging_sessions WHERE driver_user_id = :uid AND status = 'COMPLETED'), 0) AS total_energy_wh,
                    COALESCE((SELECT SUM(gross_amount_paise) FROM payments WHERE user_id = :uid AND status = 'SUCCESS'), 0) AS total_spent_paise,
                    COALESCE((SELECT SUM(gross_amount_paise) FROM payments WHERE user_id = :uid AND status = 'SUCCESS' AND paid_at >= date_trunc('month', NOW())), 0) AS monthly_spent_paise,
                    COALESCE((SELECT COUNT(*) FROM favourite_stations WHERE user_id = :uid), 0) AS favourites_count,
                    COALESCE((SELECT COUNT(*) FROM notifications WHERE user_id = :uid AND is_read = FALSE), 0) AS unread_notifications
                """, Map.of("uid", userId));

        List<Map<String, Object>> activeSessions = jdbc.queryForList("""
                SELECT cs.id, cs.session_reference, cs.status, cs.energy_consumed_wh, cs.current_power_w,
                       cs.estimated_soc_current, cs.gross_amount_paise, cs.started_at, cs.network_status,
                       s.name AS station_name, s.area AS station_area
                FROM charging_sessions cs
                JOIN charging_stations s ON s.id = cs.station_id
                WHERE cs.driver_user_id = :uid AND cs.status IN ('AUTHORIZED','STARTING','CHARGING','SYNC_PENDING')
                ORDER BY cs.created_at DESC LIMIT 3
                """, Map.of("uid", userId));

        List<Map<String, Object>> upcomingBookings = jdbc.queryForList("""
                SELECT b.id, b.booking_reference, b.start_time, b.end_time, b.status, b.estimated_amount_paise,
                       b.qr_code_token, s.name AS station_name, s.area AS station_area, cp.port_label
                FROM bookings b
                JOIN charging_stations s ON s.id = b.station_id
                JOIN charging_ports cp ON cp.id = b.port_id
                WHERE b.driver_user_id = :uid AND b.status IN ('CONFIRMED','CHECKED_IN','ACTIVE')
                ORDER BY b.start_time ASC LIMIT 5
                """, Map.of("uid", userId));

        List<Map<String, Object>> recentPayments = jdbc.queryForList("""
                SELECT p.id, p.payment_reference, p.method, p.gross_amount_paise, p.status, p.paid_at,
                       s.name AS station_name, cs.energy_consumed_wh
                FROM payments p
                LEFT JOIN charging_stations s ON s.id = p.station_id
                LEFT JOIN charging_sessions cs ON cs.id = p.session_id
                WHERE p.user_id = :uid
                ORDER BY p.created_at DESC LIMIT 6
                """, Map.of("uid", userId));

        List<Map<String, Object>> monthlyTrend = jdbc.queryForList("""
                SELECT to_char(date_trunc('month', started_at), 'Mon YY') AS label,
                       COALESCE(SUM(energy_consumed_wh), 0) AS energy_wh,
                       COALESCE(SUM(gross_amount_paise), 0) AS amount_paise
                FROM charging_sessions
                WHERE driver_user_id = :uid AND status = 'COMPLETED' AND started_at IS NOT NULL
                GROUP BY date_trunc('month', started_at)
                ORDER BY date_trunc('month', started_at) ASC
                LIMIT 12
                """, Map.of("uid", userId));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stats", stats);
        out.put("activeSessions", activeSessions);
        out.put("upcomingBookings", upcomingBookings);
        out.put("recentPayments", recentPayments);
        out.put("monthlyTrend", monthlyTrend);
        return out;
    }
}
