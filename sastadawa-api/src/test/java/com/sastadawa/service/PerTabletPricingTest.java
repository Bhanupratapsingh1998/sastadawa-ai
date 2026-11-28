package com.sastadawa.service;

import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.Medicine;
import com.sastadawa.model.PrescribedMedicine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PerTabletPricingTest {

    @Test
    void readsDosageAndDuration() {
        assertThat(DoseCalculator.units("1-0-1", "5 days")).isEqualTo(10);
        assertThat(DoseCalculator.units("1-0-0", "15d")).isEqualTo(15);
        assertThat(DoseCalculator.units("1-1-1", "x 3d")).isEqualTo(9);
        assertThat(DoseCalculator.units("0-0-1 (HS)", "1 month")).isEqualTo(30);
        assertThat(DoseCalculator.units("1 - 0 - 1 after meals", "1 month")).isEqualTo(60);
        assertThat(DoseCalculator.units("½-0-½", "10 days")).isEqualTo(10);
        assertThat(DoseCalculator.units("BD", "2 weeks")).isEqualTo(28);
        assertThat(DoseCalculator.units("TDS", "3d")).isEqualTo(9);
        assertThat(DoseCalculator.units("OD", "30d")).isEqualTo(30);
        assertThat(DoseCalculator.units("1-0-0 empty stomach", "30d")).isEqualTo(30);
        // can't tell how many: compare per pack instead
        assertThat(DoseCalculator.units("SOS", "")).isNull();
        assertThat(DoseCalculator.units("SOS (if fever > 100°F)", "3d")).isNull();
        assertThat(DoseCalculator.units("1-0-1", "")).isNull();
        assertThat(DoseCalculator.units("", "5 days")).isNull();
    }

    @Test
    void differentPackSizesCompareFairlyForTheCourse() {
        // Pan 40: brand ₹230 for 15, Jan Aushadhi ₹25 for 10; 1-0-0 x 15 days = 15 tablets
        var item = ComparisonItem.matched(new PrescribedMedicine("Pan 40", "Pantoprazole", "40mg", "1-0-0", "15d"),
                med(230, 15, 25, 10), true);
        assertThat(item.basis()).isEqualTo("course");
        assertThat(item.quantity()).isEqualTo(15);
        assertThat(item.getBrandUnitPrice()).isEqualByComparingTo("15.33");
        assertThat(item.getGenericUnitPrice()).isEqualByComparingTo("2.50");
        assertThat(item.brandCost()).isEqualByComparingTo("230.00");
        assertThat(item.genericCost()).isEqualByComparingTo("37.50");   // not ₹25: 15 tablets are needed, a pack has 10
        assertThat(item.getSaving()).isEqualByComparingTo("192.50");
        assertThat(item.getSavingPercent()).isEqualTo(84);
        assertThat(ReportService.quantityLine(item)).isEqualTo("15 tablets for the course");
    }

    @Test
    void unknownCourseComparesOneBrandPackWithTheSameNumberOfGenericTablets() {
        // Dolo 650 SOS: one strip of 15 (₹100) vs 15 generic tablets at ₹2 each
        var item = ComparisonItem.matched(new PrescribedMedicine("Dolo 650", "Paracetamol", "650mg", "SOS", ""),
                med(100, 15, 20, 10), true);
        assertThat(item.basis()).isEqualTo("pack");
        assertThat(item.quantity()).isEqualTo(15);
        assertThat(item.brandCost()).isEqualByComparingTo("100.00");
        assertThat(item.genericCost()).isEqualByComparingTo("30.00");
        assertThat(ReportService.quantityLine(item)).isEqualTo("1 pack of 15 (course length not written)");
    }

    @Test
    void catalogSavingPercentIsPerTablet() {
        assertThat(med(230, 15, 25, 10).getSavingPercent()).isEqualTo(84);   // pack-for-pack would wrongly say 89%
        // pack sizes missing: falls back to the number in "Strip of 15", generic same as brand
        var m = med(230, null, 25, null);
        m.setPack("Strip of 15");
        assertThat(m.effectiveBrandPack()).isEqualTo(15);
        assertThat(m.getSavingPercent()).isEqualTo(89);
    }

    private static Medicine med(int brandMrp, Integer brandPack, int genericMrp, Integer genericPack) {
        var m = new Medicine();
        m.setBrandName("Brand");
        m.setSalt("Salt");
        m.setStrength("1mg");
        m.setForm("Tablet");
        m.setRelease("IR");
        m.setGenericName("Generic");
        m.setBrandMrp(BigDecimal.valueOf(brandMrp));
        m.setGenericMrp(BigDecimal.valueOf(genericMrp));
        m.setBrandPackSize(brandPack);
        m.setGenericPackSize(genericPack);
        return m;
    }
}
