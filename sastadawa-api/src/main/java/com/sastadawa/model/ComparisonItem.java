package com.sastadawa.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One row of the Branded vs Generic table. Generic name, prices and drug code come from the catalog only.
 * form / release: the matched catalog product's (or what was read, when unmatched).
 * formWritten: false when the prescription did not say Tab./Cap./Syp., so the form could not be cross-checked.
 */
public record ComparisonItem(
        String prescribed, String salt, String strength, String form, String release, boolean formWritten,
        String dosage, String duration,
        String generic, String manufacturer, String pack, String drugCode,
        BigDecimal brandMrp, BigDecimal genericMrp, boolean matched) {

    public static ComparisonItem matched(PrescribedMedicine p, Medicine m, boolean formWritten) {
        return new ComparisonItem(p.name().isBlank() ? m.getBrandName() : p.name(),
                m.getSalt(), m.getStrength(), m.getForm(), releaseLabel(m.getRelease()), formWritten,
                p.dosage(), p.duration(),
                m.getGenericName(), m.getManufacturer(), m.getPack(), m.getDrugCode(),
                m.getBrandMrp(), m.getGenericMrp(), true);
    }

    public static ComparisonItem noMatch(PrescribedMedicine p) {
        return new ComparisonItem(p.name(), p.salt(), p.strength(), p.form(), releaseLabel(p.release()),
                !p.form().isBlank(), p.dosage(), p.duration(),
                null, null, null, null, BigDecimal.ZERO, BigDecimal.ZERO, false);
    }

    public BigDecimal getSaving() {
        return brandMrp.subtract(genericMrp);
    }

    public int getSavingPercent() {
        if (!matched || brandMrp.signum() == 0) return 0;
        return getSaving().multiply(BigDecimal.valueOf(100)).divide(brandMrp, 0, RoundingMode.HALF_UP).intValue();
    }

    /** "Tablet" or "Tablet · SR" — normal release is not spelled out. */
    public String getFormLabel() {
        String f = form == null ? "" : form;
        return release == null || release.isBlank() || "IR".equalsIgnoreCase(release) ? f
                : (f.isBlank() ? release : f + " · " + release);
    }

    private static String releaseLabel(String r) {
        return r == null || r.isBlank() ? "IR" : r.trim().toUpperCase();
    }
}
