package com.sastadawa.service;

import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.Medicine;
import com.sastadawa.model.PrescribedMedicine;
import com.sastadawa.model.Prescription;
import com.sastadawa.model.ScanResult;
import com.sastadawa.model.StepEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The agent's 4 steps: read the photo (Gemini), find generics (catalog), calculate savings, report and share.
 * Only step 1 uses AI. Generic names and prices always come from the catalog.
 */
@Service
public class ScanService {
    private static final Logger log = LoggerFactory.getLogger(ScanService.class);

    static final String READ = "Read prescription";
    static final String FIND = "Find generics";
    static final String CALC = "Calculate savings";
    static final String REPORT = "Report and share";

    public enum Status { RUNNING, DONE, ERROR }

    public record ScanState(Status status, ScanResult result, String error) { }

    private final GeminiService gemini;
    private final CatalogService catalog;
    private final MatchService matcher;
    private final StepPublisher steps;
    private final ReportService report;
    private final MailService mail;
    private final ExecutorService executor;
    private final ReportStore store;

    private final Map<String, ScanState> scans = new ConcurrentHashMap<>();
    private final AtomicInteger counter;

    private final UploadStore uploads;
    private final JanAushadhiService janAushadhi;

    public ScanService(GeminiService gemini, CatalogService catalog, MatchService matcher, StepPublisher steps,
                       ReportService report, MailService mail, ExecutorService scanExecutor, ReportStore store,
                       UploadStore uploads, JanAushadhiService janAushadhi) {
        this.uploads = uploads;
        this.janAushadhi = janAushadhi;
        this.gemini = gemini;
        this.catalog = catalog;
        this.matcher = matcher;
        this.steps = steps;
        this.report = report;
        this.mail = mail;
        this.executor = scanExecutor;
        this.store = store;
        this.counter = new AtomicInteger(store.maxSequence());   // scan IDs stay unique across restarts
    }

    /** A scan of a prescription photo or PDF. */
    public String start(byte[] image, String mime) {
        String scanId = newScanId();
        scans.put(scanId, new ScanState(Status.RUNNING, null, null));
        uploads.save(scanId, image, mime);   // so the preview shows while processing and after a reload
        executor.submit(() -> process(scanId, "AI agent is reading the photo",
                () -> gemini.readPrescription(image, mime), "in this photo"));
        return scanId;
    }

    /** Chat, step 1: what the agent understood from typed medicines, for the user to confirm before any pricing. */
    public List<PrescribedMedicine> understand(String message) {
        return gemini.readTypedMedicines(message).prescription().medicines();
    }

    /** Chat, step 2: a scan of the medicines the user confirmed (no photo, no second AI call). */
    public String startTyped(List<PrescribedMedicine> medicines) {
        String scanId = newScanId();
        var prescription = new Prescription("", "", medicines);
        String json;
        try {
            json = new com.fasterxml.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(prescription);
        } catch (Exception e) {
            json = "{}";
        }
        var read = new GeminiService.AiRead(prescription, json, "typed");
        scans.put(scanId, new ScanState(Status.RUNNING, null, null));
        executor.submit(() -> process(scanId, "Reading the medicines you typed", () -> read, "in your message"));
        return scanId;
    }

    private String newScanId() {
        return "SD-" + LocalDate.now().format(DateTimeFormatter.ofPattern("ddMM"))
                + "-" + String.format("%04d", counter.incrementAndGet());
    }

    /** Runs the 4 steps. Nothing is emailed here: the user sends the report from the result page if they want to. */
    void process(String scanId, String readingDetail, java.util.function.Supplier<GeminiService.AiRead> reader, String where) {
        long t0 = System.currentTimeMillis();
        Instant createdAt = Instant.now();
        int current = 1;
        String currentTitle = READ;
        try {
            // 1. Read the medicines (the only AI step: the photo, or the typed message already understood)
            long t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(1, READ, readingDetail));
            var ai = reader.get();
            var meds = ai.prescription().medicines();
            if (meds.isEmpty())
                throw new IllegalStateException("No medicines found " + where + ". "
                        + ("in this photo".equals(where) ? "Please upload a clear photo of the prescription." : "Try e.g. \"Pan 40 1-0-0 for 15 days\"."));
            steps.publish(scanId, StepEvent.done(1, READ,
                    plural(meds.size(), "medicine") + ("typed".equals(ai.source()) ? " from your message" : ", dosage and duration read"),
                    System.currentTimeMillis() - t).withData(ai.json()));

            // 2. Find generics: brand price from the brand catalog, generic from the official list (code, never AI)
            current = 2; currentTitle = FIND;
            t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(2, FIND, "Matching salt, strength, form and release type in the official Jan Aushadhi list"));
            var all = catalog.all();
            List<ComparisonItem> items = meds.stream().map(m -> compare(m, all)).toList();
            long matched = items.stream().filter(ComparisonItem::matched).count();
            steps.publish(scanId, StepEvent.done(2, FIND,
                    matched + " of " + items.size() + " matched by salt, strength and form", System.currentTimeMillis() - t));

