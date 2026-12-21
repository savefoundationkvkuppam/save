package com.example.backend;

import com.example.backend.entity.Member;
import com.example.backend.entity.MemberJournal;
import com.example.backend.entity.MemberPayment;
import com.example.backend.entity.MemberReceipt;
import com.example.backend.entity.SavingInterestRate;
import com.example.backend.repository.MemberJournalRepository;
import com.example.backend.repository.MemberPaymentRepository;
import com.example.backend.repository.MemberReceiptRepository;
import com.example.backend.repository.MemberRepository;
import com.example.backend.repository.SavingInterestRateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.example.backend.ReportUtil.amount;
import static com.example.backend.ReportUtil.parseDate;

/** Posts the monthly savings interest when an Auto Journal month is locked. */
@Service
public class AutoJournalService {
    private static final String SAVINGS = "1131";
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final MemberRepository members;
    private final MemberReceiptRepository receipts;
    private final MemberPaymentRepository payments;
    private final MemberJournalRepository journals;
    private final SavingInterestRateRepository rates;

    public AutoJournalService(MemberRepository members, MemberReceiptRepository receipts,
                              MemberPaymentRepository payments, MemberJournalRepository journals,
                              SavingInterestRateRepository rates) {
        this.members = members;
        this.receipts = receipts;
        this.payments = payments;
        this.journals = journals;
        this.rates = rates;
    }

    public static LocalDate monthStart(String month, int year) {
        return LocalDate.of(year, Month.valueOf(month.trim().toUpperCase(Locale.ROOT)), 1);
    }

    private static String prefix(LocalDate start) {
        return "AUTO-" + start.getYear() + String.format("-%02d-", start.getMonthValue());
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private List<Member> membersOf(String groupCode) {
        String code = trim(groupCode);
        return members.findAll().stream()
                .filter(m -> trim(m.getVazhvathramCode()).equalsIgnoreCase(code))
                .toList();
    }

    /** Latest Regular Savings rate on or before the month start; the group's own rate beats the default. */
    private double rateFor(String groupCode, LocalDate start) {
        String group = trim(groupCode);
        SavingInterestRate best = null;
        boolean bestExact = false;
        LocalDate bestDate = null;
        for (SavingInterestRate r : rates.findAll()) {
            String sub = trim(r.getSubLedger());
            if (!sub.contains(SAVINGS) && !sub.toLowerCase(Locale.ROOT).contains("regular")) continue;
            String owner = trim(r.getVazhvathramCode());
            boolean exact = owner.equalsIgnoreCase(group);
            if (!exact && !owner.isEmpty() && !owner.equals("001")) continue;
            LocalDate d = parseDate(r.getDateChange());
            if (d != null && d.isAfter(start)) continue;
            boolean better = best == null
                    || (exact && !bestExact)
                    || (exact == bestExact && d != null && (bestDate == null || d.isAfter(bestDate)));
            if (better) {
                best = r;
                bestExact = exact;
                bestDate = d;
            }
        }
        return best == null ? 0.0 : amount(best.getAnnualRate());
    }

    private double balance(String code, LocalDate start, List<MemberReceipt> rs, List<MemberPayment> ps,
                           List<MemberJournal> js) {
        double bal = 0;
        for (MemberReceipt r : rs) {
            LocalDate d = parseDate(r.getReceiptDate());
            if (d != null && d.isBefore(start) && trim(r.getMemberCode()).equalsIgnoreCase(code)) {
                bal += amount(r.getRegularSavings());
            }
        }
        for (MemberPayment p : ps) {
            LocalDate d = parseDate(p.getVoucherDate());
            if (d != null && d.isBefore(start) && trim(p.getMemberCode()).equalsIgnoreCase(code)) {
                bal -= amount(p.getSavings());
            }
        }
        for (MemberJournal j : js) {
            LocalDate d = parseDate(j.getDate());
            String who = trim(j.getMember()).toLowerCase(Locale.ROOT);
            if (d == null || !d.isBefore(start)) continue;
            if (!(who.equals(code.toLowerCase(Locale.ROOT)) || who.split("[\\s-]+")[0].equals(code.toLowerCase(Locale.ROOT)))) continue;
            String[] subs = {j.getSubLed1(), j.getSubLed2(), j.getSubLed3(), j.getSubLed4(), j.getSubLed5(), j.getSubLed6()};
            String[] types = {j.getType1(), j.getType2(), j.getType3(), j.getType4(), j.getType5(), j.getType6()};
            String[] amts = {j.getAmt1(), j.getAmt2(), j.getAmt3(), j.getAmt4(), j.getAmt5(), j.getAmt6()};
            for (int i = 0; i < 6; i++) {
                if (!SAVINGS.equals(PearlsService.codeOf(subs[i]))) continue;
                double a = amount(amts[i]);
                bal += trim(types[i]).toLowerCase(Locale.ROOT).contains("cr") ? a : -a;
            }
        }
        return bal;
    }

    @Transactional
    public void remove(String groupCode, String month, int year) {
        removeFor(groupCode, monthStart(month, year));
    }

    private void removeFor(String groupCode, LocalDate start) {
        String p = prefix(start);
        Set<String> codes = new HashSet<>();
        for (Member m : membersOf(groupCode)) codes.add(trim(m.getMemberCode()));
        for (MemberJournal j : journals.findAll()) {
            String no = trim(j.getJrNo());
            if (no.startsWith(p) && codes.contains(no.substring(p.length()))) journals.delete(j);
        }
    }

    @Transactional
    public Map<String, Object> post(String groupCode, String month, int year) {
        LocalDate start = monthStart(month, year);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        removeFor(groupCode, start);

        Map<String, Object> out = new LinkedHashMap<>();
        double rate = rateFor(groupCode, start);
        if (rate <= 0) {
            out.put("posted", 0);
            out.put("message", "No Regular Savings interest rate is saved for this Vazhvathram, so no savings interest was posted.");
            return out;
        }

        List<MemberReceipt> rs = receipts.findAll();
        List<MemberPayment> ps = payments.findAll();
        List<MemberJournal> js = journals.findAll();
        int count = 0;
        double total = 0;
        for (Member m : membersOf(groupCode)) {
            String code = trim(m.getMemberCode());
            if (code.isEmpty()) continue;
            double interest = Math.round(balance(code, start, rs, ps, js) * rate / 1200.0 * 100.0) / 100.0;
            if (interest <= 0) continue;
            String text = String.format(Locale.ROOT, "%.2f", interest);
            MemberJournal j = new MemberJournal();
            j.setJrNo(prefix(start) + code);
            j.setDate(end.format(DMY));
            j.setMember(code);
            j.setGenLedger("Member Incentives - 4120");
            j.setSubLed1("Savings Incentive - 4121");
            j.setType1("Debit");
            j.setAmt1(text);
            j.setSubLed2("Regular Savings - 1131");
            j.setType2("Credit");
            j.setAmt2(text);
            j.setNarration("Auto Journal - Savings interest for " + month + " " + year);
            j.setDebitTotal(text);
            j.setCreditTotal(text);
            journals.save(j);
            count++;
            total += interest;
        }
        out.put("posted", count);
        out.put("message", "Savings interest posted for " + count + " member(s), total "
                + String.format(Locale.ROOT, "%.2f", total) + " at " + rate + "% a year.");
        return out;
    }
}
