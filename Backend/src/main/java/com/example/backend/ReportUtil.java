package com.example.backend;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class ReportUtil {
    private ReportUtil() {}

    private static final DateTimeFormatter[] FORMATS = {
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
    };

    public static LocalDate parseDate(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.length() > 10) t = t.substring(0, 10);
        for (DateTimeFormatter f : FORMATS) {
            try { return LocalDate.parse(t, f); } catch (DateTimeParseException ignored) { }
        }
        return null;
    }

    public static double amount(String text) {
        if (text == null) return 0.0;
        String t = text.replace(",", "").trim();
        if (t.isEmpty()) return 0.0;
        try { return Double.parseDouble(t); } catch (NumberFormatException e) { return 0.0; }
    }

    public static boolean between(LocalDate d, LocalDate from, LocalDate to) {
        return d != null && !d.isBefore(from) && !d.isAfter(to);
    }

    public static LocalDate monthStart(String month) { return YearMonth.parse(month.trim()).atDay(1); }
    public static LocalDate monthEnd(String month) { return YearMonth.parse(month.trim()).atEndOfMonth(); }

    public static int countMembers(String attendedMembers) {
        if (attendedMembers == null || attendedMembers.isBlank()) return 0;
        int n = 0;
        for (String s : attendedMembers.split(",")) if (!s.isBlank()) n++;
        return n;
    }

    public static String money(double v) { return String.format("%,.2f", v); }
    public static String nz(String s) { return s == null ? "" : s; }
}