            // 3. Calculate savings
            current = 3; currentTitle = CALC;
            t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(3, CALC, "Comparing brand MRP with generic MRP"));
            ScanResult result = ScanResult.of(scanId, createdAt, ai.prescription(), "", items, ai.json(), ai.source());
            steps.publish(scanId, StepEvent.done(3, CALC,
                    matched == 0 ? "No matched medicines to compare"
                            : "₹" + money(result.brandTotal()) + " → ₹" + money(result.genericTotal()) + " for the full course",
                    System.currentTimeMillis() - t));

            // 4. Report and share
            current = 4; currentTitle = REPORT;
            t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(4, REPORT, "Building the PDF report"));
            report.build(result);   // fail here, not later on download
            steps.publish(scanId, StepEvent.done(4, REPORT,
                    "PDF ready · download, email or share on WhatsApp", System.currentTimeMillis() - t));

            ScanResult finalResult = result.withEmail("", "skipped")
                    .withSteps(doneSteps(steps.steps(scanId)), System.currentTimeMillis() - t0);
            scans.put(scanId, new ScanState(Status.DONE, finalResult, null));
            // same prescription scanned again: its report now points to this scan, so the old upload goes
            store.previousScanId(finalResult).filter(old -> !old.equals(scanId)).ifPresent(uploads::delete);
            store.save(finalResult);
            steps.done(scanId);
        } catch (Exception e) {
            log.warn("Scan {} failed at step {}: {}", scanId, current, e.getMessage());
            String message = e.getMessage() == null ? "Something went wrong" : e.getMessage();
            steps.publish(scanId, StepEvent.error(current, currentTitle, message));
            scans.put(scanId, new ScanState(Status.ERROR, null, message));
            uploads.delete(scanId);   // nothing saved for a failed scan
            steps.error(scanId, message);
        }
    }

    /** This session's scans first, then saved reports (so result links keep working after a restart). */
    /**
     * One prescribed medicine:
     *  1. the brand from our catalog (brand MRP and pack; its salt/strength/form are curated, so they beat the AI's reading)
     *  2. the generic from the official Jan Aushadhi list: by the catalog row's drug code, else by salt + strength + form + release
     *  3. if the official list has nothing, the catalog's own generic columns (if filled), else "No generic found"
     */
    ComparisonItem compare(PrescribedMedicine p, List<Medicine> catalogRows) {
        var brand = matcher.match(p, catalogRows);
        Medicine brandRow = brand.map(MatchService.Match::medicine).orElse(null);
        boolean formWritten = brand.map(MatchService.Match::formWritten)
                .orElseGet(() -> !matcher.identity(p).form().isEmpty());

        // same lookup as the catalog page, so both always show the same official generic
        var generic = brandRow != null ? catalog.genericFor(brandRow) : janAushadhi.find(matcher.identity(p));

        if (generic.isPresent()) return ComparisonItem.fromJanAushadhi(p, brandRow, generic.get(), formWritten);
        if (brandRow != null && brandRow.getGenericMrp() != null && brandRow.getGenericName() != null)
            return ComparisonItem.matched(p, brandRow, formWritten);
        return ComparisonItem.noMatch(p);
    }

    public Optional<ScanState> state(String scanId) {
        ScanState live = scans.get(scanId);
        if (live != null) return Optional.of(live);
        return store.byScanId(scanId).map(r -> new ScanState(Status.DONE, r, null));
    }

    /** Saved reports, one per unique prescription, newest prescription date first. */
    public List<ReportStore.Entry> reports() {
        return store.all();
    }

    /** Re-sends the report to a (possibly new) address from the Result page. */
    public ScanResult email(String scanId, String email) {
        var state = state(scanId).orElse(null);
        if (state == null || state.status() != Status.DONE) throw new IllegalArgumentException("Scan not found or not finished");
        ScanResult withAddress = state.result().withEmail(email, "sent");
        String status = mail.sendReport(email, withAddress, report.build(withAddress));
        ScanResult updated = state.result().withEmail(email, status);
        scans.put(scanId, new ScanState(Status.DONE, updated, null));
        store.update(updated);
        return updated;
    }

    public Optional<UploadStore.StoredFile> uploadedFile(String scanId) {
        return uploads.find(scanId);
    }

    public boolean delete(String scanId) {
        scans.remove(scanId);
        uploads.delete(scanId);
        return store.delete(scanId);
    }

    private static List<StepEvent> doneSteps(List<StepEvent> all) {
        return all.stream().filter(s -> "done".equals(s.status())).toList();
    }

    static String money(BigDecimal v) {
        return v.stripTrailingZeros().scale() <= 0 ? v.setScale(0).toPlainString() : v.setScale(2).toPlainString();
    }

    private static String plural(long n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }
}
