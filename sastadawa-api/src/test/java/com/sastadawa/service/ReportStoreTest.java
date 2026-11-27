package com.sastadawa.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.PrescribedMedicine;
import com.sastadawa.model.Prescription;
import com.sastadawa.model.ScanResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportStoreTest {

    @TempDir Path dir;

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    @Test
    void readsPrescriptionDates() {
        assertThat(ReportStore.parseDay("26/11/26")).isEqualTo(LocalDate.of(2026, 11, 26));
        assertThat(ReportStore.parseDay("Dt. 20-11-2026")).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(ReportStore.parseDay("5.3.26")).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(ReportStore.parseDay("26 Nov 2026")).isEqualTo(LocalDate.of(2026, 11, 26));
        assertThat(ReportStore.parseDay("26th November, 2026")).isEqualTo(LocalDate.of(2026, 11, 26));
        assertThat(ReportStore.parseDay("not a date")).isNull();
        assertThat(ReportStore.parseDay("45/13/26")).isNull();
    }

    @Test
    void samePrescriptionIsSavedOnceAndSurvivesRestart() {
        var store = new ReportStore(dir.toString(), mapper);
        store.save(result("SD-2711-0001", "Dr. S. Iyer", "20/11/26", "Glycomet 500", "Telma 40"));
        var again = store.save(result("SD-2711-0007", "Dr. S. Iyer, M.B.B.S.", "20/11/26", "Telma 40", "Glycomet 500"));
        store.save(result("SD-2711-0003", "Dr. R. Verma", "24/11/26", "Thyronorm 50"));

        assertThat(store.all()).hasSize(2);
        assertThat(again.scanCount()).isEqualTo(2);
        assertThat(again.result().scanId()).isEqualTo("SD-2711-0007");
        // newest prescription date first
        assertThat(store.all().get(0).prescriptionDay()).isEqualTo(LocalDate.of(2026, 11, 24));

        var reloaded = new ReportStore(dir.toString(), mapper);
        assertThat(reloaded.all()).hasSize(2);
        assertThat(reloaded.byScanId("SD-2711-0007")).isPresent();
        assertThat(reloaded.maxSequence()).isEqualTo(7);
        assertThat(reloaded.delete("SD-2711-0003")).isTrue();
        assertThat(new ReportStore(dir.toString(), mapper).all()).hasSize(1);
    }

    @Test
    void differentDoctorOrDateIsADifferentPrescription() {
        var store = new ReportStore(dir.toString(), mapper);
        store.save(result("SD-1", "Dr. S. Iyer", "20/11/26", "Glycomet 500"));
        store.save(result("SD-2", "Dr. S. Iyer", "21/11/26", "Glycomet 500"));
        store.save(result("SD-3", "Dr. K. Nair", "20/11/26", "Glycomet 500"));
        // nothing to identify it by: each scan kept on its own, dated by the scan day
        store.save(result("SD-4", "", "", "Glycomet 500"));
        store.save(result("SD-5", "", "", "Glycomet 500"));
        assertThat(store.all()).hasSize(5);
        assertThat(store.all().stream().filter(e -> !e.dateFromPrescription()).count()).isEqualTo(2);
    }

    private static ScanResult result(String id, String doctor, String date, String... meds) {
        var items = java.util.Arrays.stream(meds)
                .map(m -> ComparisonItem.noMatch(new PrescribedMedicine(m, "", "", "", "")))
                .toList();
        return ScanResult.of(id, Instant.parse("2026-11-27T10:00:00Z"), new Prescription(doctor, date, List.of()),
                "", items, "{}", "test");
    }
}
