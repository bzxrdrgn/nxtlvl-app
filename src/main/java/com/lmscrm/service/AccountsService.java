package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.ExpenseRepository;
import com.lmscrm.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * The school's books laid out the IFRS way: income and expenses for a period (statement of profit or loss, accrual
 * basis) and assets, liabilities and equity as of today (statement of financial position).
 *
 * Tuition is recognised as revenue when it falls due (IFRS 15); a refund reduces revenue when it is agreed. Expenses
 * are recognised when they are owed. Cash is what came in minus what went out; amounts students still owe are
 * receivables; unpaid bills, teacher pay and refunds are liabilities. Equity is assets minus liabilities, which equals
 * the profit earned since the school started using the platform.
 */
@Service
@Transactional(readOnly = true)
public class AccountsService {

    private final PaymentRepository payments;
    private final ExpenseRepository expenses;

    public AccountsService(PaymentRepository payments, ExpenseRepository expenses) {
        this.payments = payments;
        this.expenses = expenses;
    }

    /** One line in a list: a payment, refund, bill or balance. */
    public record Entry(LocalDate date, String party, String detail, BigDecimal amount, String status, String color, String link) {}

    /** A subtotal with its lines. */
    public record Block(String label, BigDecimal total, String color, List<Entry> entries) {}

    public record Statements(Period period,
                             Block tuition, Block refunds, BigDecimal netRevenue,
                             List<Block> expenseBlocks, BigDecimal totalExpenses, BigDecimal profit,
                             BigDecimal cashIn, BigDecimal refundsPaidOut, BigDecimal expensesPaidOut, BigDecimal cash,
                             Block receivables, BigDecimal totalAssets,
                             Block teacherPayables, Block otherPayables, Block refundsDue, BigDecimal totalLiabilities) {
        public BigDecimal equity() { return totalAssets.subtract(totalLiabilities); }
        public String profitColor() { return profit.signum() < 0 ? "red" : "green"; }
        public String equityColor() { return equity().signum() < 0 ? "red" : "green"; }
    }

