package com.example.backend;

import com.example.backend.entity.*;
import com.example.backend.repository.*;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

import static com.example.backend.ReportUtil.*;

@Service
public class ReportService {
    public record Table(String title, List<String> header, List<List<String>> rows) {}

    private final AttendanceRepository attendances;
    private final MemberRepository members;
    private final SavingRepository savings;
    private final DebtRepository debts;
    private final MemberReceiptRepository memberReceipts;
    private final MemberPaymentRepository memberPayments;
    private final OtherReceiptRepository otherReceipts;
    private final OtherPaymentRepository otherPayments;

    public ReportService(AttendanceRepository attendances, MemberRepository members, SavingRepository savings,
                         DebtRepository debts, MemberReceiptRepository memberReceipts,
                         MemberPaymentRepository memberPayments, OtherReceiptRepository otherReceipts,
                         OtherPaymentRepository otherPayments) {
        this.attendances = attendances;
        this.members = members;
        this.savings = savings;
        this.debts = debts;
        this.memberReceipts = memberReceipts;
        this.memberPayments = memberPayments;
        this.otherReceipts = otherReceipts;
        this.otherPayments = otherPayments;
    }

    public Table meetings(String title, LocalDate from, LocalDate to) {
        List<Attendance> list = new ArrayList<>();
        for (Attendance a : attendances.findAll()) {
            if (between(parseDate(a.getMeetingDate()), from, to)) list.add(a);
        }
        list.sort(Comparator.comparing(a -> parseDate(a.getMeetingDate())));
        List<List<String>> rows = new ArrayList<>();
        for (Attendance a : list) {
            String time = (nz(a.getStartTime()) + " - " + nz(a.getEndTime())).equals(" - ") ? ""
                    : nz(a.getStartTime()) + " - " + nz(a.getEndTime());
            String status = a.isNotConducted() ? "Not conducted: " + nz(a.getReason()) : "Held";
            rows.add(List.of(nz(a.getMeetingDate()), nz(a.getMeetingNumber()), nz(a.getVenue()), time, status,
                    String.valueOf(countMembers(a.getAttendedMembers())), nz(a.getAgenda()),
                    nz(a.getDiscussion()), nz(a.getDecisions()), nz(a.getNextMeetingDate())));
        }
        return new Table(title, List.of("Date", "No.", "Venue", "Time", "Status", "Present", "Agenda", "Discussion",
                "Decisions", "Next meeting"), rows);
    }

    public Table memberWise() {
        Map<Long, Double> sav = new HashMap<>(), loan = new HashMap<>(), out = new HashMap<>();
        for (Saving s : savings.findAll())
            sav.merge(s.getMemberId(), amount(s.getTotalCumulativeAmount()), Double::sum);
        for (Debt d : debts.findAll()) {
            loan.merge(d.getMemberId(), amount(d.getLoanAmount()), Double::sum);
            out.merge(d.getMemberId(), amount(d.getPresentOutstanding()), Double::sum);
        }
        List<Member> all = new ArrayList<>(members.findAll());
        all.sort(Comparator.comparing(m -> nz(m.getMemberName()).toLowerCase()));
        List<List<String>> rows = new ArrayList<>();
        double ts = 0, tl = 0, to = 0;
        for (Member m : all) {
            double s = sav.getOrDefault(m.getId(), 0.0), l = loan.getOrDefault(m.getId(), 0.0),
                   o = out.getOrDefault(m.getId(), 0.0);
            ts += s; tl += l; to += o;
            rows.add(List.of(nz(m.getMemberCode()), nz(m.getMemberName()), money(s), money(l), money(l - o), money(o)));
        }
        if (!rows.isEmpty()) rows.add(List.of("", "TOTAL", money(ts), money(tl), money(tl - to), money(to)));
        return new Table("Member-wise report",
                List.of("Code", "Member", "Savings", "Loans taken", "Loans repaid (taken - outstanding)",
                        "Loan outstanding"), rows);
    }

    public Table financial(String title, LocalDate from, LocalDate to) {
        double[] r = new double[4];
        int[] n = new int[4];
        for (MemberReceipt x : memberReceipts.findAll())
            if (between(parseDate(x.getReceiptDate()), from, to)) { r[0] += amount(x.getTotal()); n[0]++; }
        for (OtherReceipt x : otherReceipts.findAll())
            if (between(parseDate(x.getReceiptDate()), from, to)) { r[1] += amount(x.getTotal()); n[1]++; }
        for (MemberPayment x : memberPayments.findAll())
            if (between(parseDate(x.getVoucherDate()), from, to)) { r[2] += amount(x.getTotal()); n[2]++; }
        for (OtherPayment x : otherPayments.findAll())
            if (between(parseDate(x.getVoucherDate()), from, to)) { r[3] += amount(x.getTotal()); n[3]++; }
        double receipts = r[0] + r[1], payments = r[2] + r[3];
        List<List<String>> rows = List.of(
                List.of("Receipts", "Member receipts", String.valueOf(n[0]), money(r[0])),
                List.of("Receipts", "Other receipts", String.valueOf(n[1]), money(r[1])),
                List.of("Receipts", "TOTAL RECEIPTS", String.valueOf(n[0] + n[1]), money(receipts)),
                List.of("Payments", "Member payments", String.valueOf(n[2]), money(r[2])),
                List.of("Payments", "Other payments", String.valueOf(n[3]), money(r[3])),
                List.of("Payments", "TOTAL PAYMENTS", String.valueOf(n[2] + n[3]), money(payments)),
                List.of("Net", "Receipts - Payments", "", money(receipts - payments)));
        return new Table(title, List.of("Group", "Item", "Entries", "Amount"), rows);
    }
}
