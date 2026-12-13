package com.example.backend;

import com.example.backend.entity.Cluster;
import com.example.backend.entity.BankAccount;
import com.example.backend.entity.Member;
import com.example.backend.entity.MemberJournal;
import com.example.backend.entity.MemberPayment;
import com.example.backend.entity.MemberReceipt;
import com.example.backend.entity.OtherJournal;
import com.example.backend.entity.OtherPayment;
import com.example.backend.entity.OtherReceipt;
import com.example.backend.repository.ClusterRepository;
import com.example.backend.repository.BankAccountRepository;
import com.example.backend.repository.MemberJournalRepository;
import com.example.backend.repository.MemberPaymentRepository;
import com.example.backend.repository.MemberReceiptRepository;
import com.example.backend.repository.MemberRepository;
import com.example.backend.repository.OtherJournalRepository;
import com.example.backend.repository.OtherPaymentRepository;
import com.example.backend.repository.OtherReceiptRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.example.backend.ReportUtil.amount;
import static com.example.backend.ReportUtil.parseDate;

@Service
public class PearlsService {
    public record Header(String level, String cluster, String vazhvathram, String clusterCode, String from,
                         String asOn, List<String> missingHeads, List<String> notes) {}

    public record Output(Header header, PearlsMath.Report report) {}

    /** Account heads that most reports need. Any of these with no entry at all is listed on the page. */
    private static final String[] KEY_HEADS = {"1011", "1131", "1411", "2111", "2112", "2211", "3111", "4111", "4211"};

    private final MemberRepository members;
    private final MemberReceiptRepository receipts;
    private final MemberPaymentRepository payments;
    private final OtherReceiptRepository otherReceipts;
    private final OtherPaymentRepository otherPayments;
    private final MemberJournalRepository memberJournals;
    private final OtherJournalRepository otherJournals;
    private final ClusterRepository clusters;
    private final BankAccountRepository bankAccounts;
    private final LoanService loans;

    public PearlsService(MemberRepository members, MemberReceiptRepository receipts, MemberPaymentRepository payments,
                         OtherReceiptRepository otherReceipts, OtherPaymentRepository otherPayments,
                         MemberJournalRepository memberJournals, OtherJournalRepository otherJournals,
                         ClusterRepository clusters, LoanService loans, BankAccountRepository bankAccounts) {
        this.members = members;
        this.receipts = receipts;
        this.payments = payments;
        this.otherReceipts = otherReceipts;
        this.otherPayments = otherPayments;
        this.memberJournals = memberJournals;
        this.otherJournals = otherJournals;
        this.clusters = clusters;
        this.loans = loans;
        this.bankAccounts = bankAccounts;
    }

    // ---------- small helpers ----------

    private static String norm(String s) { return s == null ? "" : s.trim().toLowerCase(); }

    private static final Pattern CODE = Pattern.compile("(\\d{4})\\s*$");

    /** "Cash at Bank - 2112" gives "2112". */
    static String codeOf(String text) {
        if (text == null) return null;
        Matcher m = CODE.matcher(text.trim());
        return m.find() ? m.group(1) : null;
    }

    private static boolean isBank(String type) {
        String s = norm(type);
        return s.contains("bank") || s.contains("cheque") || s.contains("transfer") || s.contains("dd");
    }

    private static void add(Map<String, Double> m, String code, double amt) {
        if (amt != 0) m.merge(code, amt, Double::sum);
    }

    private static String loanCode(String loanType) {
        String s = norm(loanType);
        if (s.contains("housing")) return "2213";
        if (s.contains("2")) return "2212";
        return "2211";
    }

    /** Assets and expenses are debit balances, liabilities and income are credit balances. */
    private static double natural(String code, double netDebit) {
        char c = code.charAt(0);
        return (c == '1' || c == '3') ? -netDebit : netDebit;
    }

    /** The entries of the year, kept as net debit per account head. */
    private static final class Books {
        final LocalDate from, asOn;
        final Map<String, Double> cum = new HashMap<>();
        final Map<String, Double> open = new HashMap<>();
        final Set<String> used = new HashSet<>();
        final Set<String> codes = new HashSet<>();

