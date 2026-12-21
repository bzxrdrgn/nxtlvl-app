package com.lmscrm.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Money the school pays out: teacher pay, rent, marketing... Unpaid ones are bills due. */
@Entity
public class Expense {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExpenseCategory category = ExpenseCategory.OTHER;

    /** Who gets paid, e.g. the teacher's name. */
    private String payee;

    /** For teacher pay: the teacher it goes to. */
    @ManyToOne
    private Teacher teacher;

    private String description;

    /** Optional: the course this cost belongs to (useful for teacher pay). */
    @ManyToOne
    private Course course;

    @Column(nullable = false)
    private BigDecimal amount;

    private String currency = "USD";

    /** When it is owed. */
    private LocalDate dueDate;

    /** When it was paid; empty while it is still due. */
    private LocalDate paidOn;

    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean isPaid() { return paidOn != null; }

    public boolean isOverdue() { return paidOn == null && dueDate != null && dueDate.isBefore(LocalDate.now()); }

    public String getColor() { return isPaid() ? "green" : "red"; }

    public String getStatusLabel() { return isPaid() ? "Paid" : isOverdue() ? "Overdue" : "Due"; }

    public Long getId() { return id; }
    public ExpenseCategory getCategory() { return category; }
    public void setCategory(ExpenseCategory category) { this.category = category; }
    public String getPayee() { return payee; }
    public void setPayee(String payee) { this.payee = payee; }
    public Teacher getTeacher() { return teacher; }
    public void setTeacher(Teacher teacher) { this.teacher = teacher; }
    /** Recognition date for accrual accounting: when it is owed, or when it was paid if no due date. */
    public LocalDate getAccrualDate() { return dueDate != null ? dueDate : paidOn != null ? paidOn : createdAt != null ? createdAt.toLocalDate() : LocalDate.now(); }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDate getPaidOn() { return paidOn; }
    public void setPaidOn(LocalDate paidOn) { this.paidOn = paidOn; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
