package com.sastadawa.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.ScanResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Saved savings reports, one per unique prescription, kept as JSON files so they survive a restart.
 * The same prescription scanned again (same doctor, date and medicines) updates its entry instead of adding a
 * duplicate. The photo itself is never stored.
 */
@Component
public class ReportStore {
    private static final Logger log = LoggerFactory.getLogger(ReportStore.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final Pattern NUMERIC_DATE = Pattern.compile("(\\d{1,2})\\s*[/\\-.]\\s*(\\d{1,2})\\s*[/\\-.]\\s*(\\d{2,4})");
    private static final Pattern TEXT_DATE = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)?\\s+([A-Za-z]{3,9})\\.?,?\\s+(\\d{2,4})");

    /**
     * One saved report. prescriptionDay: the date written on the prescription (or the scan day when it can't be read).
     */
    public record Entry(String key, LocalDate prescriptionDay, boolean dateFromPrescription, int scanCount,
                        Instant firstScannedAt, Instant lastScannedAt, ScanResult result) { }

    private final Path dir;
    private final ObjectMapper mapper;
    private final Map<String, Entry> byKey = new ConcurrentHashMap<>();

    public ReportStore(@Value("${reports.dir:data/reports}") String dir, ObjectMapper mapper) {
        this.dir = Path.of(dir);
        this.mapper = mapper;
        load();
    }

    /** Saves a finished scan. Returns the entry (scanCount > 1 when this prescription was scanned before). */
    public synchronized Entry save(ScanResult r) {
        String key = key(r);
        Entry old = byKey.get(key);
        LocalDate written = parseDay(r.prescriptionDate());
        Entry e = new Entry(key,
                written != null ? written : LocalDate.ofInstant(r.createdAt(), ZONE),
                written != null,
                old == null ? 1 : old.scanCount() + 1,
                old == null ? r.createdAt() : old.firstScannedAt(),
                r.createdAt(), r);
        write(e);
        return e;
    }

    /** The scan ID currently saved for the same prescription, if this one was scanned before. */
    public Optional<String> previousScanId(ScanResult r) {
        return Optional.ofNullable(byKey.get(key(r))).map(e -> e.result().scanId());
    }

    /** Replaces the stored result (e.g. after emailing it) without counting a new scan. */
    public synchronized void update(ScanResult r) {
        byKey.values().stream().filter(e -> e.result().scanId().equals(r.scanId())).findFirst()
                .ifPresent(e -> write(new Entry(e.key(), e.prescriptionDay(), e.dateFromPrescription(), e.scanCount(),
                        e.firstScannedAt(), e.lastScannedAt(), r)));
    }

    public Optional<ScanResult> byScanId(String scanId) {
        return byKey.values().stream().map(Entry::result).filter(r -> r.scanId().equals(scanId)).findFirst();
    }

    /** Newest prescription date first; within a day, most recently scanned first. */
    public List<Entry> all() {
        return byKey.values().stream()
                .sorted(Comparator.comparing(Entry::prescriptionDay).reversed()
                        .thenComparing(Comparator.comparing(Entry::lastScannedAt).reversed()))
                .toList();
    }

    public synchronized boolean delete(String scanId) {
        var hit = byKey.values().stream().filter(e -> e.result().scanId().equals(scanId)).findFirst();
        hit.ifPresent(e -> {
            byKey.remove(e.key());
            try {
                Files.deleteIfExists(file(e.key()));
            } catch (IOException ex) {
                log.warn("Could not delete report file for {}", scanId, ex);
            }
        });
        return hit.isPresent();
    }

    /** Highest number used in saved scan IDs (SD-ddMM-0042 -> 42), so new IDs never repeat after a restart. */
    public int maxSequence() {
        return byKey.values().stream()
                .map(e -> e.result().scanId())
                .map(id -> id.substring(id.lastIndexOf('-') + 1))
                .filter(s -> s.matches("\\d+"))
                .mapToInt(Integer::parseInt)
                .max().orElse(0);
    }

    // ---------- identity and dates ----------

    /**
     * Same prescription = same doctor, same written date and the same medicines (by brand + strength).
     * Without a readable doctor or date there is nothing to identify it by, so each scan is kept separately.
     */
    static String key(ScanResult r) {
        String doctor = doctorName(r.doctor());
        LocalDate day = parseDay(r.prescriptionDate());
        String meds = r.items().stream()
                .map(ComparisonItem::prescribed)
                .map(n -> MatchService.normBrand(n))
                .sorted()
                .collect(Collectors.joining(","));
        String id = doctor.isEmpty() && day == null ? r.scanId() : doctor + "|" + day + "|" + meds;
        return GeminiService.sha256(id.getBytes()).substring(0, 24);
    }

    /** "Dr. S. Iyer, M.B.B.S., D.M." and "Dr S Iyer" -> "siyer": the name only, without title or degrees. */
    static String doctorName(String doctor) {
        if (doctor == null) return "";
        String name = doctor.split(",")[0].toLowerCase(Locale.ROOT).replaceFirst("^\\s*dr\\.?\\s*", "");
        return name.replaceAll("[^a-z]", "");
    }

    /** "26/11/26", "Dt. 26-11-2026", "26.11.26", "26 Nov 2026", "26th November, 2026" -> 2026-11-26 (Indian d/M order). */
    static LocalDate parseDay(String text) {
        if (text == null || text.isBlank()) return null;
        Matcher n = NUMERIC_DATE.matcher(text);
        if (n.find()) {
            try {
                int y = Integer.parseInt(n.group(3));
                return LocalDate.of(y < 100 ? 2000 + y : y, Integer.parseInt(n.group(2)), Integer.parseInt(n.group(1)));
            } catch (RuntimeException ignored) {
                // not a real date, try the text form
            }
        }
        Matcher t = TEXT_DATE.matcher(text);
        if (t.find()) {
            String month = t.group(2).substring(0, 1).toUpperCase() + t.group(2).substring(1).toLowerCase();
            int y = Integer.parseInt(t.group(3));
            String norm = t.group(1) + " " + month + " " + (y < 100 ? 2000 + y : y);
            for (String p : List.of("d MMM yyyy", "d MMMM yyyy")) {
                try {
                    return LocalDate.parse(norm, DateTimeFormatter.ofPattern(p, Locale.ENGLISH));
                } catch (DateTimeParseException ignored) {
                    // try the next pattern
                }
            }
        }
        return null;
    }

    // ---------- files ----------

    private void load() {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    Entry e = mapper.readValue(p.toFile(), Entry.class);
                    byKey.put(e.key(), e);
                } catch (IOException ex) {
                    log.warn("Skipping unreadable report file {}: {}", p.getFileName(), ex.getMessage());
                }
            });
            log.info("Loaded {} saved reports from {}", byKey.size(), dir);
        } catch (IOException e) {
            log.warn("Could not read reports from {}", dir, e);
        }
    }

    private void write(Entry e) {
        byKey.put(e.key(), e);
        try {
            Files.createDirectories(dir);
            mapper.writerWithDefaultPrettyPrinter().writeValue(file(e.key()).toFile(), e);
        } catch (IOException ex) {
            log.warn("Could not save report {}", e.result().scanId(), ex);
        }
    }

    private Path file(String key) {
        return dir.resolve(key + ".json");
    }
}
