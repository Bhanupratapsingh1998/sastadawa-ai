package com.sastadawa.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One medicine as read from the prescription photo by Gemini.
 * form: Tablet / Capsule / Syrup ... as written ("Tab.", "Cap.", "Syp."), "" if not written.
 * release: modifier written after the name (SR, ER, XR, CR, MR, DR, OD), "" if none.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PrescribedMedicine(String name, String salt, String strength, String form, String release,
                                 String dosage, String duration) {
    public PrescribedMedicine {
        name = clean(name);
        salt = clean(salt);
        strength = clean(strength);
        form = clean(form);
        release = clean(release);
        dosage = clean(dosage).replaceAll("\\s*[x×]$", "");
        duration = clean(duration).replaceAll("^[x×]\\s*", "");   // "x 5d" -> "5d" (the UI adds the ×)
    }

    /** Without form / release (older saved results, tests). */
    public PrescribedMedicine(String name, String salt, String strength, String dosage, String duration) {
        this(name, salt, strength, "", "", dosage, duration);
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
