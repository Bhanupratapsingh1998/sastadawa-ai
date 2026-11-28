package com.sastadawa.service;

import com.sastadawa.model.Medicine;
import com.sastadawa.model.PrescribedMedicine;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the prescribed BRAND in the brand catalog (for its price), and normalises medicines so their generic can be
 * found in the official Jan Aushadhi list. A generic is used only when all four agree: same salt, same strength,
 * same dosage form (tablet / capsule / syrup ...) and same release type (normal vs SR/ER vs DR vs MR). Both sides
 * are normalised first, so "Amoxicillin + Clavulanic Acid 500mg+125mg" matches "Amoxicillin+Clavulanic acid 625mg".
 * If nothing matches the UI shows "No generic found". Matching is plain code, never AI.
 */
@Service
public class MatchService {

    /** The catalog row, and whether the prescription stated the form (Tab./Cap./Syp.) so it could be cross-checked. */
    public record Match(Medicine medicine, boolean formWritten) { }

    /** What a medicine is, normalised: used to find its generic in the official Jan Aushadhi list. */
    public record Identity(String salt, String strength, String form, String release) { }

    public Identity identity(PrescribedMedicine p) {
        String salt = normSalt(p.salt());
        return new Identity(salt, normStrength(p.strength()),
                normForm(p.form().isBlank() ? formFromName(p.name()) : p.form()),
                effectiveRelease(salt, normRelease(p.release().isBlank() ? releaseFromName(p.name()) : p.release())));
    }

    public Identity identity(Medicine m) {
        String salt = normSalt(m.getSalt());
        return new Identity(salt, normStrength(m.getStrength()), normForm(m.getForm()),
                effectiveRelease(salt, normRelease(m.getRelease())));
    }

    /**
     * Proton-pump inhibitors (pantoprazole, rabeprazole, omeprazole ...) are always gastro-resistant tablets / capsules,
     * whether or not the name says so ("Pan 40" vs "Pantoprazole Gastro Resistant Tablets"), so DR counts as normal there.
     */
    static String effectiveRelease(String saltKey, String release) {
        return "DR".equals(release) && saltKey != null && saltKey.contains("prazole") && !saltKey.contains("+") ? "IR" : release;
    }

    /** Equal strengths, or the prescription names only the main part of a combination (Calcium 500mg vs 500mg + 250IU D3). */
    static boolean strengthMatches(String ai, String product) {
        if (sameStrength(ai, product)) return true;
        if (ai.contains("+") || !product.contains("+")) return false;
        String aiUnit = ai.replaceAll("^[\\d.]+", "");
        for (String part : product.split("\\+")) {
            if (part.replaceAll("^[\\d.]+", "").equals(aiUnit) && sameStrength(ai, part)) return true;
        }
        return false;
    }

    private static final Map<String, String> FORMS = Map.ofEntries(
            Map.entry("tab", "tablet"), Map.entry("tabs", "tablet"), Map.entry("tablet", "tablet"), Map.entry("tablets", "tablet"),
            Map.entry("cap", "capsule"), Map.entry("caps", "capsule"), Map.entry("capsule", "capsule"), Map.entry("capsules", "capsule"),
            Map.entry("syp", "syrup"), Map.entry("syr", "syrup"), Map.entry("syrup", "syrup"),
            Map.entry("susp", "suspension"), Map.entry("suspension", "suspension"),
            Map.entry("inj", "injection"), Map.entry("injection", "injection"),
            Map.entry("drop", "drops"), Map.entry("drops", "drops"),
            Map.entry("oint", "ointment"), Map.entry("ointment", "ointment"), Map.entry("cream", "cream"), Map.entry("gel", "gel"),
            Map.entry("inh", "inhaler"), Map.entry("inhaler", "inhaler"), Map.entry("sachet", "sachet"));

    /** Release modifiers grouped by how the drug is released. Different groups are never interchangeable. */
    private static final Map<String, String> RELEASES = Map.ofEntries(
            Map.entry("ir", "IR"),
            Map.entry("sr", "ER"), Map.entry("er", "ER"), Map.entry("xr", "ER"), Map.entry("xl", "ER"),
            Map.entry("cr", "ER"), Map.entry("pr", "ER"), Map.entry("la", "ER"), Map.entry("od", "ER"),
            Map.entry("dr", "DR"), Map.entry("ec", "DR"),
            Map.entry("mr", "MR"));

