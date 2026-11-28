package com.sastadawa.controller;

import com.sastadawa.model.PrescribedMedicine;
import com.sastadawa.model.ScanResult;
import com.sastadawa.service.GeminiService;
import com.sastadawa.service.MailService;
import com.sastadawa.service.ReportStore;
import com.sastadawa.service.ReportService;
import com.sastadawa.service.ScanService;
import com.sastadawa.service.StepPublisher;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api")
public class ScanController {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final ScanService scanService;
    private final StepPublisher steps;
    private final ReportService report;
    private final GeminiService gemini;
    private final MailService mail;

    public ScanController(ScanService scanService, StepPublisher steps, ReportService report,
                          GeminiService gemini, MailService mail) {
        this.scanService = scanService;
        this.steps = steps;
        this.report = report;
        this.gemini = gemini;
        this.mail = mail;
    }

    /** Shown as the "Agent online" pill; tells the UI which services are set up. */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "online", "gemini", gemini.isConfigured(), "mail", mail.isConfigured());
    }

    @PostMapping("/scan")
    public Map<String, String> scan(@RequestParam MultipartFile image) throws IOException {
        if (image.isEmpty()) throw new IllegalArgumentException("Please choose a prescription photo.");
        if (image.getSize() > MAX_BYTES)
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "The photo is larger than 5 MB. Please upload a smaller image.");
        String type = image.getContentType();
        if (type == null || !(type.startsWith("image/") || type.equals("application/pdf")))
            throw new IllegalArgumentException("Please upload an image (JPG, PNG or WEBP).");
        String scanId = scanService.start(image.getBytes(), type);
        return Map.of("scanId", scanId);
    }

    /** Chat: what the agent understood from typed medicines (shown for the user to confirm or edit). */
    @PostMapping("/scan/understand")
    public Map<String, Object> understand(@RequestBody Map<String, String> body) {
        String text = body.getOrDefault("text", "").trim();
        if (text.isEmpty()) throw new IllegalArgumentException("Type the medicines you take, e.g. \"Pan 40 1-0-0 for 15 days\".");
        if (text.length() > 1000) throw new IllegalArgumentException("That message is too long. Type up to 1000 characters.");
        return Map.of("medicines", scanService.understand(text));
    }

    /** Chat: start a scan of the medicines the user confirmed. */
    @PostMapping("/scan/typed")
    public Map<String, String> typed(@RequestBody Map<String, List<PrescribedMedicine>> body) {
        var meds = body.getOrDefault("medicines", List.of()).stream()
                .filter(m -> m != null && !(m.name().isBlank() && m.salt().isBlank())).toList();
        if (meds.isEmpty()) throw new IllegalArgumentException("No medicines to check.");
        if (meds.size() > 20) throw new IllegalArgumentException("Up to 20 medicines at a time.");
        return Map.of("scanId", scanService.startTyped(meds));
    }

    @GetMapping(value = "/scan/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String id) {
        var state = scanService.state(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scan not found"));
        // A saved report from before a restart has no live steps: end its stream at once with "done"
        if (state.status() == ScanService.Status.DONE && steps.steps(id).isEmpty()) steps.done(id);
        return steps.subscribe(id);
    }

    /** 200 with the report when done, 202 while running, 422 with the message if the scan failed. */
    @GetMapping("/scan/{id}/result")
    public ResponseEntity<?> result(@PathVariable String id) {
        var state = scanService.state(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scan not found. It may have expired after a server restart."));
        return switch (state.status()) {
            case DONE -> ResponseEntity.ok(state.result());
            case RUNNING -> ResponseEntity.accepted().body(Map.of("status", "running", "steps", steps.steps(id)));
            case ERROR -> ResponseEntity.unprocessableEntity().body(Map.of("status", "error", "message", state.error()));
        };
    }

    @GetMapping(value = "/scan/{id}/report.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(@PathVariable String id) {
        ScanResult r = done(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("sastadawa-report-" + id + ".pdf").build().toString())
                .body(report.build(r));
    }

    @PostMapping("/scan/{id}/email")
    public ScanResult email(@PathVariable String id, @RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim();
        if (!EMAIL.matcher(email).matches()) throw new IllegalArgumentException("Please enter a valid email address.");
        return scanService.email(id, email);
    }

    /** The prescription photo or PDF that was uploaded for this scan, for the preview. */
    @GetMapping("/scan/{id}/file")
    public ResponseEntity<byte[]> uploadedFile(@PathVariable String id) {
        var file = scanService.uploadedFile(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No uploaded file for this scan"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("prescription-" + id).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.data());
    }

    /** Saved reports, one per unique prescription, newest prescription date first. */
    @GetMapping("/scans")
    public List<ReportStore.Entry> reports() {
        return scanService.reports();
    }

    @DeleteMapping("/scans/{id}")
    public ResponseEntity<Void> deleteReport(@PathVariable String id) {
        return scanService.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    private ScanResult done(String id) {
        var state = scanService.state(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scan not found"));
        if (state.result() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The scan has not finished");
        return state.result();
    }
}
