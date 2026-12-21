package com.lmscrm.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
public class Payment {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private AppUser student;

    /** Optional: what the payment is for. */
    @ManyToOne
    private Course course;

    @NotNull @Positive
    private BigDecimal amount;

    private String currency = "USD";

    @Enumerated(EnumType.STRING)
    private PaymentStatus status = PaymentStatus.PENDING;

    private LocalDate dueDate;
    private LocalDate paidOn;

    /** For partial payments: how much has come in so far. */
    private BigDecimal amountPaid;

    /** For refunds: how much goes back to the student (defaults to what they paid). */
    private BigDecimal refundAmount;
    private LocalDate refundedOn;

    /** e.g. Card, Bank transfer, Cash. */
    private String method;
    private String reference;

    @Column(length = 1000)
    private String note;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDate getPaidOn() { return paidOn; }
    public void setPaidOn(LocalDate paidOn) { this.paidOn = paidOn; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public LocalDate getRefundedOn() { return refundedOn; }
    public void setRefundedOn(LocalDate refundedOn) { this.refundedOn = refundedOn; }

    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    /** Money that actually came in from the student. */
    public BigDecimal getReceived() {
        return switch (status) {
            case PAID -> nz(amount);
            case PARTIAL, PENDING, OVERDUE -> nz(amountPaid).min(nz(amount));
            case REFUND_DUE, REFUNDED -> amountPaid == null ? nz(amount) : amountPaid;
        };
    }

    /** What the student still owes on this payment. */
    public BigDecimal getBalanceDue() {
        return switch (status) {
            case PENDING, OVERDUE, PARTIAL -> nz(amount).subtract(nz(amountPaid)).max(BigDecimal.ZERO);
            default -> BigDecimal.ZERO;
        };
    }

    /** What goes (or went) back to the student. */
    public BigDecimal getRefundTotal() {
        if (status != PaymentStatus.REFUND_DUE && status != PaymentStatus.REFUNDED) return BigDecimal.ZERO;
        return refundAmount == null ? getReceived() : refundAmount;
    }

    /** Recognition date for accrual accounting: when the tuition falls due, or when it was paid if no due date. */
    public LocalDate getAccrualDate() { return dueDate != null ? dueDate : paidOn != null ? paidOn : LocalDate.now(); }

    /**
     * Tuition revenue this payment earns (IFRS 15, billed when due). A refunded payment only earned what actually
     * came in; the refund itself is booked separately as a reduction of revenue.
     */
    public BigDecimal getRecognizedRevenue() {
        return status == PaymentStatus.REFUND_DUE || status == PaymentStatus.REFUNDED ? getReceived() : nz(amount);
    }

    /** When a refund reduces revenue: the day it went out, or today while it is still due. */
    public LocalDate getRefundDate() { return refundedOn != null ? refundedOn : LocalDate.now(); }

    /** Status to show: pending payments past their due date show as overdue. */
    public PaymentStatus getDisplayStatus() { return isEffectivelyOverdue() ? PaymentStatus.OVERDUE : status; }

    /** Pending payments past their due date count as overdue even before an admin marks them. */
    public boolean isEffectivelyOverdue() {
        return status == PaymentStatus.OVERDUE
                || (status == PaymentStatus.PENDING && dueDate != null && dueDate.isBefore(LocalDate.now()));
    }
}
