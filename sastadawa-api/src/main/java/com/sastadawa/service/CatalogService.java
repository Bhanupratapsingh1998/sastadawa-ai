package com.sastadawa.service;

import com.opencsv.bean.CsvToBeanBuilder;
import com.sastadawa.model.JanAushadhiProduct;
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

/** Brand catalog CRUD, CSV import and search. The catalog is small, so search and matching run in memory. */
@Service
public class CatalogService {
    private final MedicineRepository repo;
    private final JanAushadhiService janAushadhi;
    private final MatchService matcher;

    public CatalogService(MedicineRepository repo, JanAushadhiService janAushadhi, MatchService matcher) {
        this.repo = repo;
        this.janAushadhi = janAushadhi;
        this.matcher = matcher;
    }

    /** What the add / edit form shows while typing. matchedBy: code | auto | none. */
    public record MatchPreview(String matchedBy, JanAushadhiProduct product, String note) { }

    public MatchPreview preview(Medicine m) {
        String note = null;
        String code = m.getDrugCode() == null ? "" : m.getDrugCode().trim();
        if (!code.isEmpty()) {
            if (!code.matches("\\d+")) {
                note = "A drug code is a number from the official list.";
            } else {
                var any = janAushadhi.anyByCode(Integer.valueOf(code));
                if (any.isPresent() && any.get().isPriced()) return new MatchPreview("code", any.get(), null);
                note = any.isPresent() ? "Code " + code + " is on the list, but its MRP is still under process."
                        : "Code " + code + " isn't on the official list.";
            }
        }
        if (m.getSalt() == null || m.getSalt().isBlank() || m.getStrength() == null || m.getStrength().isBlank())
            return new MatchPreview("none", null, note != null ? note : "Enter the salt and strength to find the generic.");
        var auto = janAushadhi.find(matcher.identity(m));
        if (auto.isPresent()) return new MatchPreview("auto", auto.get(), note != null ? note + " Matched by salt + strength instead." : null);
        return new MatchPreview("none", null, (note != null ? note + " " : "")
                + "No product on the official list has the same salt, strength, form and release type.");
    }

    /** The brand's official Jan Aushadhi product: the pinned drug code, else same salt + strength + form + release. */
    public Optional<JanAushadhiProduct> genericFor(Medicine m) {
        String code = m.getDrugCode() == null ? "" : m.getDrugCode().trim();
        if (code.matches("\\d+")) {
            var pinned = janAushadhi.byCode(Integer.valueOf(code));
            if (pinned.isPresent()) return pinned;
        }
        return janAushadhi.find(matcher.identity(m));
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
        if (isBlank(m.getBrandName()) || isBlank(m.getSalt()) || isBlank(m.getStrength()) || isBlank(m.getForm()))
            throw new IllegalArgumentException("Row \"" + brand + "\" needs brandName, salt, strength and form");
        m.setForm(capitalise(m.getForm().trim()));
        m.setRelease(isBlank(m.getRelease()) ? "IR" : m.getRelease().trim().toUpperCase());
        if (m.getBrandMrp() == null || m.getBrandMrp().compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("Row \"" + brand + "\" needs a valid brandMrp");
        if (m.getDrugCode() != null && !m.getDrugCode().isBlank() && !m.getDrugCode().trim().matches("\\d+"))
            throw new IllegalArgumentException("Row \"" + brand + "\": drugCode must be a Jan Aushadhi drug code (a number) or empty");
        m.setBrandName(m.getBrandName().trim());
        m.setSalt(m.getSalt().trim());
        m.setStrength(m.getStrength().trim());
        if (m.getDrugCode() != null) m.setDrugCode(m.getDrugCode().trim());
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