        Books(LocalDate from, LocalDate asOn) { this.from = from; this.asOn = asOn; }

        void post(LocalDate d, String code, double netDebit) {
            if (d == null || code == null || netDebit == 0 || d.isAfter(asOn)) return;
            used.add(code);
            cum.merge(code, netDebit, Double::sum);
            if (d.isBefore(from)) open.merge(code, netDebit, Double::sum);
        }
    }

    /** Money received: cash or bank is debited, every head is credited. */
    private static void received(Books b, LocalDate d, boolean bank, Map<String, Double> credits) {
        double total = 0;
        for (Map.Entry<String, Double> e : credits.entrySet()) {
            b.post(d, e.getKey(), -e.getValue());
            total += e.getValue();
        }
        b.post(d, bank ? "2112" : "2111", total);
    }

    /** Money paid: every head is debited, cash or bank is credited. */
    private static void paid(Books b, LocalDate d, boolean bank, Map<String, Double> debits) {
        double total = 0;
        for (Map.Entry<String, Double> e : debits.entrySet()) {
            b.post(d, e.getKey(), e.getValue());
            total += e.getValue();
        }
        b.post(d, bank ? "2112" : "2111", -total);
    }

    private static String jsonField(String obj, String... keys) {
        for (String k : keys) {
            Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(obj);
            if (m.find()) return m.group(1);
        }
        return "";
    }

    private static final Pattern OBJ = Pattern.compile("\\{[^{}]*\\}");

    // ---------- reading the transactions (shared by Grading and Trial Balance) ----------

