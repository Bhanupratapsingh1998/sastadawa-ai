package com.sastadawa.service;

import com.sastadawa.model.ComparisonItem;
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

    public ScanService(GeminiService gemini, CatalogService catalog, MatchService matcher, StepPublisher steps,
                       ReportService report, MailService mail, ExecutorService scanExecutor, ReportStore store) {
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

    public String start(byte[] image, String mime) {
        String scanId = "SD-" + LocalDate.now().format(DateTimeFormatter.ofPattern("ddMM"))
                + "-" + String.format("%04d", counter.incrementAndGet());
        scans.put(scanId, new ScanState(Status.RUNNING, null, null));
        executor.submit(() -> process(scanId, image, mime));
        return scanId;
    }

    /** Runs the 4 steps. Nothing is emailed here: the user sends the report from the result page if they want to. */
    void process(String scanId, byte[] image, String mime) {
        long t0 = System.currentTimeMillis();
        Instant createdAt = Instant.now();
        int current = 1;
        String currentTitle = READ;
        try {
            // 1. Read prescription (the only AI step)
            long t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(1, READ, "AI agent is reading the photo"));
            var ai = gemini.readPrescription(image, mime);
            var meds = ai.prescription().medicines();
            if (meds.isEmpty())
                throw new IllegalStateException("No medicines found in this photo. Please upload a clear photo of the prescription.");
            steps.publish(scanId, StepEvent.done(1, READ,
                    plural(meds.size(), "medicine") + ", dosage and duration read",
                    System.currentTimeMillis() - t).withData(ai.json()));

            // 2. Find generics (catalog only, salt + strength)
            current = 2; currentTitle = FIND;
            t = System.currentTimeMillis();
            steps.publish(scanId, StepEvent.running(2, FIND, "Matching salt, strength, form and release type in the Jan Aushadhi catalog"));
            var all = catalog.all();
            List<ComparisonItem> items = meds.stream()
                    .map(m -> matcher.match(m, all)
                            .map(g -> ComparisonItem.matched(m, g.medicine(), g.formWritten()))
                            .orElse(ComparisonItem.noMatch(m)))
                    .toList();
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
            store.save(finalResult);
            steps.done(scanId);
        } catch (Exception e) {
            log.warn("Scan {} failed at step {}: {}", scanId, current, e.getMessage());
            String message = e.getMessage() == null ? "Something went wrong" : e.getMessage();
            steps.publish(scanId, StepEvent.error(current, currentTitle, message));
            scans.put(scanId, new ScanState(Status.ERROR, null, message));
            steps.error(scanId, message);
        }
    }

    /** This session's scans first, then saved reports (so result links keep working after a restart). */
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

    public boolean delete(String scanId) {
        scans.remove(scanId);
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
