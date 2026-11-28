package com.sastadawa.controller;

import com.sastadawa.model.Medicine;
import com.sastadawa.service.CatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Medicine catalog: search, add, edit, delete and CSV upload (no code changes needed to update prices). */
@RestController
@RequestMapping("/api/medicines")
public class MedicineController {
    private final CatalogService catalog;

    public MedicineController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<Medicine> list(@RequestParam(required = false) String q,
                               @RequestParam(required = false) String category) {
        return catalog.search(q, category);   // brand side only; generics live in the official list
    }

    /** Which official Jan Aushadhi generic this brand would use (shown live in the add / edit form). */
    @PostMapping("/match-preview")
    public CatalogService.MatchPreview matchPreview(@RequestBody Medicine m) {
        return catalog.preview(m);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Medicine add(@RequestBody Medicine m) {
        m.setId(null);
        return catalog.save(m);
    }

    @PutMapping("/{id}")
    public Medicine update(@PathVariable Long id, @RequestBody Medicine m) {
        catalog.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medicine not found"));
        m.setId(id);
        return catalog.save(m);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        catalog.delete(id);
    }

    /** CSV with the same header as medicines.csv. replace=true clears the catalog first. */
    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestParam MultipartFile file,
                                      @RequestParam(defaultValue = "false") boolean replace) throws IOException {
        if (file.isEmpty()) throw new IllegalArgumentException("The CSV file is empty.");
        int n = catalog.importCsv(file.getInputStream(), replace);
        return Map.of("imported", n, "replaced", replace, "total", catalog.all().size());
    }
}
