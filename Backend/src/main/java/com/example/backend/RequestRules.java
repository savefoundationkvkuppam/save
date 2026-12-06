package com.example.backend;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.backend.ReportUtil.*;

public final class RequestRules {
    private RequestRules() {}

    /** Money fields per screen. Add a field name here to have it checked. */
    private static final Map<String, Set<String>> MONEY = Map.of(
            "/api/member-receipts", Set.of("regularSavings", "bulletSavings", "specialSavings", "specialSavingsAmount",
                    "specialSavingsMoreAmount", "livelihoodLoanSupport1", "serviceCost1", "livelihoodLoanSupport2",
                    "serviceCost2", "housingLoan", "housingServiceCost", "total", "donation", "jothiFund", "riskFund",
                    "drrFund", "subsEntFee", "specifiedProgFund", "memberLife", "spouseLife", "livestock", "health",
                    "pension", "endowment", "crop", "tataAiaMember", "tataAiaSpouse", "lifeMember", "lifeSpouse",
                    "mutualHealth", "mutualLivestock", "mutualCrop", "funeral", "admin", "nalam"),
            "/api/member-payments", Set.of("savings", "savingsIncentive", "bulletSavings", "socialSecurityAmount",
                    "specialSavingsAmount", "specialSavingsMoreAmount", "specialSavingsIncentive", "loanAmount",
                    "instalmentAmount", "total"),
            "/api/other-receipts", Set.of("amount", "more", "total"),
            "/api/other-payments", Set.of("total"),
            "/api/other-incomes", Set.of("houseRent", "emptyLandRent"),
            "/api/savings", Set.of("totalCumulativeAmount", "monthlySavings"),
            "/api/debts", Set.of("loanAmount", "presentOutstanding"));

    static String label(String key) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (Character.isUpperCase(c) && i > 0) sb.append(' ').append(Character.toLowerCase(c));
            else sb.append(i == 0 ? Character.toUpperCase(c) : c);
        }
        return sb.toString();
    }

    private static boolean under(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private static boolean validDate(String v) {
        LocalDate d = parseDate(v);
        return d != null && d.getYear() >= 1950 && d.getYear() <= 2100;
    }

    private static Double number(String v) {
        try {
            double n = Double.parseDouble(v.replace(",", "").trim());
            return (Double.isNaN(n) || Double.isInfinite(n)) ? null : n;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static List<String> check(String path, String json) {
        List<String> problems = new ArrayList<>();
        Map<String, String> f = flatFields(json);
        if (f.isEmpty()) return problems;

        for (Map.Entry<String, String> e : f.entrySet()) {
            String key = e.getKey(), value = e.getValue();
            if (value == null || value.isBlank()) continue;
            if (key.endsWith("Date") && !validDate(value)) {
                problems.add(label(key) + " '" + value + "' is not a valid date. Use YYYY-MM-DD, for example 2026-11-21.");
            }
            if (key.equals("interestRate") || key.endsWith("InterestRate")) {
                Double n = number(value);
                if (n == null || n < 0 || n > 100) problems.add(label(key) + " must be a number between 0 and 100.");
            }
        }
        for (Map.Entry<String, Set<String>> m : MONEY.entrySet()) {
            if (!under(path, m.getKey())) continue;
            for (String key : m.getValue()) {
                String v = f.get(key);
                if (v == null || v.isBlank()) continue;
                Double n = number(v);
                if (n == null || n < 0) problems.add(label(key) + " must be a positive number (you entered '" + v + "').");
            }
        }
        if (under(path, "/api/attendances")) {
            LocalDate meeting = parseDate(f.get("meetingDate")), next = parseDate(f.get("nextMeetingDate"));
            if (meeting != null && next != null && !next.isAfter(meeting))
                problems.add("Next meeting date must be after the meeting date.");
            String s = f.get("startTime"), t = f.get("endTime");
            if (s != null && t != null && !s.isBlank() && !t.isBlank() && t.compareTo(s) < 0)
                problems.add("End time cannot be earlier than start time.");
        }
        return problems;
    }

    static Map<String, String> flatFields(String json) {
        Map<String, String> out = new LinkedHashMap<>();
        if (json == null) return out;
        int[] p = {0};
        skipWs(json, p);
        if (p[0] >= json.length() || json.charAt(p[0]) != '{') return out;
        p[0]++;
        try {
            while (true) {
                skipWs(json, p);
                if (p[0] >= json.length() || json.charAt(p[0]) == '}') break;
                String key = readString(json, p);
                skipWs(json, p);
                if (json.charAt(p[0]) != ':') return out;
                p[0]++;
                skipWs(json, p);
                char c = json.charAt(p[0]);
                if (c == '"') out.put(key, readString(json, p));
                else if (c == '{' || c == '[') skipNested(json, p);
                else {
                    int start = p[0];
                    while (p[0] < json.length() && ",}".indexOf(json.charAt(p[0])) < 0) p[0]++;
                    String raw = json.substring(start, p[0]).trim();
                    out.put(key, raw.equals("null") ? "" : raw);
                }
                skipWs(json, p);
                if (p[0] < json.length() && json.charAt(p[0]) == ',') p[0]++;
            }
        } catch (RuntimeException ex) {
            // unreadable body: return what was read so far
        }
        return out;
    }

    private static void skipWs(String s, int[] p) {
        while (p[0] < s.length() && Character.isWhitespace(s.charAt(p[0]))) p[0]++;
    }

    private static String readString(String s, int[] p) {
        if (s.charAt(p[0]) != '"') throw new IllegalStateException("expected string");
        p[0]++;
        StringBuilder sb = new StringBuilder();
        while (s.charAt(p[0]) != '"') {
            char c = s.charAt(p[0]++);
            if (c == '\\') {
                char n = s.charAt(p[0]++);
                switch (n) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'u' -> { sb.append((char) Integer.parseInt(s.substring(p[0], p[0] + 4), 16)); p[0] += 4; }
                    default -> sb.append(n);
                }
            } else sb.append(c);
        }
        p[0]++;
        return sb.toString();
    }

    private static void skipNested(String s, int[] p) {
        int depth = 0;
        do {
            char c = s.charAt(p[0]);
            if (c == '"') { readString(s, p); continue; }
            if (c == '{' || c == '[') depth++;
            if (c == '}' || c == ']') depth--;
            p[0]++;
        } while (depth > 0);
    }
}
