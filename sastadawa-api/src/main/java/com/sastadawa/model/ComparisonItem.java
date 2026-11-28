package com.sastadawa.model;

import com.sastadawa.service.DoseCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One row of the Branded vs Generic table. Generic name, prices and drug code come from the catalog only.
 *
 * Prices are compared per tablet, so packs of different sizes compare fairly:
 *  - basis "course": tablets needed for the course (dosage x duration) x price per tablet, for brand and generic
 *  - basis "pack":   course length unknown (SOS, no duration) -> one brand pack vs the same number of generic tablets
 *
 * form / release: the matched catalog product's (or what was read, when unmatched).
 * formWritten: false when the prescription did not say Tab./Cap./Syp., so the form could not be cross-checked.
 */
public record ComparisonItem(
        String prescribed, String salt, String strength, String form, String release, boolean formWritten,
        String dosage, String duration,
        String generic, String manufacturer, String pack, String drugCode,
        BigDecimal brandMrp, BigDecimal genericMrp, boolean matched,
        Integer brandPackSize, Integer genericPackSize, Integer quantity, String basis,
        BigDecimal brandCost, BigDecimal genericCost,
        Boolean brandPriceKnown, String source) {

    public ComparisonItem {
        // reports saved before per-tablet pricing: compare pack for pack, as they did then
        if (brandCost == null) brandCost = brandMrp;
        if (genericCost == null) genericCost = genericMrp;
        if (basis == null) basis = "pack";
        if (brandPriceKnown == null) brandPriceKnown = matched;
        if (source == null) source = "catalog";
    }

    /**
     * Generic from the official Jan Aushadhi list (name, MRP, pack size, drug code). The brand side comes from our
     * brand catalog when the brand is in it; otherwise the generic is still shown, without a saving.
     */
    public static ComparisonItem fromJanAushadhi(PrescribedMedicine p, Medicine brand, JanAushadhiProduct g, boolean formWritten) {
        boolean brandKnown = brand != null && brand.getBrandMrp() != null && brand.getBrandMrp().signum() > 0;
        Integer brandPack = brand == null ? null : brand.effectiveBrandPack();
        Integer course = DoseCalculator.units(p.dosage(), p.duration());
        int units = course != null ? course : (brandPack != null ? brandPack : g.getUnitCount());
        String basis = course != null ? "course" : "pack";

        BigDecimal genericCost = money(g.getUnitPrice().multiply(BigDecimal.valueOf(units)));
        BigDecimal brandCost = brandKnown ? money(brand.getBrandUnitPrice().multiply(BigDecimal.valueOf(units))) : BigDecimal.ZERO;
        String form = g.getForm().isEmpty() ? "" : Character.toUpperCase(g.getForm().charAt(0)) + g.getForm().substring(1);

        return new ComparisonItem(
                p.name().isBlank() && brand != null ? brand.getBrandName() : p.name(),
                brand != null ? brand.getSalt() : p.salt(), brand != null ? brand.getStrength() : p.strength(),
                form, releaseLabel(g.getReleaseType()), formWritten, p.dosage(), p.duration(),
                g.getGenericName(), brand == null ? null : brand.getManufacturer(), brand == null ? null : brand.getPack(),
                String.valueOf(g.getDrugCode()),
                brandKnown ? brand.getBrandMrp() : BigDecimal.ZERO, g.getMrp(), true,
                brandPack, g.getUnitCount(), units, basis, brandCost, genericCost,
                brandKnown, "janaushadhi");
    }

    public static ComparisonItem matched(PrescribedMedicine p, Medicine m, boolean formWritten) {
        int brandPack = m.effectiveBrandPack();
        int genericPack = m.effectiveGenericPack();
        BigDecimal brandUnit = m.getBrandUnitPrice();
        BigDecimal genericUnit = m.getGenericUnitPrice();

        Integer course = DoseCalculator.units(p.dosage(), p.duration());
        int units = course != null ? course : brandPack;
        String basis = course != null ? "course" : "pack";

        return new ComparisonItem(p.name().isBlank() ? m.getBrandName() : p.name(),
                m.getSalt(), m.getStrength(), m.getForm(), releaseLabel(m.getRelease()), formWritten,
                p.dosage(), p.duration(),
                m.getGenericName(), m.getManufacturer(), m.getPack(), m.getDrugCode(),
                m.getBrandMrp(), m.getGenericMrp(), true,
                brandPack, genericPack, units, basis,
                money(brandUnit.multiply(BigDecimal.valueOf(units))),
                money(genericUnit.multiply(BigDecimal.valueOf(units))),
                true, "catalog");
    }

    public static ComparisonItem noMatch(PrescribedMedicine p) {
        return new ComparisonItem(p.name(), p.salt(), p.strength(), p.form(), releaseLabel(p.release()),
                !p.form().isBlank(), p.dosage(), p.duration(),
                null, null, null, null, BigDecimal.ZERO, BigDecimal.ZERO, false,
                null, null, DoseCalculator.units(p.dosage(), p.duration()), "none",
                BigDecimal.ZERO, BigDecimal.ZERO, false, "none");
    }

    /** Counted in the totals: a generic was found and the brand price is known. */
    public boolean isCompared() {
        return matched && Boolean.TRUE.equals(brandPriceKnown);
    }

    public BigDecimal getSaving() {
        return isCompared() ? brandCost.subtract(genericCost) : BigDecimal.ZERO;
    }

    public int getSavingPercent() {
        if (!isCompared() || brandCost.signum() == 0) return 0;
        return getSaving().multiply(BigDecimal.valueOf(100)).divide(brandCost, 0, RoundingMode.HALF_UP).intValue();
    }

    /** Brand price per tablet (null for unmatched rows). */
    public BigDecimal getBrandUnitPrice() {
        return isCompared() && brandPackSize != null ? money(brandMrp.divide(BigDecimal.valueOf(brandPackSize), 4, RoundingMode.HALF_UP)) : null;
    }

    public BigDecimal getGenericUnitPrice() {
        return matched && genericPackSize != null ? money(genericMrp.divide(BigDecimal.valueOf(genericPackSize), 4, RoundingMode.HALF_UP)) : null;
    }

    /** "Tablet" or "Tablet · SR" — normal release is not spelled out. */
    public String getFormLabel() {
        String f = form == null ? "" : form;
        return release == null || release.isBlank() || "IR".equalsIgnoreCase(release) ? f
                : (f.isBlank() ? release : f + " · " + release);
    }

    /** "tablet", "capsule" ... for "15 tablets for the course" lines. */
    public String getUnitWord() {
        String f = form == null ? "" : form.toLowerCase();
        return switch (f) {
            case "capsule" -> "capsule";
            case "syrup", "suspension", "drops" -> "ml";
            case "sachet" -> "sachet";
            case "injection" -> "dose";
            default -> "tablet";
        };
    }

    private static BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static String releaseLabel(String r) {
        return r == null || r.isBlank() ? "IR" : r.trim().toUpperCase();
    }
}
