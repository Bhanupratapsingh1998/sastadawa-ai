package com.sastadawa.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPCellEvent;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.ScanResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Builds the A4 "Generic Medicine Savings Report" PDF with OpenPDF, following the report design.
 * Uses a system TrueType font that has the ₹ sign when one is available; otherwise falls back to Helvetica and "Rs.".
 */
@Service
public class ReportService {
    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private static final Color TEAL = new Color(0x0F766E);
    private static final Color INK = new Color(0x0F172A);
    private static final Color MUTED = new Color(0x64748B);
    private static final Color LINE = new Color(0xCBD5E1);
    private static final Color HEAD_BG = new Color(0xEEF2F7);
    private static final Color TOTAL_BG = new Color(0xF0FDFA);
    private static final Color RED = new Color(0xEF4444);
    private static final Color RED_TEXT = new Color(0x991B1B);
    private static final Color RED_BG = new Color(0xFEF2F2);
    private static final Color RED_BORDER = new Color(0xFECACA);
    private static final Color GREEN = new Color(0x10B981);
    private static final Color GREEN_TEXT = new Color(0x047857);
    private static final Color GREEN_BG = new Color(0xECFDF5);
    private static final Color GREEN_BORDER = new Color(0xA7F3D0);
    private static final Color PURPLE = new Color(0x6D28D9);
    private static final Color PURPLE_BG = new Color(0xEDE9FE);
    private static final Color AMBER = new Color(0xFBBF24);
    private static final Color AMBER_BG = new Color(0xFEFCE8);
    private static final Color AMBER_BORDER = new Color(0xFDE68A);
    private static final Color AMBER_TEXT = new Color(0x854D0E);

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final BaseFont regular;
    private final BaseFont bold;
    private final String rupee;

