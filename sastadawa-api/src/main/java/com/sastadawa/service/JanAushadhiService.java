package com.sastadawa.service;

import com.opencsv.CSVReader;
import com.sastadawa.model.JanAushadhiProduct;
import com.sastadawa.repository.JanAushadhiRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The official Jan Aushadhi Product &amp; MRP List (CSV downloaded from janaushadhi.gov.in).
 * Generic names, prices, pack sizes and drug codes come only from here.
 *
 * Loaded at startup from data/janaushadhi-products.csv (the last upload) or the bundled copy, and replaced by
 * uploading a newer download on the Catalog page.
 */
@Service
public class JanAushadhiService {
    private static final Logger log = LoggerFactory.getLogger(JanAushadhiService.class);

    public record Info(int total, int priced, Instant loadedAt, String source) { }

    private static final Pattern DR = Pattern.compile("gastro[\\s-]*resistant|enteric[\\s-]*coated|delayed[\\s-]*release");
    private static final Pattern ER = Pattern.compile("(prolonged|extended|sustained|controlled)[\\s-]*release|\\b(sr|er|xr|cr|pr)\\b");
    private static final Pattern MR = Pattern.compile("modified[\\s-]*release|\\bmr\\b");
    private static final Pattern COUNT = Pattern.compile("^\\s*(\\d+)\\s*'?\\s*s\\b|pack of\\s*(\\d+)|^\\s*(\\d+)\\s*(tablets?|capsules?|sachets?)");
    /** Form words in the official names, most specific first. */
    private static final List<Map.Entry<Pattern, String>> FORMS = List.of(
            Map.entry(Pattern.compile("\\bsuspension\\b"), "suspension"),
            Map.entry(Pattern.compile("\\bsyrup\\b"), "syrup"),
            Map.entry(Pattern.compile("\\binjections?\\b|\\binfusion\\b"), "injection"),
            Map.entry(Pattern.compile("\\bcapsules?\\b"), "capsule"),
            Map.entry(Pattern.compile("\\btablets?\\b"), "tablet"),
            Map.entry(Pattern.compile("\\bdrops?\\b"), "drops"),
            Map.entry(Pattern.compile("\\bointment\\b"), "ointment"),
            Map.entry(Pattern.compile("\\bcream\\b"), "cream"),
            Map.entry(Pattern.compile("\\bgel\\b"), "gel"),
            Map.entry(Pattern.compile("\\binhaler\\b|\\brotacaps?\\b"), "inhaler"),
            Map.entry(Pattern.compile("\\bsachets?\\b|\\bgranules\\b"), "sachet"));
    /** Words that describe the product, not the ingredient, removed before reading the salt. */
    private static final Pattern NOISE = Pattern.compile(
            "\\(.*?\\)|gastro[\\s-]*resistant|enteric[\\s-]*coated|delayed[\\s-]*release|(prolonged|extended|sustained|controlled|modified)[\\s-]*release"
                    + "|\\b(tablets?|capsules?|injections?|infusion|oral|suspension|syrup|solution|drops?|ointment|cream|gel|inhaler|rotacaps?|sachets?|granules"
                    + "|ip|bp|usp|film[\\s-]*coated|dispersible|chewable|orally|disintegrating|uncoated|soft|hard|gelatin|for|per|each|ml|w/w|w/v|sr|er|xr|cr|pr|mr)\\b");

    private final JanAushadhiRepository repo;
    private final Path dataFile;
    private final Map<Integer, JanAushadhiProduct> byCode = new ConcurrentHashMap<>();
    private volatile List<JanAushadhiProduct> all = List.of();
    private volatile Info info = new Info(0, 0, null, "");

    public JanAushadhiService(JanAushadhiRepository repo,
                              @Value("${janaushadhi.data-file:data/janaushadhi-products.csv}") String dataFile) {
        this.repo = repo;
        this.dataFile = Path.of(dataFile);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStartup() {
        try {
            if (Files.isRegularFile(dataFile)) {
                try (InputStream in = Files.newInputStream(dataFile)) {
                    load(in, "uploaded list (" + dataFile.getFileName() + ")");
                }
            } else {
                try (InputStream in = new ClassPathResource("janaushadhi-products.csv").getInputStream()) {
                    load(in, "bundled official list (27 Nov 2026)");
                }
            }
        } catch (Exception e) {
            log.warn("Could not load the Jan Aushadhi product list: {}", e.getMessage());
        }
    }

    /** Replaces the list with a newer official download and keeps a copy so it survives a restart. */
    public Info upload(byte[] csv, String fileName) {
        int count = load(new ByteArrayInputStream(csv), "uploaded " + (fileName == null ? "list" : fileName));
        if (count == 0) throw new IllegalArgumentException("No products found. Upload the CSV from the Jan Aushadhi Product & MRP List page.");
        try {
            Files.createDirectories(dataFile.getParent());
            Files.write(dataFile, csv);
        } catch (IOException e) {
            log.warn("Could not keep a copy of the uploaded list", e);
        }
        return info;
    }

    public Info info() {
        return info;
    }

    /** Any product with this code, including ones whose MRP is still "under process". */
    public Optional<JanAushadhiProduct> anyByCode(Integer code) {
        return code == null ? Optional.empty() : Optional.ofNullable(byCode.get(code));
    }

    public Optional<JanAushadhiProduct> byCode(Integer code) {
        return code == null ? Optional.empty() : Optional.ofNullable(byCode.get(code)).filter(JanAushadhiProduct::isPriced);
    }

    /**
     * The cheapest priced product with the same salt, strength, form and release type.
     * If the prescription doesn't say the form, a tablet (or else a capsule) is used.
     */
    public Optional<JanAushadhiProduct> find(MatchService.Identity id) {
        if (id.salt().isEmpty() || id.strength().isEmpty()) return Optional.empty();
        List<JanAushadhiProduct> same = all.stream()
                .filter(JanAushadhiProduct::isPriced)
                .filter(p -> p.getSaltKey().equals(id.salt()))
                .filter(p -> MatchService.strengthMatches(id.strength(), p.getStrengthKey()))
                .filter(p -> p.getReleaseType().equals(id.release()))
                .toList();
        Comparator<JanAushadhiProduct> cheapest = Comparator.comparing(JanAushadhiProduct::getUnitPrice);
        if (!id.form().isEmpty())
            return same.stream().filter(p -> p.getForm().equals(id.form())).min(cheapest);
        return same.stream().filter(p -> p.getForm().equals("tablet")).min(cheapest)
                .or(() -> same.stream().filter(p -> p.getForm().equals("capsule")).min(cheapest));
    }

    public List<JanAushadhiProduct> search(String q, int limit) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return all.stream()
                .filter(p -> query.isEmpty() || p.getGenericName().toLowerCase(Locale.ROOT).contains(query)
                        || String.valueOf(p.getDrugCode()).equals(query)
                        || (p.getGroupName() != null && p.getGroupName().toLowerCase(Locale.ROOT).contains(query)))
                .limit(limit)
                .toList();
    }

