package com.sastadawa.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Keeps the uploaded prescription file (photo or PDF) next to its saved report, so the user can see what they
 * uploaded after a reload or restart. Stored as data/uploads/&lt;scanId&gt;.&lt;ext&gt;; deleted with the report.
 */
@Component
public class UploadStore {
    private static final Logger log = LoggerFactory.getLogger(UploadStore.class);
    private static final Pattern SCAN_ID = Pattern.compile("^SD-\\d{4}-\\d{4,}$");
    private static final Map<String, String> EXT_BY_TYPE = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp",
            "image/heic", "heic", "image/heif", "heif", "application/pdf", "pdf");
    private static final Map<String, String> TYPE_BY_EXT = Map.of(
            "jpg", "image/jpeg", "png", "image/png", "webp", "image/webp",
            "heic", "image/heic", "heif", "image/heif", "pdf", "application/pdf");

    public record StoredFile(byte[] data, String contentType) { }

    private final Path dir;

    public UploadStore(@Value("${uploads.dir:data/uploads}") String dir) {
        this.dir = Path.of(dir);
    }

    public void save(String scanId, byte[] data, String contentType) {
        String ext = EXT_BY_TYPE.get(contentType);
        if (ext == null || !SCAN_ID.matcher(scanId).matches()) return;
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(scanId + "." + ext), data);
        } catch (IOException e) {
            log.warn("Could not keep the uploaded file for {}", scanId, e);
        }
    }

    public Optional<StoredFile> find(String scanId) {
        if (scanId == null || !SCAN_ID.matcher(scanId).matches()) return Optional.empty();   // no path tricks
        for (var e : TYPE_BY_EXT.entrySet()) {
            Path p = dir.resolve(scanId + "." + e.getKey());
            if (Files.isRegularFile(p)) {
                try {
                    return Optional.of(new StoredFile(Files.readAllBytes(p), e.getValue()));
                } catch (IOException ex) {
                    log.warn("Could not read uploaded file {}", p, ex);
                }
            }
        }
        return Optional.empty();
    }

    public void delete(String scanId) {
        if (scanId == null || !SCAN_ID.matcher(scanId).matches()) return;
        for (String ext : TYPE_BY_EXT.keySet()) {
            try {
                Files.deleteIfExists(dir.resolve(scanId + "." + ext));
            } catch (IOException e) {
                log.warn("Could not delete uploaded file {}.{}", scanId, ext, e);
            }
        }
    }
}
