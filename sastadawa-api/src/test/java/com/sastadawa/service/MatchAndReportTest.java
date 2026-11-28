package com.sastadawa.service;

import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.Medicine;
import com.sastadawa.model.PrescribedMedicine;
import com.sastadawa.model.Prescription;
import com.sastadawa.model.ScanResult;
import com.sastadawa.model.StepEvent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MatchAndReportTest {

    private final MatchService matcher = new MatchService();
    private final List<Medicine> catalog = List.of(
            med("Augmentin 625", "Amoxicillin + Clavulanic acid", "625mg", "Tablet", "IR", 520, "Amoxyclav 625", 75),
            med("Pan 40", "Pantoprazole", "40mg", "Tablet", "IR", 230, "Pantoprazole 40", 25),
            med("Dolo 650", "Paracetamol", "650mg", "Tablet", "IR", 100, "Paracetamol 650", 20),
            med("Thyronorm 50", "Levothyroxine", "50mcg", "Tablet", "IR", 180, "Levothyroxine 50", 45),
            med("Shelcal 500", "Calcium + Vitamin D3", "500mg", "Tablet", "IR", 130, "Calcium + Vit D3", 25),
            med("Glycomet 500", "Metformin", "500mg", "Tablet", "IR", 45, "Metformin 500", 10),
            med("Glycomet SR 500", "Metformin", "500mg", "Tablet", "SR", 90, "Metformin SR 500", 15),
            med("Calpol Syrup", "Paracetamol", "250mg", "Syrup", "IR", 60, "Paracetamol Syrup 250", 15));

    private Optional<String> generic(PrescribedMedicine p) {
        return matcher.match(p, catalog).map(m -> m.medicine().getGenericName());
    }

    @Test
    void normalisesSaltStrengthFormAndRelease() {
        assertThat(MatchService.normSalt("Amoxicillin + Clavulanic Acid")).isEqualTo(MatchService.normSalt("Amoxycillin+Clavulanate Potassium"));
        assertThat(MatchService.normSalt("Pantoprazole Sodium")).isEqualTo("pantoprazole");
        assertThat(MatchService.normSalt("Calcium + Vit D3")).isEqualTo(MatchService.normSalt("Calcium + Vitamin D3"));
        assertThat(MatchService.normStrength("40 mg")).isEqualTo("40mg");
        assertThat(MatchService.normStrength("500mg + 125mg")).isEqualTo("625mg");
        assertThat(MatchService.normStrength("50 µg")).isEqualTo("50mcg");
        assertThat(MatchService.normBrand("Tab. Pan 40")).isEqualTo("pan40");
        assertThat(MatchService.normBrand("Glycomet-SR 500")).isEqualTo(MatchService.normBrand("Glycomet 500 SR"));
        assertThat(MatchService.normForm("Tab.")).isEqualTo("tablet");
        assertThat(MatchService.normForm("Caps")).isEqualTo("capsule");
        assertThat(MatchService.normRelease("")).isEqualTo("IR");
        assertThat(MatchService.normRelease("XR")).isEqualTo(MatchService.normRelease("SR"));
        assertThat(MatchService.normRelease("EC")).isEqualTo("DR");
        assertThat(MatchService.releaseFromName("Glycomet 500 SR")).isEqualTo("SR");
        assertThat(MatchService.releaseFromName("Dolo 650")).isEmpty();
    }

    @Test
    void matchesBySaltAndStrength() {
        var p = new PrescribedMedicine("Augmentin 625", "Amoxicillin + Clavulanic Acid", "500mg + 125mg", "1-0-1", "5 days");
        assertThat(generic(p)).contains("Amoxyclav 625");
    }

    @Test
    void wrongStrengthIsNotMatched() {
        assertThat(generic(new PrescribedMedicine("Pan 20", "Pantoprazole", "20mg", "", ""))).isEmpty();
    }

    @Test
    void releaseTypeMustMatch() {
        // plain metformin -> plain generic, never SR
        assertThat(generic(new PrescribedMedicine("Glycomet 500", "Metformin", "500mg", "Tablet", "", "", ""))).contains("Metformin 500");
        // SR written as a field or only in the name -> SR generic, never plain
        assertThat(generic(new PrescribedMedicine("Glycomet 500 SR", "Metformin", "500mg", "Tablet", "SR", "", ""))).contains("Metformin SR 500");
        assertThat(generic(new PrescribedMedicine("Glycomet SR 500", "Metformin", "500mg", "Tablet", "", "", ""))).contains("Metformin SR 500");
        // XR is the same extended-release family as SR
        assertThat(generic(new PrescribedMedicine("Glycomet XR 500", "Metformin", "500mg", "Tablet", "XR", "", ""))).contains("Metformin SR 500");
        // MR has no generic in the catalog -> no match (no fallback to plain or SR)
        assertThat(generic(new PrescribedMedicine("Metformin MR", "Metformin", "500mg", "Tablet", "MR", "", ""))).isEmpty();
    }

    @Test
    void dosageFormMustMatch() {
        // tablet prescribed -> tablet generic; syrup prescribed with tablet strength -> nothing
        assertThat(generic(new PrescribedMedicine("Dolo 650", "Paracetamol", "650mg", "Tablet", "", "", ""))).contains("Paracetamol 650");
        assertThat(generic(new PrescribedMedicine("Dolo 650 syrup", "Paracetamol", "650mg", "Syrup", "", "", ""))).isEmpty();
        assertThat(generic(new PrescribedMedicine("Calpol", "Paracetamol", "250mg", "Syp", "", "", ""))).contains("Paracetamol Syrup 250");
        assertThat(generic(new PrescribedMedicine("Calpol", "Paracetamol", "250mg", "Tablet", "", "", ""))).isEmpty();
        // form taken from the name prefix when the form field is empty
        assertThat(generic(new PrescribedMedicine("Cap. Dolo 650", "Paracetamol", "650mg", "", "", "", ""))).isEmpty();
        // form not written at all: still matched, but flagged so the UI asks to confirm the form
        var m = matcher.match(new PrescribedMedicine("Pan 40", "Pantoprazole", "40mg", "", ""), catalog);
        assertThat(m).isPresent();
        assertThat(m.get().formWritten()).isFalse();
    }

    @Test
    void brandFallbackOnlyWhenSaltAgrees() {
        assertThat(generic(new PrescribedMedicine("Tab. Dolo 650", "", "", "SOS", ""))).isPresent();
        assertThat(generic(new PrescribedMedicine("Dolo 650", "Ibuprofen", "", "", ""))).isEmpty();
    }

    @Test
    void realGeminiReads() {
        // unit not written on the prescription: "Paracetamol 650" must match 650mg, but not 500
        assertThat(generic(new PrescribedMedicine("Dolo 650", "Paracetamol", "650", "", ""))).isPresent();
        assertThat(generic(new PrescribedMedicine("Crocin", "Paracetamol", "500", "", ""))).isEmpty();
        // Shelcal read as "Calcium Carbonate": exact brand + partial salt is accepted, wrong strength is not
        assertThat(generic(new PrescribedMedicine("Shelcal 500", "Calcium Carbonate", "500", "", ""))).isPresent();
        assertThat(generic(new PrescribedMedicine("Shelcal 500", "Calcium Carbonate", "250mg", "", ""))).isEmpty();
        // a different salt alone never matches by salt + strength
        assertThat(generic(new PrescribedMedicine("Calcimax", "Calcium Carbonate", "500mg", "", ""))).isEmpty();
    }

    @Test
    void anotherBrandNeverLendsItsPrice() {
        // same salt and strength, different brand: no brand row (its price would be wrong); the generic is still
        // found from the official list by salt, and the brand price shows as "not in catalog"
        assertThat(generic(new PrescribedMedicine("Pantocid 40", "Pantoprazole", "40mg", "Tablet", "", "", ""))).isEmpty();
        assertThat(generic(new PrescribedMedicine("Glyciphage XR", "Metformin", "500mg", "Tablet", "XR", "", ""))).isEmpty();
        assertThat(generic(new PrescribedMedicine("Pantoprazole 40", "Pantoprazole", "40mg", "Tablet", "", "", ""))).isEmpty();
        // the same brand written with extra words still finds its row, but only with the full salt and strength
        assertThat(generic(new PrescribedMedicine("Augmentin 625 Duo Tablet", "Amoxicillin + Clavulanic acid", "625mg", "", "", "", "")))
                .contains("Amoxyclav 625");
        assertThat(generic(new PrescribedMedicine("Augmentin 375", "Amoxicillin + Clavulanic acid", "375mg", "", "", "", ""))).isEmpty();
        assertThat(generic(new PrescribedMedicine("Augmentin Duo", "", "", "", "", "", ""))).isEmpty();
        assertThat(MatchService.brandWord("Tab. Taxim-O 200")).isEqualTo("taxim");
        assertThat(MatchService.brandWord("Tab. Pan 40")).isEqualTo("pan");
    }

    @Test
    void totalsCountMatchedOnly() {
        var items = List.of(
                ComparisonItem.matched(new PrescribedMedicine("Augmentin 625", "", "", "", ""), catalog.get(0), true),
                ComparisonItem.matched(new PrescribedMedicine("Pan 40", "", "", "", ""), catalog.get(1), true),
                ComparisonItem.matched(new PrescribedMedicine("Dolo 650", "", "", "", ""), catalog.get(2), true),
                ComparisonItem.noMatch(new PrescribedMedicine("Rare 10", "Unknownium", "10mg", "", "")));
        var r = ScanResult.of("SD-0000-0001", Instant.now(), new Prescription("Dr. A. Mehta, MBBS", "", List.of()),
                "a@b.c", items, "{}", "test");
        assertThat(r.brandTotal()).isEqualByComparingTo("850");
        assertThat(r.genericTotal()).isEqualByComparingTo("120");
        assertThat(r.totalSaving()).isEqualByComparingTo("730");
        assertThat(r.savingPercent()).isEqualTo(86);
        assertThat(r.matchedCount()).isEqualTo(3);
        assertThat(items.get(0).getSavingPercent()).isEqualTo(86);
        assertThat(items.get(1).getSavingPercent()).isEqualTo(89);
        assertThat(ComparisonItem.matched(new PrescribedMedicine("x", "", "", "", ""), catalog.get(6), true).getFormLabel())
                .isEqualTo("Tablet · SR");

        var withSteps = r.withSteps(List.of(StepEvent.done(1, "Read prescription", "4 medicines", 1100)), 5800);
        byte[] pdf = new ReportService().build(withSteps);
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    void emailLogoIsAPng() throws Exception {
        byte[] png = LogoImage.png();
        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        java.nio.file.Files.write(java.nio.file.Path.of("target", "email-logo.png"), png);
    }

    @Test
    void geminiParsesObjectAndArrayShapes() {
        var g = new GeminiService("", "", "m", 30000, 2, "", 75000);
        var p = g.parse("{\"doctor\":\"Dr X\",\"medicines\":[{\"name\":\"Glycomet 500 SR\",\"salt\":\"Metformin\",\"strength\":\"500mg\",\"form\":\"Tablet\",\"release\":\"SR\"}]}");
        assertThat(p.medicines()).hasSize(1);
        assertThat(p.medicines().get(0).release()).isEqualTo("SR");
        // older saved results without form / release still load
        assertThat(g.parse("```json\n[{\"name\":\"Pan 40\"},{\"name\":\"\",\"salt\":\"\"}]\n```").medicines()).hasSize(1);
    }

    private static Medicine med(String brand, String salt, String strength, String form, String release,
                                int mrp, String generic, int gmrp) {
        var m = new Medicine();
        m.setBrandName(brand);
        m.setSalt(salt);
        m.setStrength(strength);
        m.setForm(form);
        m.setRelease(release);
        m.setBrandMrp(BigDecimal.valueOf(mrp));
        m.setGenericName(generic);
        m.setGenericMrp(BigDecimal.valueOf(gmrp));
        return m;
    }
}
