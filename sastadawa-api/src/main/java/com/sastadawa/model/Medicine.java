package com.sastadawa.model;

import com.opencsv.bean.CsvBindByName;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** One catalog row: a branded medicine and its Jan Aushadhi generic. Prices come only from here, never from the AI. */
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
    /** Official Jan Aushadhi product code (optional until filled in from the official list). */
    @CsvBindByName private String drugCode;

    public Medicine() { }

    public int getSavingPercent() {
        if (brandMrp == null || genericMrp == null || brandMrp.signum() == 0) return 0;
        return brandMrp.subtract(genericMrp).multiply(BigDecimal.valueOf(100))
                .divide(brandMrp, 0, RoundingMode.HALF_UP).intValue();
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
    public String getDrugCode() { return drugCode; }
    public void setDrugCode(String drugCode) { this.drugCode = drugCode; }
}
