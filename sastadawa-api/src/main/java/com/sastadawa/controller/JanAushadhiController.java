package com.sastadawa.controller;

import com.sastadawa.model.JanAushadhiProduct;
import com.sastadawa.service.JanAushadhiService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The official Jan Aushadhi Product &amp; MRP List: search it, and replace it with a newer download. */
@RestController
@RequestMapping("/api/janaushadhi")
public class JanAushadhiController {
    private final JanAushadhiService service;

    public JanAushadhiController(JanAushadhiService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, Object> search(@RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "50") int limit) {
        List<JanAushadhiProduct> items = service.search(q, Math.min(Math.max(limit, 1), 200));
        return Map.of("info", service.info(), "items", items);
    }

    /** CSV from janaushadhi.gov.in → Product Portfolio → Product &amp; MRP List → Download Files. */
    @PostMapping("/upload")
    public JanAushadhiService.Info upload(@RequestParam MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new IllegalArgumentException("The file is empty.");
        return service.upload(file.getBytes(), file.getOriginalFilename());
    }
}
