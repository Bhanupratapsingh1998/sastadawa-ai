package com.sastadawa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One product from the official Jan Aushadhi "Product &amp; MRP List" (janaushadhi.gov.in), plus the salt / strength /
 * form / release type parsed from its generic name so it can be matched to a prescription.
 */
@Entity
@Table(name = "ja_product")
public class JanAushadhiProduct {
    @Id private Integer drugCode;
    @Column(length = 600) private String genericName;
    private String unitSize;          // as published: "10's", "100's in Bottle", "30 ml"
    private BigDecimal mrp;           // 0 = "under process" on the official list
    private String groupName;

    // parsed from genericName
    private int unitCount;            // 10 for "10's"; 1 when the unit size isn't a count
    @Column(length = 600) private String saltKey;
    private String strengthKey;
    private String form;              // tablet, capsule, syrup ... ("" if not recognised)
    private String releaseType;       // IR, ER, DR, MR or MIXED

    public JanAushadhiProduct() { }

    public boolean isPriced() {
        return mrp != null && mrp.signum() > 0;
    }

    public BigDecimal getUnitPrice() {
        return isPriced() ? mrp.divide(BigDecimal.valueOf(Math.max(1, unitCount)), 4, RoundingMode.HALF_UP) : null;
    }

    public Integer getDrugCode() { return drugCode; }
    public void setDrugCode(Integer drugCode) { this.drugCode = drugCode; }
    public String getGenericName() { return genericName; }
    public void setGenericName(String genericName) { this.genericName = genericName; }
    public String getUnitSize() { return unitSize; }
    public void setUnitSize(String unitSize) { this.unitSize = unitSize; }
    public BigDecimal getMrp() { return mrp; }
    public void setMrp(BigDecimal mrp) { this.mrp = mrp; }
    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }
    public int getUnitCount() { return unitCount; }
    public void setUnitCount(int unitCount) { this.unitCount = unitCount; }
    public String getSaltKey() { return saltKey; }
    public void setSaltKey(String saltKey) { this.saltKey = saltKey; }
    public String getStrengthKey() { return strengthKey; }
    public void setStrengthKey(String strengthKey) { this.strengthKey = strengthKey; }
    public String getForm() { return form; }
    public void setForm(String form) { this.form = form; }
    public String getReleaseType() { return releaseType; }
    public void setReleaseType(String releaseType) { this.releaseType = releaseType; }
}
