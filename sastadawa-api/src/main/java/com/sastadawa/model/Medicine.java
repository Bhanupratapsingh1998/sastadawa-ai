package com.sastadawa.model;

import com.opencsv.bean.CsvBindByName;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One brand in our catalog: what it is (salt, strength, form, release type) and what it costs (brand MRP, pack).
 * Its generic is NOT stored here: it is looked up live in the official Jan Aushadhi list (by drugCode if set,
 * otherwise by salt + strength + form + release type) and attached as {@link #getJanAushadhi()}.
 * genericName / genericMrp / genericPackSize are only read from older CSVs as a fallback.
 */
@Entity
public class Medicine {
    @Id @GeneratedValue private Long id;
    @CsvBindByName private String brandName;
    @CsvBindByName private String manufacturer;
    @CsvBindByName private String salt;
    @CsvBindByName private String strength;
    @CsvBindByName private String pack;
    /** Dosage form: Tablet, Capsule, Syrup, Suspension, Injection, Drops, Cream... */
    @CsvBindByName private String form;
    /** Release type: IR (normal), SR/ER (extended), DR (delayed / enteric-coated), MR (modified). Blank = IR. */
    @CsvBindByName private String release;
    @CsvBindByName private String category;
    @CsvBindByName private BigDecimal brandMrp;
    @CsvBindByName private String genericName;
    @CsvBindByName private BigDecimal genericMrp;
    /** Tablets / capsules (or ml) in one brand pack, e.g. 15 for "Strip of 15". */
    @CsvBindByName private Integer brandPackSize;
    /** Units in one Jan Aushadhi pack ("Unit Size" on the official list, e.g. 10 for "10's"). */
    @CsvBindByName private Integer genericPackSize;
    /** Optional: pins the exact official Jan Aushadhi product. Empty = matched automatically. */
    @CsvBindByName private String drugCode;

    /** The official Jan Aushadhi product for this brand, looked up live (not stored). */
    @Transient private JanAushadhiProduct janAushadhi;

    public Medicine() { }

    public JanAushadhiProduct getJanAushadhi() { return janAushadhi; }
    public void setJanAushadhi(JanAushadhiProduct janAushadhi) { this.janAushadhi = janAushadhi; }

    /** Saving per tablet (so packs of different sizes compare fairly). */
    public int getSavingPercent() {
        BigDecimal b = getBrandUnitPrice(), g = getGenericUnitPrice();
        if (b == null || g == null || b.signum() == 0) return 0;
        return b.subtract(g).multiply(BigDecimal.valueOf(100)).divide(b, 0, RoundingMode.HALF_UP).intValue();
    }

    public BigDecimal getBrandUnitPrice() {
        return brandMrp == null ? null : brandMrp.divide(BigDecimal.valueOf(effectiveBrandPack()), 4, RoundingMode.HALF_UP);
    }

    /** Generic price per unit: from the official list when matched, else the old CSV columns (if any). */
    public BigDecimal getGenericUnitPrice() {
        if (janAushadhi != null) return janAushadhi.getUnitPrice();
        return genericMrp == null ? null : genericMrp.divide(BigDecimal.valueOf(effectiveGenericPack()), 4, RoundingMode.HALF_UP);
    }

    /** Brand pack size, or the number in "Strip of 15" / "Bottle of 100", or 1 if unknown. */
    public int effectiveBrandPack() {
        if (brandPackSize != null && brandPackSize > 0) return brandPackSize;
        if (pack != null) {
            var m = java.util.regex.Pattern.compile("(\\d+)").matcher(pack);
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return 1;
    }

    /** Jan Aushadhi pack size, or the brand's when not filled in (then prices compare pack for pack). */
    public int effectiveGenericPack() {
        return genericPackSize != null && genericPackSize > 0 ? genericPackSize : effectiveBrandPack();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getBrandName() { return brandName; }
    public void setBrandName(String brandName) { this.brandName = brandName; }
    public String getManufacturer() { return manufacturer; }
    public void setManufacturer(String manufacturer) { this.manufacturer = manufacturer; }
    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }
    public String getStrength() { return strength; }
    public void setStrength(String strength) { this.strength = strength; }
    public String getPack() { return pack; }
    public void setPack(String pack) { this.pack = pack; }
    public String getForm() { return form; }
    public void setForm(String form) { this.form = form; }
    public String getRelease() { return release; }
    public void setRelease(String release) { this.release = release; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getBrandMrp() { return brandMrp; }
    public void setBrandMrp(BigDecimal brandMrp) { this.brandMrp = brandMrp; }
    public String getGenericName() { return genericName; }
    public void setGenericName(String genericName) { this.genericName = genericName; }
    public BigDecimal getGenericMrp() { return genericMrp; }
    public void setGenericMrp(BigDecimal genericMrp) { this.genericMrp = genericMrp; }
    public Integer getBrandPackSize() { return brandPackSize; }
    public void setBrandPackSize(Integer brandPackSize) { this.brandPackSize = brandPackSize; }
    public Integer getGenericPackSize() { return genericPackSize; }
    public void setGenericPackSize(Integer genericPackSize) { this.genericPackSize = genericPackSize; }
    public String getDrugCode() { return drugCode; }
    public void setDrugCode(String drugCode) { this.drugCode = drugCode; }
}
