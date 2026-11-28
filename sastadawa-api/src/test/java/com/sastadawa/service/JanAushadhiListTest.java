package com.sastadawa.service;

import com.opencsv.bean.CsvToBeanBuilder;
import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.JanAushadhiProduct;
import com.sastadawa.model.Medicine;
import com.sastadawa.model.PrescribedMedicine;
import com.sastadawa.repository.JanAushadhiRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Runs against the real official list bundled in src/main/resources. */
class JanAushadhiListTest {

    static JanAushadhiService ja;
    static List<Medicine> catalog;
    static final MatchService matcher = new MatchService();

    @BeforeAll
    static void load() throws Exception {
        ja = new JanAushadhiService(mock(JanAushadhiRepository.class), "target/no-uploaded-list.csv");
        ja.loadOnStartup();
        try (var r = new InputStreamReader(new ClassPathResource("medicines.csv").getInputStream(), StandardCharsets.UTF_8)) {
            catalog = new CsvToBeanBuilder<Medicine>(r).withType(Medicine.class).build().parse();
        }
    }

    @Test
    void loadsTheOfficialList() {
        assertThat(ja.info().total()).isEqualTo(2453);
        assertThat(ja.info().priced()).isEqualTo(2453 - 353);   // MRP 0 = "under process"
    }

    @Test
    void parsesOfficialNames() {
        var p = parse("Pantoprazole Gastro Resistant Tablets IP 40 mg", "10's");
        assertThat(p.getSaltKey()).isEqualTo("pantoprazole");
        assertThat(p.getStrengthKey()).isEqualTo("40mg");
        assertThat(p.getForm()).isEqualTo("tablet");
        assertThat(p.getReleaseType()).isEqualTo("IR");   // PPIs are always gastro-resistant
        assertThat(p.getUnitCount()).isEqualTo(10);

        var aug = parse("Amoxycillin 500mg and Potassium Clavulanate 125mg Tablets IP", "6's");
        assertThat(aug.getSaltKey()).isEqualTo(MatchService.normSalt("Amoxicillin + Clavulanic acid"));
        assertThat(aug.getStrengthKey()).isEqualTo("625mg");

        var sr = parse("Metformin Hydrochloride Prolonged release Tablets IP 500 mg", "10's");
        assertThat(sr.getSaltKey()).isEqualTo("metformin");
        assertThat(sr.getReleaseType()).isEqualTo("ER");

        var thy = parse("Thyroxine Sodium Tablets IP 50mcg", "100's in Bottle");
        assertThat(thy.getSaltKey()).isEqualTo("levothyroxine");
        assertThat(thy.getUnitCount()).isEqualTo(100);

        var cal = parse("Calcium 500mg and Vitamin D3 250IU Tablets IP", "10's");
        assertThat(cal.getSaltKey()).isEqualTo("calcium+vitamind3");

        var mixed = parse("Pantoprazole 40mg (Gastro-resistant) and Domperidone 30mg (Prolonged Release) Capsules IP", "10's");
        assertThat(mixed.getReleaseType()).isEqualTo("MIXED");
        assertThat(mixed.getForm()).isEqualTo("capsule");

        assertThat(JanAushadhiService.unitCount("30 ml")).isEqualTo(1);
        assertThat(JanAushadhiService.unitCount("Pack of 4 Sanitary Napkins")).isEqualTo(4);
    }

    @Test
    void everyCatalogBrandFindsItsOfficialGenericBySaltStrengthAndForm() {
        // without using the drug code column: the parser alone must land on the same official product
        Map<String, Integer> found = catalog.stream().collect(Collectors.toMap(Medicine::getBrandName,
                m -> ja.find(matcher.identity(m)).map(JanAushadhiProduct::getDrugCode).orElse(-1)));
        assertThat(found).containsEntry("Augmentin 625", 39)
                .containsEntry("Azithral 500", 72)
                .containsEntry("Pan 40", 212)
                .containsEntry("Dolo 650", 511)
                .containsEntry("Glycomet 500", 145)
                .containsEntry("Glycomet SR 500", 372)
                .containsEntry("Telma 40", 300)
                .containsEntry("Amlong 5", 264)
                .containsEntry("Atorva 10", 266)
                .containsEntry("Thyronorm 50", 1221)
                .containsEntry("Shelcal 500", 220);
    }