    // ---------- loading and parsing ----------

    private synchronized int load(InputStream in, String source) {
        List<JanAushadhiProduct> products = new ArrayList<>();
        try (CSVReader reader = new CSVReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String[] header = reader.readNext();
            if (header == null) return 0;
            int code = col(header, "drug code"), name = col(header, "generic name"), unit = col(header, "unit size"),
                    mrp = col(header, "mrp"), group = col(header, "group name");
            if (code < 0 || name < 0 || mrp < 0)
                throw new IllegalArgumentException("This isn't the Jan Aushadhi product list (needs Drug Code, Generic Name, Unit Size, MRP columns).");
            String[] row;
            while ((row = reader.readNext()) != null) {
                if (row.length <= Math.max(code, Math.max(name, mrp)) || row[code].isBlank()) continue;
                try {
                    var p = new JanAushadhiProduct();
                    p.setDrugCode(Integer.parseInt(row[code].trim()));
                    p.setGenericName(row[name].trim());
                    p.setUnitSize(unit >= 0 ? row[unit].trim() : "");
                    p.setMrp(row[mrp].isBlank() ? BigDecimal.ZERO : new BigDecimal(row[mrp].trim()));
                    p.setGroupName(group >= 0 ? row[group].trim() : "");
                    parseInto(p);
                    products.add(p);
                } catch (NumberFormatException ignored) {
                    // skip a malformed row
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not read the CSV: " + e.getMessage(), e);
        }
        if (products.isEmpty()) return 0;

        repo.deleteAllInBatch();
        repo.saveAll(products);
        byCode.clear();
        products.forEach(p -> byCode.put(p.getDrugCode(), p));
        all = List.copyOf(products);
        int priced = (int) products.stream().filter(JanAushadhiProduct::isPriced).count();
        info = new Info(products.size(), priced, Instant.now(), source);
        log.info("Loaded {} Jan Aushadhi products ({} with a published MRP) from {}", products.size(), priced, source);
        return products.size();
    }

    private static int col(String[] header, String name) {
        for (int i = 0; i < header.length; i++) {
            if (header[i].replace("﻿", "").trim().equalsIgnoreCase(name)) return i;
        }
        return -1;
    }

    /** Reads salt, strength, form, release type and units per pack from the official name and unit size. */
    static void parseInto(JanAushadhiProduct p) {
        String lower = p.getGenericName().toLowerCase(Locale.ROOT);
        boolean dr = DR.matcher(lower).find();
        boolean er = ER.matcher(lower).find();
        boolean mr = MR.matcher(lower).find();
        String release = (dr && (er || mr)) ? "MIXED" : dr ? "DR" : er ? "ER" : mr ? "MR" : "IR";

        String form = "";
        for (var f : FORMS) {
            if (f.getKey().matcher(lower).find()) {
                form = f.getValue();
                break;
            }
        }

        String core = NOISE.matcher(lower).replaceAll(" ");
        String salt = MatchService.normSalt(core);
        p.setSaltKey(salt);
        p.setStrengthKey(MatchService.normStrength(core));
        p.setForm(form);
        p.setReleaseType(MatchService.effectiveRelease(salt, release));
        p.setUnitCount(unitCount(p.getUnitSize()));
    }

    /** "10's" -> 10, "100's in Bottle" -> 100, "Pack of 4 ..." -> 4; anything else (30 ml, Vial) -> 1 pack. */
    static int unitCount(String unitSize) {
        if (unitSize == null) return 1;
        Matcher m = COUNT.matcher(unitSize.toLowerCase(Locale.ROOT));
        if (!m.find()) return 1;
        for (int g = 1; g <= m.groupCount(); g++) {
            if (m.group(g) != null && m.group(g).matches("\\d+")) return Math.max(1, Integer.parseInt(m.group(g)));
        }
        return 1;
    }
}
