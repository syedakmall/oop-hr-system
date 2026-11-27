package backend.util;

import backend.exception.InvalidInputException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Date helpers. Dates are always ISO format: yyyy-MM-dd (e.g. 2026-03-15).
 */
public class DateUtil {

    /** Parses a date typed by the user, with a readable error if it's wrong. */
    public static LocalDate parse(String text, String fieldName) throws InvalidInputException {
        if (text == null || text.trim().isEmpty()) {
            throw new InvalidInputException(fieldName + " is required (format yyyy-MM-dd).");
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidInputException(fieldName + " '" + text + "' is not a valid date (use yyyy-MM-dd).");
        }
    }

    /** Parses a date stored in our own files (empty -> null). */
    public static LocalDate parseOrNull(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        return LocalDate.parse(text.trim());
    }

    public static String format(LocalDate date) {
        return date == null ? "" : date.toString();
    }

    /** Whole months between two dates (e.g. 2025-01-15 -> 2026-01-14 is 11). */
    public static int monthsBetween(LocalDate from, LocalDate to) {
        return (int) ChronoUnit.MONTHS.between(from, to);
    }

    /** Number of working days (Mon–Fri) from start to end, both inclusive. */
    public static int workingDays(LocalDate start, LocalDate end) {
        int days = 0;
        LocalDate d = start;
        while (!d.isAfter(end)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                days++;
            }
            d = d.plusDays(1);
        }
        return days;
    }

    /** Quarter (1–4) that a date falls in. */
    public static int quarterOf(LocalDate date) {
        return (date.getMonthValue() - 1) / 3 + 1;
    }
}