    @Test
    void medicineNotInOurBrandCatalogStillGetsTheOfficialGeneric() {
        var p = new PrescribedMedicine("Montair 10", "Montelukast Sodium", "10mg", "Tablet", "", "0-0-1", "30 days");
        Optional<JanAushadhiProduct> g = ja.find(matcher.identity(p));
        assertThat(g).get().extracting(JanAushadhiProduct::getDrugCode).isEqualTo(251);

        var item = ComparisonItem.fromJanAushadhi(p, null, g.get(), true);
        assertThat(item.matched()).isTrue();
        assertThat(item.brandPriceKnown()).isFalse();   // brand MRP unknown: generic shown, no saving claimed
        assertThat(item.isCompared()).isFalse();
        assertThat(item.getSaving()).isEqualByComparingTo("0");
        assertThat(item.genericCost()).isEqualByComparingTo("61.26");   // ₹20.42 / 10 x 30 tablets
        assertThat(item.drugCode()).isEqualTo("251");
    }

    @Test
    void wrongReleaseOrStrengthNeverMatches() {
        // plain metformin must not land on the prolonged-release product, and vice versa
        var plain = ja.find(matcher.identity(new PrescribedMedicine("Glycomet 500", "Metformin", "500mg", "Tablet", "", "", "")));
        var sr = ja.find(matcher.identity(new PrescribedMedicine("Glycomet SR 500", "Metformin", "500mg", "Tablet", "SR", "", "")));
        assertThat(plain).get().extracting(JanAushadhiProduct::getDrugCode).isEqualTo(145);
        assertThat(sr).get().extracting(JanAushadhiProduct::getDrugCode).isEqualTo(372);
        // Rosuvastatin 10mg: the plain tablet (code 759), not the combinations with fenofibrate / aspirin
        assertThat(ja.find(matcher.identity(new PrescribedMedicine("Rosuvas 10", "Rosuvastatin", "10mg", "Tablet", "", "", ""))))
                .get().extracting(JanAushadhiProduct::getDrugCode).isEqualTo(759);
        // Zifi 200 (rx3) -> Cefixime Tablets IP 200 mg
        assertThat(ja.find(matcher.identity(new PrescribedMedicine("Zifi 200", "Cefixime", "200mg", "Tablet", "", "", ""))))
                .get().extracting(JanAushadhiProduct::getDrugCode).isEqualTo(55);
        // Pantoprazole 20mg isn't sold by Jan Aushadhi (only 40mg): no guess
        assertThat(ja.find(matcher.identity(new PrescribedMedicine("Pan 20", "Pantoprazole", "20mg", "Tablet", "", "", "")))).isEmpty();
        // a syrup is never matched to tablets
        assertThat(ja.find(matcher.identity(new PrescribedMedicine("Zifi 200", "Cefixime", "200mg", "Syrup", "", "", "")))).isEmpty();
    }

    @Test
    void pan40OnAPrescriptionMatchesTheGastroResistantCatalogRowAndCode212() {
        var p = new PrescribedMedicine("Pan 40", "Pantoprazole", "40mg", "Tablet", "", "1-0-0", "15 days");
        var brand = matcher.match(p, catalog);
        assertThat(brand).isPresent();
        var g = ja.byCode(Integer.valueOf(brand.get().medicine().getDrugCode()));
        var item = ComparisonItem.fromJanAushadhi(p, brand.get().medicine(), g.get(), true);
        assertThat(item.genericCost()).isEqualByComparingTo("18.71");   // ₹12.47 / 10 x 15
        assertThat(item.brandCost()).isEqualByComparingTo("230.00");    // sample brand MRP ₹230 / 15 x 15
        assertThat(item.isCompared()).isTrue();
    }

    private static JanAushadhiProduct parse(String name, String unit) {
        var p = new JanAushadhiProduct();
        p.setGenericName(name);
        p.setUnitSize(unit);
        p.setMrp(BigDecimal.ONE);
        JanAushadhiService.parseInto(p);
        return p;
    }
}