    private static BigDecimal sum(List<Entry> l) { return l.stream().map(Entry::amount).reduce(BigDecimal.ZERO, BigDecimal::add); }
    private static BigDecimal sumOf(java.util.stream.Stream<BigDecimal> s) { return s.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add); }

    private static String course(Payment p) { return p.getCourse() == null ? "General" : p.getCourse().getTitle(); }

    private static String who(Expense e) {
        if (e.getTeacher() != null) return e.getTeacher().getFullName();
        return e.getPayee() == null || e.getPayee().isBlank() ? e.getCategory().getLabel() : e.getPayee();
    }

    private static String what(Expense e) {
        if (e.getDescription() != null && !e.getDescription().isBlank()) return e.getDescription();
        return e.getCourse() == null ? e.getCategory().getLabel() : e.getCourse().getTitle();
    }

    private static Entry bill(Expense e) {
        return new Entry(e.getAccrualDate(), who(e), what(e), e.getAmount(), e.isPaid() ? "Paid" : e.getStatusLabel(),
                e.isPaid() ? "green" : "red", "/admin/expenses/" + e.getId() + "/edit");
    }

    public Statements statements(Period p) {
        List<Payment> allPayments = payments.findAll();
        List<Expense> allExpenses = expenses.findAll();
        Comparator<Entry> byDate = Comparator.comparing(Entry::date, Comparator.nullsLast(Comparator.naturalOrder()));

        // ---- Income (period)
        List<Entry> tuition = allPayments.stream().filter(x -> p.contains(x.getAccrualDate()))
                .filter(x -> x.getRecognizedRevenue().signum() > 0)
                .map(x -> new Entry(x.getAccrualDate(), x.getStudent().getFullName(), course(x), x.getRecognizedRevenue(),
                        x.getDisplayStatus().getLabel(), x.getDisplayStatus().getColor(), "/admin/students/" + x.getStudent().getId()))
                .sorted(byDate).toList();
        List<Entry> refunds = allPayments.stream()
                .filter(x -> x.getStatus() == PaymentStatus.REFUNDED || x.getStatus() == PaymentStatus.REFUND_DUE)
                .filter(x -> p.contains(x.getRefundDate()))
                .map(x -> new Entry(x.getRefundDate(), x.getStudent().getFullName(), course(x), x.getRefundTotal().negate(),
                        x.getDisplayStatus().getLabel(), "purple", "/admin/payments/" + x.getId() + "/edit"))
                .sorted(byDate).toList();
        Block tuitionBlock = new Block("Tuition revenue", sum(tuition), "green", tuition);
        Block refundBlock = new Block("Refunds to students", sum(refunds), "purple", refunds);
        BigDecimal netRevenue = tuitionBlock.total().add(refundBlock.total());

        // ---- Expenses (period), by category
        List<Block> expenseBlocks = new ArrayList<>();
        for (ExpenseCategory c : ExpenseCategory.values()) {
            List<Entry> l = allExpenses.stream().filter(e -> e.getCategory() == c && p.contains(e.getAccrualDate()))
                    .map(AccountsService::bill).sorted(byDate).toList();
            if (!l.isEmpty()) expenseBlocks.add(new Block(c.getLabel(), sum(l), "red", l));
        }
        BigDecimal totalExpenses = expenseBlocks.stream().map(Block::total).reduce(BigDecimal.ZERO, BigDecimal::add);

        // ---- Assets (today)
        BigDecimal cashIn = sumOf(allPayments.stream().map(Payment::getReceived));
        BigDecimal refundsOut = sumOf(allPayments.stream().filter(x -> x.getStatus() == PaymentStatus.REFUNDED).map(Payment::getRefundTotal));
        BigDecimal expensesOut = sumOf(allExpenses.stream().filter(Expense::isPaid).map(Expense::getAmount));
        BigDecimal cash = cashIn.subtract(refundsOut).subtract(expensesOut);
        List<Entry> recv = allPayments.stream().filter(x -> x.getBalanceDue().signum() > 0)
                .map(x -> new Entry(x.getDueDate(), x.getStudent().getFullName(), course(x), x.getBalanceDue(),
                        x.getDisplayStatus().getLabel(), x.getDisplayStatus().getColor(), "/admin/students/" + x.getStudent().getId()))
                .sorted(byDate).toList();
        Block receivables = new Block("Trade receivables (tuition students owe)", sum(recv), "blue", recv);
        BigDecimal totalAssets = cash.add(receivables.total());

        // ---- Liabilities (today)
        List<Entry> teacherDue = allExpenses.stream().filter(e -> !e.isPaid() && e.getCategory() == ExpenseCategory.TEACHER)
                .map(AccountsService::bill).sorted(byDate).toList();
        List<Entry> otherDue = allExpenses.stream().filter(e -> !e.isPaid() && e.getCategory() != ExpenseCategory.TEACHER)
                .map(AccountsService::bill).sorted(byDate).toList();
        List<Entry> refundDue = allPayments.stream().filter(x -> x.getStatus() == PaymentStatus.REFUND_DUE)
                .map(x -> new Entry(x.getDueDate(), x.getStudent().getFullName(), course(x), x.getRefundTotal(),
                        "Refund due", "purple", "/admin/payments/" + x.getId() + "/edit"))
                .sorted(byDate).toList();
        Block teacherPayables = new Block("Teacher pay payable", sum(teacherDue), "red", teacherDue);
        Block otherPayables = new Block("Other trade payables (unpaid bills)", sum(otherDue), "orange", otherDue);
        Block refundsDue = new Block("Refunds payable to students", sum(refundDue), "purple", refundDue);
        BigDecimal totalLiabilities = teacherPayables.total().add(otherPayables.total()).add(refundsDue.total());

        return new Statements(p, tuitionBlock, refundBlock, netRevenue, expenseBlocks, totalExpenses,
                netRevenue.subtract(totalExpenses), cashIn, refundsOut, expensesOut, cash, receivables, totalAssets,
                teacherPayables, otherPayables, refundsDue, totalLiabilities);
    }
}
