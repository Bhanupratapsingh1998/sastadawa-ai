package com.sastadawa.service;

import com.opencsv.bean.CsvToBeanBuilder;
import com.sastadawa.model.Medicine;
import com.sastadawa.repository.MedicineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Catalog CRUD, CSV import and search. The catalog is small, so search and matching run in memory. */
@Service
public class CatalogService {
    private final MedicineRepository repo;

    public CatalogService(MedicineRepository repo) {
        this.repo = repo;
    }

    public List<Medicine> parseCsv(InputStream in) {
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            List<Medicine> list = new CsvToBeanBuilder<Medicine>(reader)
                    .withType(Medicine.class)
                    .withIgnoreEmptyLine(true)
                    .withIgnoreLeadingWhiteSpace(true)
                    .build()
                    .parse();
            list.forEach(CatalogService::validate);
            return list;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            String cause = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
            throw new IllegalArgumentException("Could not read the CSV: " + cause, e);
        }
    }

    /** Imports CSV rows. With replace=true the catalog is cleared first. Returns the number of rows imported. */
    @Transactional
    public int importCsv(InputStream in, boolean replace) {
        List<Medicine> rows = parseCsv(in);
        if (replace) repo.deleteAllInBatch();
        rows.forEach(m -> m.setId(null));
        repo.saveAll(rows);
        return rows.size();
    }

    public List<Medicine> search(String q, String category) {
        String query = q == null ? "" : q.trim().toLowerCase();
        return repo.findAll().stream()
                .filter(m -> category == null || category.isBlank() || "All".equalsIgnoreCase(category)
                        || category.equalsIgnoreCase(m.getCategory()))
                .filter(m -> query.isEmpty()
                        || contains(m.getBrandName(), query) || contains(m.getSalt(), query)
                        || contains(m.getGenericName(), query) || contains(m.getManufacturer(), query))
                .sorted(Comparator.comparing(Medicine::getId))
                .toList();
    }

    public List<Medicine> all() {
        return repo.findAll();
    }

    public Optional<Medicine> find(Long id) {
        return repo.findById(id);
    }

    public Medicine save(Medicine m) {
        validate(m);
        return repo.save(m);
    }

    public void delete(Long id) {
        repo.deleteById(id);
    }

    private static boolean contains(String field, String q) {
        return field != null && field.toLowerCase().contains(q);
    }

    static void validate(Medicine m) {
        String brand = m.getBrandName() == null ? "(blank brand)" : m.getBrandName();
        if (isBlank(m.getBrandName()) || isBlank(m.getSalt()) || isBlank(m.getStrength()) || isBlank(m.getGenericName())
                || isBlank(m.getForm()))
            throw new IllegalArgumentException("Row \"" + brand + "\" needs brandName, salt, strength, form and genericName");
        m.setForm(capitalise(m.getForm().trim()));
        m.setRelease(isBlank(m.getRelease()) ? "IR" : m.getRelease().trim().toUpperCase());
        if (m.getBrandMrp() == null || m.getGenericMrp() == null
                || m.getBrandMrp().compareTo(BigDecimal.ZERO) <= 0 || m.getGenericMrp().compareTo(BigDecimal.ZERO) < 0)
            throw new IllegalArgumentException("Row \"" + brand + "\" needs valid brandMrp and genericMrp");
        m.setBrandName(m.getBrandName().trim());
        m.setSalt(m.getSalt().trim());
        m.setStrength(m.getStrength().trim());
        m.setGenericName(m.getGenericName().trim());
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