    private Books buildBooks(String level, String clusterName, String vazhvathramName, LocalDate from, LocalDate asOn) {
        String lv = norm(level);
        boolean federation = !(lv.startsWith("cluster") || lv.startsWith("vazh"));
        boolean byVaz = lv.startsWith("vazh");

        Set<String> codes = new HashSet<>();
        for (Member m : members.findAll()) {
            boolean ok = federation
                    || (norm(m.getClusterName()).equals(norm(clusterName))
                        && (!byVaz || norm(m.getVazhvathramName()).equals(norm(vazhvathramName))));
            if (ok) codes.add(norm(m.getMemberCode()));
        }

                // Other Receipts and Other Payments carry no group, so they are tied to a group through its bank account numbers
        Set<String> groupKeys = new HashSet<>();
        Set<String> accountNos = new HashSet<>();
        if (!federation) {
            for (Member m : members.findAll()) {
                if (codes.contains(norm(m.getMemberCode()))) {
                    groupKeys.add(norm(m.getVazhvathramCode()));
                    groupKeys.add(norm(m.getVazhvathramName()));
                }
            }
            groupKeys.remove("");
            for (BankAccount a : bankAccounts.findAll()) {
                if (groupKeys.contains(norm(a.getVazhvathramCode())) || groupKeys.contains(norm(a.getVazhvathramName()))) {
                    String no = norm(a.getAccountNumber());
                    if (!no.isEmpty()) accountNos.add(no);
                }
            }
        }

        Books b = new Books(from, asOn);
        b.codes.addAll(codes);

        for (MemberReceipt r : receipts.findAll()) {
            if (!codes.contains(norm(r.getMemberCode()))) continue;
            Map<String, Double> c = new LinkedHashMap<>();
            add(c, "1131", amount(r.getRegularSavings()));
            add(c, "1132", amount(r.getBulletSavings()));
            add(c, "1133", amount(r.getSpecialSavingsAmount()) + amount(r.getSpecialSavingsMoreAmount()));
            add(c, "2211", amount(r.getLivelihoodLoanSupport1()));
            add(c, "2212", amount(r.getLivelihoodLoanSupport2()));
            add(c, "2213", amount(r.getHousingLoan()));
            add(c, "3111", amount(r.getServiceCost1()));
            add(c, "3112", amount(r.getServiceCost2()));
            add(c, "3113", amount(r.getHousingServiceCost()));
            add(c, "3311", amount(r.getSubsEntFee()));
            add(c, "1311", amount(r.getMemberLife()));
            add(c, "1312", amount(r.getSpouseLife()));
            add(c, "1314", amount(r.getHealth()));
            add(c, "1318", amount(r.getTataAiaMember()));
            add(c, "1319", amount(r.getTataAiaSpouse()));
            add(c, "1371", amount(r.getLifeMember()));
            add(c, "1372", amount(r.getLifeSpouse()));
            add(c, "1373", amount(r.getMutualHealth()));
            add(c, "1361", amount(r.getNalam()));
            received(b, parseDate(r.getReceiptDate()), isBank(r.getCash()), c);
        }

        for (MemberPayment p : payments.findAll()) {
            if (!codes.contains(norm(p.getMemberCode()))) continue;
            Map<String, Double> d = new LinkedHashMap<>();
            add(d, "1131", amount(p.getSavings()));
            add(d, "1132", amount(p.getBulletSavings()));
            add(d, "1133", amount(p.getSpecialSavingsAmount()) + amount(p.getSpecialSavingsMoreAmount()));
            add(d, "4121", amount(p.getSavingsIncentive()));
            add(d, "4122", amount(p.getSpecialSavingsIncentive()));
            add(d, loanCode(p.getLoanType()), amount(p.getLoanAmount()));
            paid(b, parseDate(p.getVoucherDate()), isBank(p.getVoucherType()), d);
        }

        for (MemberJournal j : memberJournals.findAll()) {
            String who = norm(j.getMember());
            if (!(codes.contains(who) || codes.contains(who.split("[\\s-]+")[0]))) continue;
            LocalDate d = parseDate(j.getDate());
            line(b, d, j.getSubLed1(), j.getType1(), j.getAmt1());
            line(b, d, j.getSubLed2(), j.getType2(), j.getAmt2());
            line(b, d, j.getSubLed3(), j.getType3(), j.getAmt3());
            line(b, d, j.getSubLed4(), j.getType4(), j.getAmt4());
            line(b, d, j.getSubLed5(), j.getType5(), j.getAmt5());
            line(b, d, j.getSubLed6(), j.getType6(), j.getAmt6());
        }

        if (federation || !accountNos.isEmpty()) {
            for (OtherReceipt r : otherReceipts.findAll()) {
                if (!federation && !accountNos.contains(norm(r.getAccountNo()))) continue;
                Map<String, Double> c = new LinkedHashMap<>();
                add(c, codeOf(r.getSubLedger()) == null ? "" : codeOf(r.getSubLedger()), amount(r.getAmount()));
                String lines = r.getSubLedgerLines() == null ? "" : r.getSubLedgerLines();
                Matcher m = OBJ.matcher(lines);
                while (m.find()) {
                    String code = codeOf(jsonField(m.group(), "subLedger"));
                    if (code != null) add(c, code, amount(jsonField(m.group(), "amount")));
                }
                c.remove("");
                received(b, parseDate(r.getReceiptDate()), isBank(r.getReceiptType()), c);
            }

            for (OtherPayment p : otherPayments.findAll()) {
                if (!federation && !accountNos.contains(norm(p.getAccountNo()))) continue;
                Map<String, Double> d = new LinkedHashMap<>();
                String c0 = codeOf(p.getSl());
                if (c0 != null) add(d, c0, amount(p.getAmount()));
                String[] heads = {p.getSubLed1(), p.getSubLed2(), p.getSubLed3(), p.getSubLed4(),
                        p.getSubLed5(), p.getSubLed6(), p.getSubLed7(), p.getSubLed8()};
                String[] amts = {p.getAmt1(), p.getAmt2(), p.getAmt3(), p.getAmt4(),
                        p.getAmt5(), p.getAmt6(), p.getAmt7(), p.getAmt8()};
                for (int i = 0; i < heads.length; i++) {
                    String code = codeOf(heads[i]);
                    if (code != null) add(d, code, amount(amts[i]));
                }
                paid(b, parseDate(p.getVoucherDate()), isBank(p.getVoucherType()), d);
            }

            for (OtherJournal j : otherJournals.findAll()) {
                if (!federation) continue;
                LocalDate d = parseDate(j.getJournalDate());
                line(b, d, j.getSubLedgerMain(), j.getDebitCredit(), j.getAmountMain());
                String rows = j.getRowsJson() == null ? "" : j.getRowsJson();
                Matcher m = OBJ.matcher(rows);
                while (m.find()) {
                    line(b, d, jsonField(m.group(), "subLedger", "subLed"),
                            jsonField(m.group(), "debitCredit", "type"), jsonField(m.group(), "amount", "amt"));
                }
            }
        }

        return b;
    }

