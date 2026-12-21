package com.lmscrm.finik;

import com.lmscrm.domain.*;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.OnlinePaymentRepository;
import com.lmscrm.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Buying a course online: start a Finik payment, then, when Finik's webhook says the money arrived, enroll the
 * student and record the payment in the CRM. The redirect back from Finik is never trusted on its own.
 */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private final FinikService finik;
    private final OnlinePaymentRepository online;
    private final EnrollmentRepository enrollments;
    private final PaymentRepository payments;

    public CheckoutService(FinikService finik, OnlinePaymentRepository online, EnrollmentRepository enrollments,
                           PaymentRepository payments) {
        this.finik = finik;
        this.online = online;
        this.enrollments = enrollments;
        this.payments = payments;
    }

    public boolean isEnrolled(AppUser student, Course course) {
        return enrollments.findByStudentIdAndCourseId(student.getId(), course.getId()).isPresent();
    }

    /**
     * Creates the payment at Finik and returns the page where the student pays. {@code returnBase} is the address of
     * this app as the student sees it, e.g. https://nxtlvl-app-ashy.vercel.app.
     */
    public OnlinePayment start(AppUser student, Course course, String returnBase) {
        if (!course.isForSale()) throw new IllegalArgumentException("This course can't be bought online.");
        if (isEnrolled(student, course)) throw new IllegalArgumentException("You already have access to this course.");
        OnlinePayment op = new OnlinePayment();
        op.setId(UUID.randomUUID().toString());
        op.setStudent(student);
        op.setCourse(course);
        op.setAmount(course.getOnlinePrice());
        online.save(op);
        try {
            op.setPaymentUrl(finik.createPayment(op.getId(), op.getAmount(),
                    returnBase + "/student/payments/" + op.getId(), returnBase + "/finik/webhook"));
        } catch (FinikService.FinikException e) {
            op.setStatus(OnlinePaymentStatus.FAILED);
            op.setError(e.getMessage());
            online.save(op);
            throw e;
        }
        return online.save(op);
    }

    public enum Outcome { PAID, ALREADY_DONE, IGNORED }

    /** Handles a verified Finik webhook. Safe to call more than once for the same payment. */
    @Transactional
    public Outcome confirm(Map<String, Object> webhook) {
        String status = String.valueOf(webhook.get("status"));
        String transactionId = webhook.get("transactionId") == null ? null : String.valueOf(webhook.get("transactionId"));
        Object fields = webhook.get("fields");
        Object paymentId = fields instanceof Map<?, ?> f ? f.get("paymentId") : null;
        if (paymentId == null) paymentId = webhook.get("paymentId");
        if (!"succeeded".equalsIgnoreCase(status) || paymentId == null) {
            log.info("Finik webhook ignored: status={} paymentId={}", status, paymentId);
            return Outcome.IGNORED;
        }
        OnlinePayment op = online.findById(String.valueOf(paymentId)).orElse(null);
        if (op == null) {
            log.warn("Finik webhook for unknown payment {}", paymentId);
            return Outcome.IGNORED;
        }
        if (op.isPaid() || (transactionId != null && online.existsByTransactionId(transactionId))) return Outcome.ALREADY_DONE;

        BigDecimal paid = amount(webhook.get("amount"));
        if (paid != null && paid.compareTo(op.getAmount()) < 0) {
            log.warn("Finik payment {} paid {} but the course costs {}; not unlocking", op.getId(), paid, op.getAmount());
            op.setError("Paid " + paid + " som, less than the price " + op.getAmount() + " som.");
            online.save(op);
            return Outcome.IGNORED;
        }
        op.setStatus(OnlinePaymentStatus.PAID);
        op.setPaidAt(LocalDateTime.now());
        op.setTransactionId(transactionId);
        op.setOperationId(webhook.get("id") == null ? null : String.valueOf(webhook.get("id")));
        op.setError(null);

        if (!isEnrolled(op.getStudent(), op.getCourse())) enrollments.save(new Enrollment(op.getStudent(), op.getCourse()));

        Payment p = new Payment();
        p.setStudent(op.getStudent());
        p.setCourse(op.getCourse());
        p.setAmount(paid == null ? op.getAmount() : paid);
        p.setAmountPaid(p.getAmount());
        p.setCurrency("KGS");
        p.setStatus(PaymentStatus.PAID);
        p.setDueDate(LocalDate.now());
        p.setPaidOn(LocalDate.now());
        p.setMethod("Finik QR");
        p.setReference(transactionId);
        p.setNote("Paid online for course access (payment " + op.getId() + ").");
        op.setPayment(payments.save(p));
        online.save(op);
        return Outcome.PAID;
    }

    private static BigDecimal amount(Object v) {
        if (v == null) return null;
        try { return new BigDecimal(String.valueOf(v)); } catch (NumberFormatException e) { return null; }
    }
}
