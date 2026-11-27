package com.sastadawa.config;

import com.sastadawa.service.CatalogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Loads medicines.csv into H2 when the app starts. */
@Component
public class CatalogLoader implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(CatalogLoader.class);
    private final CatalogService catalog;

    public CatalogLoader(CatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public void run(String... args) throws Exception {
        try (var in = new ClassPathResource("medicines.csv").getInputStream()) {
            int n = catalog.importCsv(in, true);
            log.info("Loaded {} medicines from medicines.csv", n);
        }
    }
}
