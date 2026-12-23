package com.quickcharge.invoices;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.quickcharge.common.ApiException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.*;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

    private final NamedParameterJdbcTemplate jdbc;

    public InvoiceController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<Map<String, Object>> listMine() {
        UUID userId = com.quickcharge.security.SecurityUtils.requireUserId();
        return jdbc.queryForList("""
                SELECT inv.id, inv.invoice_number, inv.energy_consumed_wh, inv.subtotal_paise,
                       inv.parking_fee_paise, inv.service_fee_paise, inv.tax_paise, inv.total_paise,
                       inv.currency, inv.issued_at, s.name AS station_name, s.area AS station_area,
                       cs.session_reference
                FROM invoices inv
                JOIN charging_stations s ON s.id = inv.station_id
                LEFT JOIN charging_sessions cs ON cs.id = inv.session_id
                WHERE inv.user_id = :uid
                ORDER BY inv.issued_at DESC LIMIT 100
                """, Map.of("uid", userId));
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT inv.*, s.name AS station_name, s.address_line AS station_address, s.area, s.city,
                       u.full_name AS customer_name, u.email AS customer_email,
                       cs.session_reference, cs.initial_meter_wh, cs.final_meter_wh, cs.agreed_tariff_paise_per_kwh,
                       p.payment_reference, p.method AS payment_method, p.status AS payment_status
                FROM invoices inv
                JOIN charging_stations s ON s.id = inv.station_id
                JOIN users u ON u.id = inv.user_id
                LEFT JOIN charging_sessions cs ON cs.id = inv.session_id
                LEFT JOIN payments p ON p.id = inv.payment_id
                WHERE inv.id = :id
                """, Map.of("id", id));
        if (rows.isEmpty()) throw ApiException.notFound("Invoice not found.");
        Map<String, Object> out = new java.util.LinkedHashMap<>(rows.getFirst());
        out.put("items", jdbc.queryForList("SELECT * FROM invoice_items WHERE invoice_id = :id", Map.of("id", id)));
        return out;
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable UUID id) {
        Map<String, Object> inv = detail(id);
        byte[] pdf = buildPdf(inv);
        String filename = inv.get("invoice_number") + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @SuppressWarnings("unchecked")
    private byte[] buildPdf(Map<String, Object> inv) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 40, 40, 40, 40);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Color brandGreen = new Color(0, 107, 79);
            Color deepNavy = new Color(16, 42, 67);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, brandGreen);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, deepNavy);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            Font smallFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

            Paragraph header = new Paragraph("QuickCharge — Charging Tax Invoice", titleFont);
            header.setSpacingAfter(4);
            doc.add(header);
            doc.add(new Paragraph("Peer-to-Peer EV Charging Marketplace | Pune, Maharashtra, India", smallFont));
            doc.add(new Paragraph(" "));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.addCell(cell("Invoice Number: " + inv.get("invoice_number"), subFont, false));
            meta.addCell(cell("Payment Ref: " + inv.get("payment_reference"), bodyFont, false));
            meta.addCell(cell("Customer: " + inv.get("customer_name") + "\n" + inv.get("customer_email"), bodyFont, false));
            meta.addCell(cell("Station: " + inv.get("station_name") + "\n" + inv.get("area") + ", " + inv.get("city"), bodyFont, false));
            meta.addCell(cell("Session Ref: " + inv.get("session_reference"), bodyFont, false));
            meta.addCell(cell("Energy Delivered: " + String.format("%.3f kWh", ((Number) inv.get("energy_consumed_wh")).longValue() / 1000.0), bodyFont, false));
            meta.setSpacingAfter(14);
            doc.add(meta);

            PdfPTable table = new PdfPTable(new float[]{4, 1.3f, 1.5f, 1.5f});
            table.setWidthPercentage(100);
            for (String h : List.of("Description", "Qty", "Rate (INR)", "Amount (INR)")) {
                PdfPCell hc = new PdfPCell(new Phrase(h, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE)));
                hc.setBackgroundColor(deepNavy);
                hc.setPadding(6);
                table.addCell(hc);
            }

            List<Map<String, Object>> items = (List<Map<String, Object>>) inv.get("items");
            for (Map<String, Object> item : items) {
                table.addCell(cell(String.valueOf(item.get("description")), bodyFont, true));
                table.addCell(cell(item.get("quantity") + " " + item.get("unit"), bodyFont, true));
                table.addCell(cell(String.format("₹%.2f", ((Number) item.get("unit_price_paise")).longValue() / 100.0), bodyFont, true));
                table.addCell(cell(String.format("₹%.2f", ((Number) item.get("amount_paise")).longValue() / 100.0), bodyFont, true));
            }
            doc.add(table);

            long totalPaise = ((Number) inv.get("total_paise")).longValue();
            Paragraph total = new Paragraph(String.format("\nTotal Paid: ₹%.2f (INR)", totalPaise / 100.0), subFont);
            total.setAlignment(Element.ALIGN_RIGHT);
            doc.add(total);

            doc.add(new Paragraph("\nMeter Audit: Initial " + inv.get("initial_meter_wh") + " Wh → Final " + inv.get("final_meter_wh") + " Wh", smallFont));
            doc.add(new Paragraph("This is a computer-generated invoice for QuickCharge development/demo mode.", smallFont));
            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate invoice PDF", e);
        }
    }

    private PdfPCell cell(String text, Font font, boolean bordered) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setPadding(6);
        if (!bordered) c.setBorder(Rectangle.NO_BORDER);
        return c;
    }
}
