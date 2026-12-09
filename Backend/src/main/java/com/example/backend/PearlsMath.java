package com.example.backend;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * PEARLS rating maths. No database in here, so it can be tested on its own.
 * "bal" holds the natural balance of each account head: assets and expenses as debit balances,
 * liabilities and income as credit balances. Income and expense heads are year-to-date.
 */
public final class PearlsMath {
    private PearlsMath() {}

    public record Ratio(String area, String code, String name, double numerator, double denominator,
                        Double value, String target, int score, String status, String action) {}

    public record Problem(String title, String detail) {}

    public record Line(String label, String amount) {}

    public record Sr1(double memberLife, double mutual, double healthNalam, double spouse, int score, String text) {}

    public record Report(List<Ratio> ratios, int totalScore, int maxScore, double percent, String rating,
                         String message, List<Problem> problems, List<String> strengths,
                         List<Line> keyValues, Sr1 sr1) {}

    // ---------- helpers ----------

    /** Adds up heads. A spec is a code like "1131" or a range like "4111-4117". */
    public static double sum(Map<String, Double> bal, String... specs) {
        double t = 0;
        for (String s : specs) {
            if (s.contains("-")) {
                int a = Integer.parseInt(s.substring(0, s.indexOf('-')));
                int b = Integer.parseInt(s.substring(s.indexOf('-') + 1));
                for (int c = a; c <= b; c++) t += bal.getOrDefault(String.valueOf(c), 0.0);
            } else {
                t += bal.getOrDefault(s, 0.0);
            }
        }
        return t;
    }

    public static double sumPrefix(Map<String, Double> bal, char prefix) {
        double t = 0;
        for (Map.Entry<String, Double> e : bal.entrySet()) if (e.getKey().charAt(0) == prefix) t += e.getValue();
        return t;
    }

    static int atLeast(double v, double t) { return v >= t ? 3 : v >= 0.75 * t ? 2 : v >= 0.5 * t ? 1 : 0; }

    static int atMost(double v, double t) { return v <= t ? 3 : v <= 1.25 * t ? 2 : v <= 1.5 * t ? 1 : 0; }

    static int inRange(double v, double lo, double hi) {
        if (v >= lo && v <= hi) return 3;
        double d = v < lo ? lo - v : v - hi;
        return d <= 5 ? 2 : d <= 15 ? 1 : 0;
    }

    static int e6Score(double v) {
        if (v >= 175 && v <= 200) return 3;
        if (v >= 150 && v < 175) return 2;
        if (v >= 100 && v < 150) return 1;
        return 0;
    }

    static String statusOf(int score) {
        return switch (score) { case 3 -> "Ideal"; case 2 -> "Near Target"; case 1 -> "Below Target"; default -> "Critical"; };
    }

    static String pct(double v) { return String.format("%.1f%%", v); }

    static String rs(double v) { return String.format("%,.0f", Math.rint(v)); }

    public static String ratingFor(double percent) {
        if (percent >= 90) return "K+++";
        if (percent >= 80) return "K++";
        if (percent >= 70) return "K+";
        if (percent >= 60) return "K";
        if (percent >= 50) return "K-";
        if (percent >= 40) return "K--";
        return "K---";
    }

    static String messageFor(String rating) {
        return switch (rating) {
            case "K+++" -> "Excellent - strong and sustainable institution.";
            case "K++" -> "Very good - minor improvements needed.";
            case "K+" -> "Good - some areas need attention.";
            case "K" -> "Satisfactory - several areas need improvement.";
            case "K-" -> "Weak - corrective action required.";
            case "K--" -> "Serious distress - immediate corrective action required.";
            default -> "Critical - urgent restructuring required.";
        };
    }

    private static Ratio ratio(String area, String code, String name, double num, double den, Double value,
                               String target, int score, String action) {
        return new Ratio(area, code, name, num, den, value, target, score, statusOf(score), score >= 3 ? "" : action);
    }

    private static double per(double num, double den) { return den == 0 ? 0 : num / den * 100.0; }

    // ---------- the report ----------

