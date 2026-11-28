package com.sastadawa.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** What Gemini read from the photo: the doctor line, the date and the medicines. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Prescription(String doctor, String date, List<PrescribedMedicine> medicines) {
    public Prescription {
        doctor = doctor == null ? "" : doctor.trim();
        date = date == null ? "" : date.trim();
        medicines = medicines == null ? List.of()
                : medicines.stream().filter(m -> m != null && !(m.name().isBlank() && m.salt().isBlank()))
                        .limit(20)   // same limit as typed medicines
                        .toList();
    }
}
