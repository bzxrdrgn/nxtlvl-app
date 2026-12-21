package com.lmscrm.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A student buying access to a course online with Finik QR. The id is the PaymentId sent to Finik; Finik's webhook
 * names it again when the money arrives, and only then is the student enrolled.
 */
@Entity
@Table(name = "online_payment")
public class OnlinePayment {

    @Id
    @Column(length = 36)
    private String id;

    @ManyToOne(optional = false)
    private AppUser student;

    @ManyToOne(optional = false)
    private Course course;

    /** In Kyrgyz som. */
    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OnlinePaymentStatus status = OnlinePaymentStatus.STARTED;

    @Column(length = 2000)
    private String paymentUrl;

    private String transactionId;
    private String operationId;

    @Column(length = 500)
    private String error;

    /** The CRM payment record made when the money arrived. */
    @ManyToOne
    private Payment payment;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime paidAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public OnlinePaymentStatus getStatus() { return status; }
    public void setStatus(OnlinePaymentStatus status) { this.status = status; }
    public String getPaymentUrl() { return paymentUrl; }
    public void setPaymentUrl(String paymentUrl) { this.paymentUrl = paymentUrl; }
    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }
    public String getOperationId() { return operationId; }
    public void setOperationId(String operationId) { this.operationId = operationId; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public Payment getPayment() { return payment; }
    public void setPayment(Payment payment) { this.payment = payment; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public boolean isPaid() { return status == OnlinePaymentStatus.PAID; }
}
