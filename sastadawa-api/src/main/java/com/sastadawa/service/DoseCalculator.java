package com.sastadawa.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out how many tablets / capsules a prescription line needs for the full course, from the dosage
 * ("1-0-1", "BD", "TDS", "HS") and the duration ("5d", "15 days", "1 month", "2 weeks").
 * Returns null when it can't be worked out (SOS / as needed, or no duration written): the savings are then
 * compared per pack instead.
 */
public final class DoseCalculator {

    private static final String NUM = "(\\d+(?:\\.\\d+)?|½|1/2)";
    private static final Pattern PATTERN_DOSE = Pattern.compile("^\\s*" + NUM + "\\s*-\\s*" + NUM + "\\s*-\\s*" + NUM
            + "(?:\\s*-\\s*" + NUM + ")?");
    private static final Pattern AS_NEEDED = Pattern.compile("\\b(sos|prn|as needed|if needed|when required|if required)\\b");
    private static final Pattern DURATION = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(d|day|days|w|wk|wks|week|weeks|m|mo|mon|month|months)\\b");
    private static final Pattern BARE_NUMBER = Pattern.compile("^\\s*[x×]?\\s*(\\d+)\\s*$");

    private DoseCalculator() { }

    /** Tablets for the whole course, or null if the dosage or duration can't be read. */
    public static Integer units(String dosage, String duration) {
        BigDecimal perDay = perDay(dosage);
        Integer days = days(duration);
        if (perDay == null || days == null || perDay.signum() <= 0) return null;
        return perDay.multiply(BigDecimal.valueOf(days)).setScale(0, RoundingMode.CEILING).intValue();
    }

    /** "1-0-1" -> 2, "1-1-1" -> 3, "½-0-½" -> 1, "OD"/"HS" -> 1, "BD" -> 2, "TDS" -> 3, "QID" -> 4; SOS -> null. */
    static BigDecimal perDay(String dosage) {
        if (dosage == null || dosage.isBlank()) return null;
        String s = dosage.toLowerCase(Locale.ROOT);
        if (AS_NEEDED.matcher(s).find()) return null;
        Matcher m = PATTERN_DOSE.matcher(s);
        if (m.find()) {
            BigDecimal sum = BigDecimal.ZERO;
            for (int i = 1; i <= 4; i++) if (m.group(i) != null) sum = sum.add(number(m.group(i)));
            return sum;
        }
        if (s.matches(".*\\b(qid|four times)\\b.*")) return BigDecimal.valueOf(4);
        if (s.matches(".*\\b(tds|tid|thrice|three times)\\b.*")) return BigDecimal.valueOf(3);
        if (s.matches(".*\\b(bd|bid|twice)\\b.*")) return BigDecimal.valueOf(2);
        if (s.matches(".*\\b(od|qd|hs|qhs|once|daily|at night|morning)\\b.*")) return BigDecimal.ONE;
        return null;
    }

    /** "5d" / "5 days" -> 5, "2 weeks" -> 14, "1 month" -> 30, "x 10" -> 10; null if not written. */
    static Integer days(String duration) {
        if (duration == null || duration.isBlank()) return null;
        String s = duration.toLowerCase(Locale.ROOT);
        Matcher m = DURATION.matcher(s);
        if (m.find()) {
            double n = Double.parseDouble(m.group(1));
            String unit = m.group(2);
            int factor = unit.startsWith("w") ? 7 : unit.startsWith("m") ? 30 : 1;
            return (int) Math.ceil(n * factor);
        }
        Matcher bare = BARE_NUMBER.matcher(s);
        return bare.find() ? Integer.parseInt(bare.group(1)) : null;
    }

    private static BigDecimal number(String n) {
        return "½".equals(n) || "1/2".equals(n) ? new BigDecimal("0.5") : new BigDecimal(n);
    }
}