    // ---------- the Grading report ----------

    public Output pearls(String level, String clusterName, String vazhvathramName, LocalDate from, LocalDate asOn) {
        String lv = norm(level);
        boolean federation = !(lv.startsWith("cluster") || lv.startsWith("vazh"));
        boolean byVaz = lv.startsWith("vazh");
        Books b = buildBooks(level, clusterName, vazhvathramName, from, asOn);
        Set<String> codes = b.codes;

        Map<String, Double> bal = new HashMap<>();
        Map<String, Double> open = new HashMap<>();
        for (Map.Entry<String, Double> e : b.cum.entrySet()) {
            String code = e.getKey();
            double now = natural(code, e.getValue());
            boolean profitAndLoss = code.charAt(0) == '3' || code.charAt(0) == '4';
            double before = natural(code, b.open.getOrDefault(code, 0.0));
            bal.put(code, profitAndLoss ? now - before : now);
            if (!profitAndLoss) open.put(code, before);
        }

        double par3 = 0, par12 = 0, par1to12 = 0, os = 0;
        for (LoanService.LoanRow lr : loans.overview(asOn, false)) {
            if (!codes.contains(norm(lr.memberCode()))) continue;
            os += lr.outstanding();
            if (lr.overdueDays() > 90) par3 += lr.outstanding();
            if (lr.overdueDays() > 365) par12 += lr.outstanding();
            if (lr.overdueDays() >= 30 && lr.overdueDays() <= 365) par1to12 += lr.outstanding();
        }

        List<String> missing = new ArrayList<>();
        for (String h : KEY_HEADS) if (!b.used.contains(h)) missing.add(h);

        List<String> notes = new ArrayList<>();
        if (!federation) notes.add("Other receipts, other payments and other journals are not linked to a cluster, so they are counted only at Federation level.");
        notes.add("Year-start balances come from entries dated before the financial year start. Heads with no entry count as 0.");
        notes.add("Not counted from member receipts: donation, Jothi, risk, DRR and specified programme funds, pension, endowment, crop, livestock, mutual livestock/crop, funeral and admin.");

        String clusterCode = "";
        if (clusterName != null && !clusterName.isBlank()) {
            for (Cluster c : clusters.findAll()) {
                if (norm(c.getClusterName()).equals(norm(clusterName))) { clusterCode = c.getClusterCode() == null ? "" : c.getClusterCode(); break; }
            }
        }

        PearlsMath.Report report = PearlsMath.compute(bal, open, par3, par12, par1to12, os);
        return new Output(new Header(federation ? "Federation" : (byVaz ? "Vazhvathram" : "Cluster"),
                nzs(clusterName), nzs(vazhvathramName), clusterCode, from.toString(), asOn.toString(), missing, notes), report);
    }

    // ---------- the Trial Balance ----------

    public record TbRow(String code, double opening, double closing) {}

    /** Net debit (positive) or net credit (negative) of every head: before "from" and up to "to". */
    public List<TbRow> trialBalance(String level, String clusterName, String vazhvathramName, LocalDate from, LocalDate to) {
        Books b = buildBooks(level, clusterName, vazhvathramName, from, to);
        List<TbRow> rows = new ArrayList<>();
        for (Map.Entry<String, Double> e : new TreeMap<>(b.cum).entrySet()) {
            rows.add(new TbRow(e.getKey(), b.open.getOrDefault(e.getKey(), 0.0), e.getValue()));
        }
        return rows;
    }

    private static String nzs(String s) { return s == null ? "" : s; }

    /** One journal line: type containing "cr" is a credit, anything else a debit. */
    private static void line(Books b, LocalDate d, String subLedger, String type, String amt) {
        String code = codeOf(subLedger);
        double a = amount(amt);
        if (code == null || a == 0) return;
        b.post(d, code, norm(type).contains("cr") ? -a : a);
    }
}
