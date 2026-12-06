package com.example.backend;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class LoanMath {
    private LoanMath() {}

    public record Issue(LocalDate date, double amount, double instalment, String periodType) {}
    public record Repay(LocalDate date, double principal, double interest) {}
    public record Result(double issued, double principalRepaid, double outstanding, double interestAccrued,
                         double interestPaid, double interestDue, double overdueAmount, long overdueDays,
                         LocalDate nextDue) {}

    private record Due(LocalDate date, double amount) {}

    private static LocalDate addPeriod(LocalDate start, String type, int k) {
        String t = type == null ? "" : type.trim().toLowerCase();
        if (t.startsWith("week")) return start.plusWeeks(k);
        if (t.startsWith("quarter")) return start.plusMonths(3L * k);
        return start.plusMonths(k);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static Result compute(List<Issue> issues, List<Repay> repays, double annualRate, LocalDate asOn) {
        double issued = 0, repaidPrincipal = 0, paidInterest = 0;
        List<Due> dues = new ArrayList<>();
        List<double[]> events = new ArrayList<>();

        for (Issue i : issues) {
            if (i.date() == null || i.date().isAfter(asOn) || i.amount() <= 0) continue;
            issued += i.amount();
            events.add(new double[]{i.date().toEpochDay(), i.amount()});
            if (i.instalment() > 0) {
                double remaining = i.amount();
                for (int k = 1; k <= 1200 && remaining > 0.005; k++) {
                    double part = Math.min(i.instalment(), remaining);
                    dues.add(new Due(addPeriod(i.date(), i.periodType(), k), part));
                    remaining -= part;
                }
            }
        }
        for (Repay r : repays) {
            if (r.date() == null || r.date().isAfter(asOn)) continue;
            repaidPrincipal += r.principal();
            paidInterest += r.interest();
            if (r.principal() > 0) events.add(new double[]{r.date().toEpochDay(), -r.principal()});
        }

        events.sort(Comparator.<double[]>comparingDouble(e -> e[0]).thenComparingDouble(e -> -e[1]));
        double balance = 0, accrued = 0;
        Long last = null;
        for (double[] e : events) {
            long day = (long) e[0];
            if (last != null) accrued += balance * annualRate / 100.0 / 365.0 * (day - last);
            balance = Math.max(balance + e[1], 0);
            last = day;
        }
        if (last != null) accrued += balance * annualRate / 100.0 / 365.0 * Math.max(asOn.toEpochDay() - last, 0);

        dues.sort(Comparator.comparing(Due::date));
        double scheduled = 0, cumulative = 0;
        LocalDate firstUnmet = null, nextDue = null;
        for (Due d : dues) {
            if (!d.date().isAfter(asOn)) {
                cumulative += d.amount();
                scheduled = cumulative;
                if (firstUnmet == null && cumulative > repaidPrincipal + 0.005) firstUnmet = d.date();
            } else if (nextDue == null) {
                nextDue = d.date();
            }
        }
        double overdue = Math.max(scheduled - repaidPrincipal, 0);
        long days = (overdue > 0.005 && firstUnmet != null) ? ChronoUnit.DAYS.between(firstUnmet, asOn) : 0;

        return new Result(round2(issued), round2(repaidPrincipal), round2(Math.max(issued - repaidPrincipal, 0)),
                round2(accrued), round2(paidInterest), round2(Math.max(accrued - paidInterest, 0)),
                round2(overdue), days, nextDue);
    }
}