    private static final Pattern RELEASE_IN_NAME = Pattern.compile("(?i)(?:^|[\\s\\-])(SR|ER|XR|XL|CR|PR|LA|OD|DR|EC|MR)(?=$|[\\s\\-\\d])");

    /** Salt-form words that do not change the active ingredient (e.g. "Pantoprazole Sodium"). */
    private static final Set<String> SALT_FORMS = Set.of(
            "sodium", "potassium", "hydrochloride", "hcl", "hydrobromide", "besylate", "besilate", "maleate",
            "succinate", "tartrate", "fumarate", "mesylate", "citrate", "trihydrate", "dihydrate", "monohydrate",
            "sulphate", "sulfate", "phosphate", "acetate", "carbonate", "acid", "magnesium", "ip", "bp", "usp");

    private static final Map<String, String> SYNONYMS = Map.of(
            "acetaminophen", "paracetamol",
            "cholecalciferol", "vitamind3",
            "vitd3", "vitamind3",
            "amoxycillin", "amoxicillin",
            "clavulanate", "clavulanic",
            "thyroxine", "levothyroxine",          // the official list says "Thyroxine Sodium"
            "lthyroxine", "levothyroxine",
            "frusemide", "furosemide",             // the official list uses the British names
            "torasemide", "torsemide",
            "calciumcarbonate", "calcium");

    private static final Pattern DOSE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(mcg|µg|ug|mg|g|ml|iu|%)");
    private static final Pattern FORM_PREFIX = Pattern.compile(
            "^(tab|tabs|tablet|cap|caps|capsule|syp|syrup|inj|injection|susp|oint|drops?)\\.?\\s+", Pattern.CASE_INSENSITIVE);

    public Optional<Match> match(PrescribedMedicine p, List<Medicine> catalog) {
        String salt = normSalt(p.salt());
        String strength = normStrength(p.strength());
        String form = normForm(p.form().isBlank() ? formFromName(p.name()) : p.form());
        String release = effectiveRelease(salt, normRelease(p.release().isBlank() ? releaseFromName(p.name()) : p.release()));

        // Same dosage form (when the prescription says it) and always the same release type.
        // A plain "Glycomet 500" never becomes an SR generic, and "Glycomet SR 500" never becomes a plain one.
        java.util.function.Predicate<Medicine> sameFormulation = c ->
                (form.isEmpty() || form.equals(normForm(c.getForm())))
                        && release.equals(effectiveRelease(normSalt(c.getSalt()), normRelease(c.getRelease())));

        // The catalog row gives the BRAND price, so it must be the same brand: another brand with the same salt
        // (Crocin for Calpol, Pan 40 for Pantocid 40) has a different price. The generic is found separately, by salt.

        // 1. Exact brand name, cross-checked against the catalog so a misread can't slip through:
        //    strength and formulation must agree and every salt the AI read must be in the catalog salt
        //    (e.g. AI "Calcium Carbonate" for Shelcal 500 = catalog "Calcium + Vitamin D3").
        String brand = normBrand(p.name());
        if (brand.isEmpty()) return Optional.empty();
        Optional<Medicine> exact = catalog.stream()
                .filter(c -> normBrand(c.getBrandName()).equals(brand))
                .filter(c -> salt.isEmpty() || saltWithin(salt, normSalt(c.getSalt())))
                .filter(c -> strength.isEmpty() || sameStrength(strength, normStrength(c.getStrength())))
                .filter(sameFormulation)
                .findFirst();
        if (exact.isPresent()) return Optional.of(new Match(exact.get(), !form.isEmpty()));

        // 2. Same brand written differently ("Augmentin 625 Duo" for Augmentin 625): the brand word must be the same
        //    AND the full salt, strength and formulation must agree.
        String family = brandWord(p.name());
        if (family.isEmpty() || salt.isEmpty() || strength.isEmpty()) return Optional.empty();
        return catalog.stream()
                .filter(c -> brandWord(c.getBrandName()).equals(family))
                .filter(c -> normSalt(c.getSalt()).equals(salt) && sameStrength(strength, normStrength(c.getStrength())))
                .filter(sameFormulation)
                .findFirst()
                .map(c -> new Match(c, !form.isEmpty()));
    }

    /** The brand word: "Tab. Augmentin 625 Duo" -> "augmentin", "Taxim-O 200" -> "taxim"; "" if there is none. */
    static String brandWord(String name) {
        if (name == null) return "";
        String noPrefix = FORM_PREFIX.matcher(name.trim()).replaceFirst("").toLowerCase(Locale.ROOT);
        for (String w : noPrefix.split("[^a-z0-9]+")) {
            if (w.matches("[a-z]{3,}")) return w;
        }
        return "";
    }

