package com.example.backend;

import com.example.backend.entity.LoanInterestRate;
import com.example.backend.entity.MemberPayment;
import com.example.backend.entity.MemberReceipt;
import com.example.backend.repository.LoanInterestRateRepository;
import com.example.backend.repository.MemberPaymentRepository;
import com.example.backend.repository.MemberReceiptRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

import static com.example.backend.ReportUtil.*;

@Service
public class LoanService {
    public record LoanRow(String memberCode, String memberName, String loanType, double interestRate,
                          double issued, double principalRepaid, double outstanding, double interestAccrued,
                          double interestPaid, double interestDue, double overdueAmount, long overdueDays,
                          String nextDue) {}
    public record LedgerLine(String date, String particulars, double loanGiven, double principalPaid,
                             double interestPaid, double balance) {}

    private record Ev(LocalDate date, String text, double given, double principal, double interest) {}

    private final MemberPaymentRepository payments;
    private final MemberReceiptRepository receipts;
    private final LoanInterestRateRepository rates;

    public LoanService(MemberPaymentRepository payments, MemberReceiptRepository receipts,
                       LoanInterestRateRepository rates) {
        this.payments = payments;
        this.receipts = receipts;
        this.rates = rates;
    }

    private static String key(String code) {
        return code == null ? "" : code.trim().toLowerCase();
    }

    private double rateFor(String loanType, LocalDate asOn) {
        LocalDate bestDate = null;
        double bestRate = 0;
        boolean found = false;
        for (LoanInterestRate r : rates.findAll()) {
            if (r.getSubLedger() == null || !r.getSubLedger().trim().equalsIgnoreCase(loanType.trim())) continue;
            LocalDate d = parseDate(r.getDateChange());
            if (d != null && d.isAfter(asOn)) continue;
            LocalDate cmp = d == null ? LocalDate.MIN : d;
            if (!found || cmp.isAfter(bestDate)) {
                found = true;
                bestDate = cmp;
                bestRate = amount(r.getAnnualRate());
            }
        }
        return bestRate;
    }

    private static double principalOf(MemberReceipt r, String type) {
        return switch (type) {
            case "Livelihood Loan Support 1" -> amount(r.getLivelihoodLoanSupport1());
            case "Livelihood Loan Support 2" -> amount(r.getLivelihoodLoanSupport2());
            case "Housing Loan" -> amount(r.getHousingLoan());
            default -> 0;
        };
    }

    private static double interestOf(MemberReceipt r, String type) {
        return switch (type) {
            case "Livelihood Loan Support 1" -> amount(r.getServiceCost1());
            case "Livelihood Loan Support 2" -> amount(r.getServiceCost2());
            case "Housing Loan" -> amount(r.getHousingServiceCost());
            default -> 0;
        };
    }

    public List<LoanRow> overview(LocalDate asOn, boolean overdueOnly) {
        Map<String, List<MemberReceipt>> receiptsByMember = new HashMap<>();
        for (MemberReceipt r : receipts.findAll())
            receiptsByMember.computeIfAbsent(key(r.getMemberCode()), k -> new ArrayList<>()).add(r);

        Map<String, List<MemberPayment>> groups = new LinkedHashMap<>();
        for (MemberPayment p : payments.findAll()) {
            if (p.getLoanType() == null || p.getLoanType().isBlank() || amount(p.getLoanAmount()) <= 0) continue;
            groups.computeIfAbsent(key(p.getMemberCode()) + "|" + p.getLoanType().trim(), k -> new ArrayList<>()).add(p);
        }

        List<LoanRow> out = new ArrayList<>();
        for (List<MemberPayment> list : groups.values()) {
            MemberPayment first = list.get(0);
            String type = first.getLoanType().trim();
            double rate = rateFor(type, asOn);

            List<LoanMath.Issue> issues = new ArrayList<>();
            for (MemberPayment p : list)
                issues.add(new LoanMath.Issue(parseDate(p.getVoucherDate()), amount(p.getLoanAmount()),
                        amount(p.getInstalmentAmount()), p.getInstalmentType()));

            List<LoanMath.Repay> repays = new ArrayList<>();
            for (MemberReceipt r : receiptsByMember.getOrDefault(key(first.getMemberCode()), List.of()))
                repays.add(new LoanMath.Repay(parseDate(r.getReceiptDate()), principalOf(r, type), interestOf(r, type)));

            LoanMath.Result x = LoanMath.compute(issues, repays, rate, asOn);
            if (x.issued() <= 0) continue;
            if (overdueOnly && x.overdueAmount() <= 0.005) continue;
            out.add(new LoanRow(nz(first.getMemberCode()), nz(first.getMemberName()), type, rate, x.issued(),
                    x.principalRepaid(), x.outstanding(), x.interestAccrued(), x.interestPaid(), x.interestDue(),
                    x.overdueAmount(), x.overdueDays(), x.nextDue() == null ? "" : x.nextDue().toString()));
        }
        out.sort(Comparator.comparingDouble(LoanRow::overdueAmount).reversed()
                .thenComparing(LoanRow::memberName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }
        /** Dated history of one member's loan type, with the running principal balance. */
    public List<LedgerLine> ledger(String memberCode, String loanType) {
        String mk = key(memberCode);
        String type = loanType == null ? "" : loanType.trim();
        List<Ev> events = new ArrayList<>();

        for (MemberPayment p : payments.findAll()) {
            if (!key(p.getMemberCode()).equals(mk)) continue;
            if (p.getLoanType() == null || !p.getLoanType().trim().equalsIgnoreCase(type)) continue;
            double amt = amount(p.getLoanAmount());
            if (amt <= 0) continue;
            events.add(new Ev(parseDate(p.getVoucherDate()), "Loan given", amt, 0, 0));
        }
        for (MemberReceipt r : receipts.findAll()) {
            if (!key(r.getMemberCode()).equals(mk)) continue;
            double pr = principalOf(r, type), in = interestOf(r, type);
            if (pr <= 0 && in <= 0) continue;
            events.add(new Ev(parseDate(r.getReceiptDate()), "Repayment received", 0, pr, in));
        }
        // oldest first; undated entries last; on the same day the loan comes before its repayment
        events.sort(Comparator
                .comparing(Ev::date, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingDouble(e -> -e.given()));

        List<LedgerLine> out = new ArrayList<>();
        double balance = 0;
        for (Ev e : events) {
            balance += e.given() - e.principal();
            out.add(new LedgerLine(e.date() == null ? "" : e.date().toString(), e.text(),
                    e.given(), e.principal(), e.interest(), balance));
        }
        return out;
    }
}