    public static Report compute(Map<String, Double> bal, Map<String, Double> open,
                                 double par3m, double par12m, double par1to12m, double totalPrincipalOs) {
        double ta = sumPrefix(bal, '2');
        double lp = sum(bal, "2211", "2212", "2213");
        double ms = sum(bal, "1131", "1132", "1133");
        double ic = sum(bal, "1011", "1012");
        double fa = sum(bal, "2011");
        double nonEarning = sum(bal, "2011", "2021");
        double ext = sum(bal, "1221-1224", "1231", "1232", "1241-1244", "1251");
        double prov = sum(bal, "1411");
        double hand = sum(bal, "2111"), bank = sum(bal, "2112");
        double liquid = sum(bal, "2111-2114");
        double loanInt = sum(bal, "3111-3113");
        double income = sumPrefix(bal, '3');
        double opex = sum(bal, "4111-4117", "4312-4314", "4411-4415", "4521");
        double finIncome = sum(bal, "3111-3113", "3211", "3212");
        double finCost = sum(bal, "4211-4216", "4121-4123", "4421-4425");
        double totalCost = opex + finCost;
        double expensesAll = sumPrefix(bal, '4') - sum(bal, "4511", "4512");
        double netResult = income - expensesAll;
        double netFinMargin = loanInt - (sum(bal, "4211-4216") + sum(bal, "4121-4123") + sum(bal, "4421-4425"));

        double oTa = sumPrefix(open, '2');
        double oMs = sum(open, "1131", "1132", "1133");
        double oIc = sum(open, "1011", "1012");

        List<Ratio> r = new ArrayList<>();

        double p1 = par12m == 0 ? 100 : per(prov, par12m);
        r.add(ratio("P", "P1", "P1 - Loan Loss Provision vs PAR > 12m", prov, par12m, p1, "100%", atLeast(p1, 100),
                "Raise loan loss provision to cover all loans overdue more than 12 months."));
        double p2 = par1to12m == 0 ? 100 : per(prov, par1to12m);
        r.add(ratio("P", "P2", "P2 - Loan Loss Provision vs PAR 1-12m", prov, par1to12m, p2, "35%", atLeast(p2, 35),
                "Raise loan loss provision to at least 35% of loans overdue 1-12 months."));

        double e1 = per(lp, ta);
        r.add(ratio("E", "E1", "E1 - Loan Portfolio / Total Assets", lp, ta, e1, "70-80%", inRange(e1, 70, 80),
                "Adjust loan disbursements to keep loan portfolio at 70-80% of assets."));
        double e5 = per(fa, ta);
        r.add(ratio("E", "E5", "E5 - Fixed Assets (2011) / Total Assets", fa, ta, e5, "<=5%", atMost(e5, 5),
                "Reduce fixed assets to 5% or less of total assets."));
        double e6 = per(ext, ms);
        r.add(ratio("E", "E6", "E6 - External Borrowings / Member Savings *", ext, ms, e6, "100-200%*", e6Score(e6),
                "Target: Ext. Borrowings = 175-200% of savings (1:1.75 to 1:2). If <100%: increase bank linkage."));
        double e7 = per(ms, ta);
        r.add(ratio("E", "E7", "E7 - Member Savings / Total Assets", ms, ta, e7, "70-80%", inRange(e7, 70, 80),
                "Mobilise member savings to bring them to 70-80% of total assets."));
        double e9 = per(ic, ta);
        r.add(ratio("E", "E9", "E9 - Institutional Capital / Total Assets", ic, ta, e9, ">=10%", atLeast(e9, 10),
                "Build institutional capital to at least 10% of total assets."));

        double a1 = per(par3m, lp);
        r.add(ratio("A", "A1", "A1 - PAR > 3 months / Loan Portfolio", par3m, lp, a1, "<5%", atMost(a1, 5),
                "Follow up overdue loans and bring PAR above 3 months below 5%."));
        double a2 = per(nonEarning, ta);
        r.add(ratio("A", "A2", "A2 - Non-Earning Assets / Total Assets", nonEarning, ta, a2, "<5%", atMost(a2, 5),
                "Reduce non-earning assets to below 5% of total assets."));

        double r1 = per(loanInt, lp);
        r.add(ratio("R", "R1", "R1 - Loan Interest Income / Loan Portfolio", loanInt, lp, r1, ">=18%", atLeast(r1, 18),
                "Ensure interest rates on loans are sufficient to meet 18% target."));
        double r5 = per(income, ta);
        r.add(ratio("R", "R5", "R5 - Total Income / Total Assets", income, ta, r5, ">10%", atLeast(r5, 10),
                "Increase income streams; review interest and fee structures."));
        double r9 = per(opex, ta);
        r.add(ratio("R", "R9", "R9 - Operating Expenses / Total Assets", opex, ta, r9, "<=5%", atMost(r9, 5),
                "Reduce operating expenses to 5% or less of total assets."));
        double r12 = per(netResult, ta);
        r.add(ratio("R", "R12", "R12 - Net Income / Total Assets", netResult, ta, r12, ">=2%", atLeast(r12, 2),
                "Raise income or cut expenses so that net income reaches 2% of total assets."));
        double r7 = per(netFinMargin, ta);
        r.add(ratio("R", "R7", "R7 - Net Financial Margin / Total Assets", netFinMargin, ta, r7, ">=2%", atLeast(r7, 2),
                "Raise loan interest income or reduce financial cost to reach 2% of total assets."));

        double l1 = per(liquid, ms);
        r.add(ratio("L", "L1", "L1 - Liquid Reserves / Member Savings", liquid, ms, l1, "15-20%", inRange(l1, 15, 20),
                "Keep liquid reserves at 15-20% of member savings."));
        double handPct = per(hand, ta), bankPct = per(bank, ta);
        int handScore = handPct <= 0 ? 3 : handPct <= 1 ? 2 : handPct <= 2 ? 1 : 0;
        int l3Score = Math.min(handScore, atMost(bankPct, 5));
        r.add(ratio("L", "L3", "L3 - Idle Cash - Hand & Bank / Total Assets", hand + bank, ta, handPct + bankPct,
                "Hand 0% / Bank <=5%", l3Score, "Deposit idle cash in hand and lend out or invest idle bank balance."));

        Double s1 = oTa > 0 ? (ta - oTa) / oTa * 100.0 : null;
        r.add(ratio("S", "S1", "S1 - Growth in Total Assets", ta - oTa, oTa, s1, ">10%",
                s1 == null ? 0 : atLeast(s1, 10), "Grow total assets by more than 10% a year."));
        Double s3 = oMs > 0 ? (ms - oMs) / oMs * 100.0 : null;
        int s3Score = s3 == null ? 0 : (s1 != null && s3 > s1 ? 3 : (s1 != null && s1 > 0 && s3 >= 0.75 * s1 ? 2 : 0));
        r.add(ratio("S", "S3", "S3 - Growth in Member Savings", ms - oMs, oMs, s3, ">S1", s3Score,
                "Member savings should grow faster than total assets."));
        Double s9 = oIc > 0 ? (ic - oIc) / oIc * 100.0 : null;
        int s9Score = s9 == null ? 0 : (s1 != null && s9 > s1 ? 3 : (s1 != null && s1 > 0 && s9 >= 0.75 * s1 ? 2 : 0));
        r.add(ratio("S", "S9", "S9 - Growth in Institutional Capital", ic - oIc, oIc, s9, ">S1", s9Score,
                "Institutional capital should grow faster than total assets."));

        double eb1 = per(ext, ta);
        r.add(ratio("E", "EB1", "EB1 - External Borrowings / Total Assets", ext, ta, eb1, "<=70%", atMost(eb1, 70),
                "Reduce external borrowings to 70% or less of total assets."));

        double fsr = per(finIncome, finCost);
        r.add(ratio("SS", "FSR", "FSR - Financial Sustainability Ratio", finIncome, finCost, fsr, ">=100%", atLeast(fsr, 100),
                "Increase loan interest income or reduce cost of borrowed funds to achieve financial sustainability (target 100%)."));
        double r10 = per(income, totalCost);
        r.add(ratio("SS", "R10", "R10 - Overall Self-Sufficiency", income, totalCost, r10, ">=100%", atLeast(r10, 100),
                "Reduce total costs or increase income to achieve overall self-sufficiency (target 100%)."));

        int total = 0;
        for (Ratio x : r) total += x.score();
        int max = r.size() * 3;
        double percent = max == 0 ? 0 : total * 100.0 / max;
        String rating = ratingFor(percent);

        List<Problem> problems = new ArrayList<>();
        if (r12 < 0) problems.add(new Problem("Operating at a loss", "R12 " + pct(r12) + " - income below expenses"));
        if (s9 != null && s9 < 0) problems.add(new Problem("Capital collapsing", "S9 " + pct(s9) + " capital growth rate"));
        if (r7 < 0) problems.add(new Problem("Negative financial margin", "R7 " + pct(r7) + " net margin on assets"));
        if (fsr < 100) problems.add(new Problem("Financially unsustainable", "FSR " + pct(fsr) + " - income covers only part of financial cost"));
        List<String> strengths = new ArrayList<>();
        for (Ratio x : r) {
            if (x.score() == 3 && strengths.size() < 3) strengths.add(x.code() + " " + (x.value() == null ? "-" : pct(x.value())));
        }

        List<Line> keys = new ArrayList<>();
        keys.add(new Line("Total Assets (All 2xxx)", rs(ta)));
        keys.add(new Line("Loan Portfolio (2211+2212+2213)", rs(lp)));
        keys.add(new Line("Member Savings (1131+1132+1133)", rs(ms)));
        keys.add(new Line("Institutional Capital (1011+1012)", rs(ic)));
        keys.add(new Line("Fixed Assets (2011) - E5", rs(fa)));
        keys.add(new Line("Ext. Borrowings / Member Savings (E6 ratio) *", rs(ext) + " / " + rs(ms)));
        keys.add(new Line("Liquid Assets (2111+2112+2113+2114)", rs(liquid)));
        keys.add(new Line("Loan Loss Provision (1411)", rs(prov)));
        keys.add(new Line("Cash in Hand (2111)", rs(hand)));
        keys.add(new Line("Cash at Bank (2112)", rs(bank)));
        keys.add(new Line("PAR > 3 months (Principal O/S)", rs(par3m)));
        keys.add(new Line("PAR > 12 months (Principal O/S)", rs(par12m)));
        keys.add(new Line("Total Principal O/S (memloan)", rs(totalPrincipalOs)));
        keys.add(new Line("Loan Interest Income YTD (3111+3112+3113)", rs(loanInt)));
        keys.add(new Line("Total Income YTD (All 3xxx)", rs(income)));
        keys.add(new Line("Operating Expenses YTD (4111-4117+4312-4314+4411-4415+4521)", rs(opex)));
        keys.add(new Line("Net Result YTD (Income - Expenses excl. 4511/4512)", rs(netResult)));
        keys.add(new Line("Financial Income (3111+3112+3113+3211+3212)", rs(finIncome)));
        keys.add(new Line("Financial Cost (interest+savings incentives+linkage charges)", rs(finCost)));
        keys.add(new Line("Total Cost (Operating + Financial)", rs(totalCost)));
        keys.add(new Line("Opening Total Assets (Year Start)", rs(oTa)));
        keys.add(new Line("Opening Member Savings (Year Start)", rs(oMs)));

        double sMemberLife = sum(bal, "1311", "1318"), sMutual = sum(bal, "1371", "1378");
        double sHealth = sum(bal, "1314", "1373", "1393", "1361"), sSpouse = sum(bal, "1312", "1319", "1372", "1379");
        int sr;
        String srText;
        if (sMemberLife > 0 && sMutual > 0 && sHealth > 0 && sSpouse > 0) { sr = 3; srText = "Member life, mutual, health/Nalam and spouse all covered."; }
        else if (sMemberLife > 0 && sMutual > 0 && sHealth > 0) { sr = 2; srText = "Member life, mutual and health/Nalam covered (no spouse). Enrol spouses in cover."; }
        else if (sMemberLife > 0 || sMutual > 0 || sHealth > 0 || sSpouse > 0) { sr = 1; srText = "Partial member cover only. Enrol all members in life, mutual and health cover."; }
        else { sr = 0; srText = "Critical: No member protection. Enroll all members in life and mutual cover immediately."; }

        return new Report(r, total, max, percent, rating, messageFor(rating), problems, strengths, keys,
                new Sr1(sMemberLife, sMutual, sHealth, sSpouse, sr, srText));
    }
}
