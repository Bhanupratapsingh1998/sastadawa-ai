package com.sastadawa.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

/** The finished savings report for one prescription scan. Totals add up matched medicines only. */
public record ScanResult(
        String scanId, Instant createdAt, String doctor, String prescriptionDate, String email,
        List<ComparisonItem> items, BigDecimal brandTotal, BigDecimal genericTotal,
        BigDecimal totalSaving, int savingPercent, int matchedCount,
        String extractedJson, String aiSource, List<StepEvent> steps, long elapsedMs, String emailStatus) {

    public static ScanResult of(String scanId, Instant createdAt, Prescription p, String email,
                                List<ComparisonItem> items, String extractedJson, String aiSource) {
        var matched = items.stream().filter(ComparisonItem::matched).toList();
        var compared = items.stream().filter(ComparisonItem::isCompared).toList();   // brand price known
        var brand = compared.stream().map(ComparisonItem::brandCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        var generic = compared.stream().map(ComparisonItem::genericCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        var saving = brand.subtract(generic);
        int pct = brand.signum() == 0 ? 0
                : saving.multiply(BigDecimal.valueOf(100)).divide(brand, 0, RoundingMode.HALF_UP).intValue();
        return new ScanResult(scanId, createdAt, p.doctor(), p.date(), email, items, brand, generic, saving, pct,
                matched.size(), extractedJson, aiSource, List.of(), 0, null);
    }

    public ScanResult withSteps(List<StepEvent> steps, long elapsedMs) {
        return new ScanResult(scanId, createdAt, doctor, prescriptionDate, email, items, brandTotal, genericTotal,
                totalSaving, savingPercent, matchedCount, extractedJson, aiSource, List.copyOf(steps), elapsedMs, emailStatus);
    }

    public ScanResult withEmail(String email, String emailStatus) {
        return new ScanResult(scanId, createdAt, doctor, prescriptionDate, email, items, brandTotal, genericTotal,
                totalSaving, savingPercent, matchedCount, extractedJson, aiSource, steps, elapsedMs, emailStatus);
    }
}