    public ReportService() {
        BaseFont r = load("C:/Windows/Fonts/arial.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                "/Library/Fonts/Arial Unicode.ttf", "/System/Library/Fonts/Supplemental/Arial.ttf");
        BaseFont b = load("C:/Windows/Fonts/arialbd.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                "/System/Library/Fonts/Supplemental/Arial Bold.ttf");
        if (r != null && b != null && r.charExists('₹') && b.charExists('₹')) {
            regular = r;
            bold = b;
            rupee = "₹";
        } else {
            regular = builtin(BaseFont.HELVETICA);
            bold = builtin(BaseFont.HELVETICA_BOLD);
            rupee = "Rs. ";
            log.info("No TrueType font with the rupee sign found; the PDF will use \"Rs.\"");
        }
    }

    public byte[] build(ScanResult r) {
        var out = new ByteArrayOutputStream();
        var doc = new Document(PageSize.A4, 48, 48, 44, 44);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        doc.addTitle("SastaDawa AI - Medicine Savings Report " + r.scanId());
        doc.addCreator("SastaDawa AI");
        doc.open();

        header(doc, writer, r);
        people(doc, r);
        totals(doc, r);
        comparison(doc, r);
        disclaimer(doc);   // the safety note stays on page 1, right under the prices
        bars(doc, r);

        doc.close();
        return out.toByteArray();
    }

    // ---------- sections ----------

    private void header(Document doc, PdfWriter writer, ScanResult r) {
        var t = table(new float[]{8, 52, 40});
        PdfPCell logo = new PdfPCell(logo(writer), false);
        logo.setBorder(Rectangle.NO_BORDER);
        logo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        t.addCell(logo);

        var brand = new Phrase();
        brand.add(new Chunk("SastaDawa AI  ", font(bold, 17, INK)));
        Chunk badge = new Chunk(" AI Agent ", font(bold, 8.5f, PURPLE));
        badge.setBackground(PURPLE_BG, 1, 2, 1, 3);
        brand.add(badge);
        var left = new Paragraph(brand);
        left.add(Chunk.NEWLINE);
        left.add(new Chunk("Generic Medicine Savings Report", font(regular, 10.5f, MUTED)));
        t.addCell(plain(left, Element.ALIGN_LEFT));

        var right = new Paragraph();
        right.setAlignment(Element.ALIGN_RIGHT);
        right.setLeading(15);
        right.add(kv("Report ID ", r.scanId()));
        right.add(Chunk.NEWLINE);
        right.add(kv("Date ", fmtDate(r.createdAt())));
        right.add(Chunk.NEWLINE);
        right.add(kv("Generated by ", "SastaDawa AI"));
        PdfPCell rc = plain(right, Element.ALIGN_RIGHT);
        t.addCell(rc);
        doc.add(t);

        var rule = table(new float[]{1});
        var line = new PdfPCell();
        line.setBorder(Rectangle.BOTTOM);
        line.setBorderColorBottom(TEAL);
        line.setBorderWidthBottom(1.5f);
        line.setFixedHeight(10);
        rule.addCell(line);
        rule.setSpacingAfter(14);
        doc.add(rule);
    }

    private void people(Document doc, ScanResult r) {
        var t = table(new float[]{1, 1, 1});
        t.addCell(labelValue("Prescribed by", blankTo(r.doctor(), "Not readable")));
        t.addCell(labelValue("Prescription date", blankTo(r.prescriptionDate(), fmtDate(r.createdAt()))));
        t.addCell(labelValue("Sent to", blankTo(r.email(), "Not emailed")));
        t.setSpacingAfter(8);
        doc.add(t);
    }

    private void totals(Document doc, ScanResult r) {
        var t = table(new float[]{1, 1, 1});
        t.addCell(box("Branded total", rupee + ScanService.money(r.brandTotal()), null, RED_TEXT, RED_TEXT, RED_BG, RED_BORDER));
        t.addCell(box("Generic total", rupee + ScanService.money(r.genericTotal()), null, GREEN_TEXT, GREEN_TEXT, GREEN_BG, GREEN_BORDER));
        t.addCell(box("You save", rupee + ScanService.money(r.totalSaving()), " (" + r.savingPercent() + "%)",
                Color.WHITE, Color.WHITE, TEAL, TEAL));
        t.setSpacingAfter(12);
        doc.add(t);
    }

    private void comparison(Document doc, ScanResult r) {
        var title = heading("Medicine-wise comparison");
        title.setSpacingAfter(2);
        doc.add(title);
        var note = new Paragraph("Compared per tablet: price per tablet × tablets needed for the course "
                + "(one brand pack when the course length isn't written).", font(regular, 8.5f, MUTED));
        note.setSpacingAfter(8);
        doc.add(note);
        var t = table(new float[]{17, 26, 21, 12, 11, 13});
        t.setHeaderRows(1);
        for (String h : List.of("Prescribed (brand)", "Salt & strength", "Generic (Jan Aushadhi)", "Branded", "Generic", "Saving")) {
            boolean num = h.equals("Branded") || h.equals("Generic") || h.equals("Saving");
            t.addCell(grid(new Phrase(h, font(bold, 9.5f, new Color(0x334155))), num, HEAD_BG));
        }
        for (ComparisonItem i : r.items()) {
            var name = new Phrase(i.prescribed(), font(bold, 9.5f, INK));
            if (!i.dosage().isBlank() || !i.duration().isBlank()) {
                name.add(new Chunk("\n" + String.join(" × ", nonBlank(i.dosage(), i.duration())), font(regular, 8, MUTED)));
            }
            if (i.matched() && !quantityLine(i).isEmpty()) name.add(new Chunk("\n" + quantityLine(i), font(regular, 8, MUTED)));
            t.addCell(grid(name, false, null));
            t.addCell(grid(new Phrase(saltLine(i), font(regular, 9.5f, INK)), false, null));
            if (i.matched()) {
                var g = new Phrase(i.generic(), font(regular, 9.5f, INK));
                if (i.drugCode() != null && !i.drugCode().isBlank())
                    g.add(new Chunk("\nJan Aushadhi code " + i.drugCode(), font(regular, 7.5f, GREEN_TEXT)));
                t.addCell(grid(g, false, null));
                t.addCell(grid(i.isCompared() ? priceCell(i.brandCost(), i.getBrandUnitPrice(), i.getUnitWord())
                        : new Phrase("Brand price\nnot in catalog", font(regular, 8, MUTED)), true, null));
                t.addCell(grid(priceCell(i.genericCost(), i.getGenericUnitPrice(), i.getUnitWord()), true, null));
                t.addCell(grid(i.isCompared()
                        ? new Phrase(rupee + ScanService.money(i.getSaving()) + "\n(" + i.getSavingPercent() + "%)", font(bold, 9.5f, INK))
                        : new Phrase("–", font(regular, 9.5f, MUTED)), true, null));
            } else {
                var c = grid(new Phrase("Not on the Jan Aushadhi list with the same salt, strength and form", font(regular, 9.5f, MUTED)), false, null);
                c.setColspan(4);
                t.addCell(c);
            }
        }
        var total = grid(new Phrase("Total", font(bold, 10, INK)), false, TOTAL_BG);
        total.setColspan(3);
        t.addCell(total);
        t.addCell(grid(new Phrase(rupee + ScanService.money(r.brandTotal()), font(bold, 9.5f, INK)), true, TOTAL_BG));
        t.addCell(grid(new Phrase(rupee + ScanService.money(r.genericTotal()), font(bold, 9.5f, INK)), true, TOTAL_BG));
        t.addCell(grid(new Phrase(rupee + ScanService.money(r.totalSaving()) + "\n(" + r.savingPercent() + "%)",
                font(bold, 9.5f, INK)), true, TOTAL_BG));
        t.setSpacingAfter(10);
        doc.add(t);
    }

    private void bars(Document doc, ScanResult r) {
        var matched = r.items().stream().filter(ComparisonItem::isCompared).toList();
        if (matched.isEmpty()) return;
        BigDecimal max = matched.stream().map(ComparisonItem::brandCost).max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
        doc.add(heading("Price comparison"));
        var t = table(new float[]{22, 78});
        for (ComparisonItem i : matched) {
            var label = plain(new Paragraph(i.prescribed(), font(bold, 9.5f, INK)), Element.ALIGN_LEFT);
            label.setVerticalAlignment(Element.ALIGN_MIDDLE);
            label.setPaddingBottom(3);
            t.addCell(label);
            var bars = new PdfPCell();
            bars.setBorder(Rectangle.NO_BORDER);
            bars.setPaddingBottom(3);
            bars.addElement(bar(share(i.brandCost(), max), RED));
            bars.addElement(bar(share(i.genericCost(), max), GREEN));
            t.addCell(bars);
        }
        var legendLabel = plain(new Paragraph(""), Element.ALIGN_LEFT);
        t.addCell(legendLabel);
        var legend = new Phrase();
        legend.add(new Chunk("■ ", font(regular, 10, RED)));
        legend.add(new Chunk("Branded     ", font(regular, 9, MUTED)));
        legend.add(new Chunk("■ ", font(regular, 10, GREEN)));
        legend.add(new Chunk("Generic", font(regular, 9, MUTED)));
        t.addCell(plain(new Paragraph(legend), Element.ALIGN_LEFT));
        t.setSpacingAfter(8);
        doc.add(t);
    }

    private void disclaimer(Document doc) {
        var t = table(new float[]{1});
        var c = new PdfPCell(new Phrase("Generics have the same salt, strength, dosage form and release type. Please consult "
                + "your doctor or pharmacist before switching medicines, and check the expiry date on the pack. "
                + "Generic prices and drug codes: official Jan Aushadhi Product & MRP List (janaushadhi.gov.in).",
                font(regular, 9, AMBER_TEXT)));
        c.setBorder(Rectangle.NO_BORDER);
        c.setCellEvent(new RoundBox(AMBER_BG, AMBER_BORDER, 6));
        c.setPadding(10);
        t.addCell(c);
        t.setSpacingAfter(10);
        doc.add(t);
    }

    // ---------- building blocks ----------

    private Image logo(PdfWriter writer) {
        PdfTemplate tpl = writer.getDirectContent().createTemplate(36, 36);
        tpl.setColorFill(TEAL);
        tpl.roundRectangle(0, 0, 36, 36, 8);
        tpl.fill();

        float s = 22f / 24f;
        tpl.saveState();
        tpl.concatCTM(s, 0, 0, -s, 7, 29);            // SVG 24x24 viewBox, y down
        double a = Math.toRadians(-40), cos = Math.cos(a), sin = Math.sin(a);
        float cx = 11, cy = 13;
        tpl.saveState();
        tpl.concatCTM((float) cos, (float) sin, (float) -sin, (float) cos,
                (float) (cx - cos * cx + sin * cy), (float) (cy - sin * cx - cos * cy));
        tpl.setColorStroke(Color.WHITE);
        tpl.setLineWidth(1.8f);
        tpl.roundRectangle(3, 9.5f, 16, 7, 3.5f);
        tpl.stroke();
        float k = 0.5523f * 3.5f;
        tpl.setColorFill(Color.WHITE);
        tpl.moveTo(11, 9.5f);
        tpl.lineTo(15.5f, 9.5f);
        tpl.curveTo(15.5f + k, 9.5f, 19, 13 - k, 19, 13);
        tpl.curveTo(19, 13 + k, 15.5f + k, 16.5f, 15.5f, 16.5f);
        tpl.lineTo(11, 16.5f);
        tpl.closePath();
        tpl.fill();
        tpl.restoreState();

        tpl.setColorFill(AMBER);
        float[][] pts = {{19, 1.6f}, {20.1f, 4.1f}, {22.6f, 5.2f}, {20.1f, 6.3f}, {19, 8.8f}, {17.9f, 6.3f}, {15.4f, 5.2f}, {17.9f, 4.1f}};
        tpl.moveTo(pts[0][0], pts[0][1]);
        for (int i = 1; i < pts.length; i++) tpl.lineTo(pts[i][0], pts[i][1]);
        tpl.closePath();
        tpl.fill();
        tpl.restoreState();
        try {
            Image img = Image.getInstance(tpl);
            img.scaleAbsolute(32, 32);
            return img;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private PdfPCell box(String label, String value, String suffix, Color labelColor, Color valueColor, Color bg, Color border) {
        var p = new Paragraph(label, font(bold, 9.5f, labelColor));
        p.add(Chunk.NEWLINE);
        p.add(new Chunk(value, font(bold, 20, valueColor)));
        if (suffix != null) p.add(new Chunk(suffix, font(bold, 11, valueColor)));
        var c = new PdfPCell(p);
        c.setBorder(Rectangle.NO_BORDER);
        c.setCellEvent(new RoundBox(bg, border, 7));
        c.setPadding(12);
        c.setPaddingTop(8);
        c.setPaddingBottom(14);
        return c;
    }

    private PdfPTable bar(float pct, Color color) {
        float w = Math.max(1.5f, Math.min(100, pct));
        var t = w >= 99.5f ? new PdfPTable(1) : new PdfPTable(new float[]{w, 100 - w});
        t.setWidthPercentage(100);
        t.setSpacingAfter(2);
        var fill = new PdfPCell();
        fill.setBorder(Rectangle.NO_BORDER);
        fill.setFixedHeight(6);
        fill.setCellEvent(new RoundBox(color, null, 3, 0));
        t.addCell(fill);
        if (w < 99.5f) {
            var rest = new PdfPCell();
            rest.setBorder(Rectangle.NO_BORDER);
            rest.setFixedHeight(6);
            t.addCell(rest);
        }
        return t;
    }

    private PdfPCell labelValue(String label, String value) {
        var p = new Paragraph(label, font(regular, 9.5f, MUTED));
        p.add(Chunk.NEWLINE);
        p.add(new Chunk(value, font(bold, 10.5f, INK)));
        return plain(p, Element.ALIGN_LEFT);
    }

    private Paragraph heading(String text) {
        var p = new Paragraph(text, font(bold, 12, INK));
        p.setSpacingAfter(8);
        return p;
    }

    private Phrase kv(String k, String v) {
        var p = new Phrase();
        p.add(new Chunk(k, font(bold, 9.5f, new Color(0x334155))));
        p.add(new Chunk(v, font(regular, 9.5f, new Color(0x334155))));
        return p;
    }

    private static PdfPCell grid(Phrase content, boolean right, Color bg) {
        var c = new PdfPCell(content);
        c.setBorderColor(LINE);
        c.setBorderWidth(0.6f);
        c.setPadding(7);
        c.setPaddingBottom(9);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setHorizontalAlignment(right ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        if (bg != null) c.setBackgroundColor(bg);
        return c;
    }

    private static PdfPCell plain(Paragraph p, int align) {
        p.setAlignment(align);
        var c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(2);
        c.addElement(p);
        return c;
    }

    private static PdfPTable table(float[] widths) {
        var t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        return t;
    }

    private static Font font(BaseFont base, float size, Color color) {
        return new Font(base, size, Font.NORMAL, color);
    }

    private static float share(BigDecimal v, BigDecimal max) {
        return max.signum() == 0 ? 0 : v.floatValue() * 100f / max.floatValue();
    }

    /** "₹230" with "₹15.33/tablet" under it. */
    private Phrase priceCell(BigDecimal cost, BigDecimal perUnit, String unit) {
        var p = new Phrase(rupee + ScanService.money(cost), font(regular, 9.5f, INK));
        if (perUnit != null) p.add(new Chunk("\n" + rupee + perUnit.toPlainString() + "/" + unit, font(regular, 7.5f, MUTED)));
        return p;
    }

    /** "15 tablets for the course" or "per strip of 15 (course length not written)". */
    static String quantityLine(ComparisonItem i) {
        if (i.quantity() == null || i.quantity() == 0) return "";   // report saved before per-tablet pricing
        int n = i.quantity();
        String unit = i.getUnitWord() + (n == 1 || "ml".equals(i.getUnitWord()) ? "" : "s");
        return "course".equals(i.basis()) ? n + " " + unit + " for the course"
                : "1 pack of " + n + " (course length not written)";
    }

    private static String saltLine(ComparisonItem i) {
        String line = String.join(" ", nonBlank(i.salt(), i.strength()));
        String form = i.getFormLabel();
        return form.isBlank() ? line : line + "\n" + form;
    }

    private static List<String> nonBlank(String... parts) {
        return java.util.Arrays.stream(parts).filter(s -> s != null && !s.isBlank()).toList();
    }

    private static String blankTo(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    private static String fmtDate(Instant i) {
        return DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZONE).format(i);
    }

    private static BaseFont load(String... paths) {
        for (String p : paths) {
            if (Files.exists(Path.of(p))) {
                try {
                    return BaseFont.createFont(p, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                } catch (Exception e) {
                    log.debug("Font {} could not be loaded", p, e);
                }
            }
        }
        return null;
    }

    private static BaseFont builtin(String name) {
        try {
            return BaseFont.createFont(name, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Draws a rounded background (and optional border) behind a table cell. */
    private record RoundBox(Color fill, Color stroke, float radius, float inset) implements PdfPCellEvent {
        RoundBox(Color fill, Color stroke, float radius) { this(fill, stroke, radius, 2); }
        @Override
        public void cellLayout(PdfPCell cell, Rectangle r, PdfContentByte[] canvases) {
            PdfContentByte cb = canvases[PdfPTable.BACKGROUNDCANVAS];
            cb.saveState();
            cb.setColorFill(fill);
            cb.roundRectangle(r.getLeft() + inset, r.getBottom() + inset,
                    r.getWidth() - 2 * inset, r.getHeight() - 2 * inset, radius);
            if (stroke != null) {
                cb.setColorStroke(stroke);
                cb.setLineWidth(0.8f);
                cb.fillStroke();
            } else {
                cb.fill();
            }
            cb.restoreState();
        }
    }
}