    /** "Tab" / "Tablets" -> "tablet"; unknown forms are compared as written; "" if not given. */
    static String normForm(String s) {
        if (s == null || s.isBlank()) return "";
        String key = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return FORMS.getOrDefault(key, key);
    }

    /** "", "IR" -> IR; SR/ER/XR/XL/CR/PR/LA/OD -> ER; DR/EC -> DR; MR -> MR. */
    static String normRelease(String s) {
        if (s == null || s.isBlank()) return "IR";
        String key = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return RELEASES.getOrDefault(key, key.toUpperCase(Locale.ROOT));
    }

    /** "Tab. Pan 40" -> "Tab"; "" when the name has no form prefix. */
    static String formFromName(String name) {
        Matcher m = FORM_PREFIX.matcher(name == null ? "" : name.trim());
        return m.find() ? m.group(1) : "";
    }

    /** "Glycomet SR 500" / "Glycomet 500 SR" -> "SR"; "" when no release modifier is written. */
    static String releaseFromName(String name) {
        Matcher m = RELEASE_IN_NAME.matcher(name == null ? "" : name);
        return m.find() ? m.group(1) : "";
    }

    /** Equal strengths; a bare number from the AI ("500", unit not written) matches the catalog's number in any unit. */
    static boolean sameStrength(String ai, String catalog) {
        if (ai.equals(catalog)) return true;
        if (ai.matches("\\d+(\\.\\d+)?(\\+\\d+(\\.\\d+)?)*")) {
            BigDecimal aiTotal = Arrays.stream(ai.split("\\+")).map(BigDecimal::new).reduce(BigDecimal.ZERO, BigDecimal::add);
            Matcher m = Pattern.compile("^(\\d+(?:\\.\\d+)?)[a-z%]+$").matcher(catalog);
            return m.matches() && new BigDecimal(m.group(1)).compareTo(aiTotal) == 0;
        }
        return false;
    }

    /** Every ingredient the AI read is part of the catalog salt. */
    static boolean saltWithin(String ai, String catalog) {
        Set<String> cat = Set.of(catalog.split("\\+"));
        return Arrays.stream(ai.split("\\+")).allMatch(cat::contains);
    }

    static String normSalt(String s) {
        if (s == null || s.isBlank()) return "";
        String cleaned = DOSE.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ");
        return Arrays.stream(cleaned.split("\\+|,|&|/|\\band\\b|\\bwith\\b"))
                .map(MatchService::normIngredient)
                .filter(x -> !x.isEmpty())
                .sorted()
                .collect(Collectors.joining("+"));
    }

    private static String normIngredient(String part) {
        List<String> words = new ArrayList<>(Arrays.stream(part.trim().split("[^a-z0-9]+"))
                .filter(w -> !w.isEmpty()).toList());
        if (words.size() > 1) {
            List<String> kept = words.stream().filter(w -> !SALT_FORMS.contains(w)).toList();
            if (!kept.isEmpty()) words = new ArrayList<>(kept);
        }
        String joined = String.join("", words);
        return SYNONYMS.getOrDefault(joined, joined);
    }

    /** "40 mg" -> "40mg"; "500mg + 125mg" -> "625mg"; "0.5 mg" -> "0.5mg"; "50 µg" -> "50mcg". */
    static String normStrength(String s) {
        if (s == null || s.isBlank()) return "";
        Matcher m = DOSE.matcher(s.toLowerCase(Locale.ROOT));
        Map<String, BigDecimal> byUnit = new LinkedHashMap<>();
        while (m.find()) {
            String unit = switch (m.group(2)) {
                case "µg", "ug" -> "mcg";
                default -> m.group(2);
            };
            byUnit.merge(unit, new BigDecimal(m.group(1)), BigDecimal::add);
        }
        if (byUnit.isEmpty()) return s.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        return byUnit.entrySet().stream()
                .map(e -> e.getValue().stripTrailingZeros().toPlainString() + e.getKey())
                .collect(Collectors.joining("+"));
    }

    /** Brand without form prefix and release modifier: "Tab. Glycomet-SR 500" and "Glycomet 500 SR" -> "glycomet500". */
    static String normBrand(String s) {
        if (s == null) return "";
        String noPrefix = FORM_PREFIX.matcher(s.trim()).replaceFirst("");
        return RELEASE_IN_NAME.matcher(noPrefix).replaceAll(" ").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
