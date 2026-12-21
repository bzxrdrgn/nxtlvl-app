package com.lmscrm.web.admin;

import com.lmscrm.domain.Payment;
import com.lmscrm.domain.PaymentStatus;
import com.lmscrm.domain.Role;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.OnlinePaymentRepository;
import com.lmscrm.repository.PaymentRepository;
import com.lmscrm.service.NotFoundException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin/payments")
public class AdminPaymentController {

    private final PaymentRepository payments;
    private final AppUserRepository users;
    private final CourseRepository courses;
    private final OnlinePaymentRepository onlinePayments;

    public AdminPaymentController(PaymentRepository payments, AppUserRepository users, CourseRepository courses,
                                  OnlinePaymentRepository onlinePayments) {
        this.onlinePayments = onlinePayments;
        this.payments = payments;
        this.users = users;
        this.courses = courses;
    }

    @GetMapping
    public String list(@RequestParam(required = false) PaymentStatus status, Model model) {
        List<Payment> all = payments.findAllByOrderByDueDateDesc();
        List<Payment> shown = status == null ? all : all.stream().filter(p -> p.getDisplayStatus() == status).toList();
        model.addAttribute("payments", shown);
        model.addAttribute("status", status);
        model.addAttribute("statuses", PaymentStatus.values());
        model.addAttribute("total", shown.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("received", shown.stream().map(Payment::getReceived).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("due", shown.stream().map(Payment::getBalanceDue).reduce(BigDecimal.ZERO, BigDecimal::add));
        return "admin/payments";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Long studentId, Model model) {
        Payment p = new Payment();
        p.setDueDate(LocalDate.now());
        if (studentId != null) users.findById(studentId).ifPresent(p::setStudent);
        return form(model, p, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        return form(model, payments.findById(id).orElseThrow(() -> new NotFoundException("Payment")), null);
    }

    private String form(Model model, Payment p, String error) {
        model.addAttribute("payment", p);
        model.addAttribute("students", users.findByRoleOrderByFullNameAsc(Role.STUDENT));
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        model.addAttribute("statuses", PaymentStatus.values());
        model.addAttribute("error", error);
        return "admin/payment-form";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam Long studentId,
                       @RequestParam(required = false) Long courseId, @RequestParam BigDecimal amount,
                       @RequestParam(defaultValue = "USD") String currency, @RequestParam PaymentStatus status,
                       @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) LocalDate paidOn,
                       @RequestParam(required = false) String method, @RequestParam(required = false) String reference,
                       @RequestParam(required = false) String note, @RequestParam(required = false) String returnTo,
                       @RequestParam(required = false) BigDecimal amountPaid,
                       @RequestParam(required = false) BigDecimal refundAmount,
                       @RequestParam(required = false) LocalDate refundedOn,
                       Model model, RedirectAttributes ra) {
        Payment p = id == null ? new Payment() : payments.findById(id).orElseThrow(() -> new NotFoundException("Payment"));
        p.setStudent(users.findById(studentId).filter(u -> u.getRole() == Role.STUDENT).orElseThrow(() -> new NotFoundException("Student")));
        p.setCourse(courseId == null ? null : courses.findById(courseId).orElse(null));
        p.setAmount(amount);
        p.setCurrency(currency == null || currency.isBlank() ? "USD" : currency.trim().toUpperCase());
        p.setStatus(status);
        p.setDueDate(dueDate);
        p.setPaidOn(status == PaymentStatus.PAID && paidOn == null ? LocalDate.now() : paidOn);
        p.setMethod(method);
        p.setReference(reference);
        p.setNote(note);
        p.setAmountPaid(amountPaid);
        p.setRefundAmount(refundAmount);
        p.setRefundedOn(status == PaymentStatus.REFUNDED && refundedOn == null ? LocalDate.now() : refundedOn);
        if (status == PaymentStatus.PARTIAL && p.getPaidOn() == null && amountPaid != null) p.setPaidOn(LocalDate.now());

        if (amount == null || amount.signum() <= 0) return form(model, p, "Amount must be more than zero.");
        if (status == PaymentStatus.PARTIAL && (amountPaid == null || amountPaid.signum() <= 0 || amountPaid.compareTo(amount) >= 0))
            return form(model, p, "For a partial payment, enter the amount received so far (less than the full amount).");
        if (amountPaid != null && amountPaid.signum() < 0) return form(model, p, "Amount received can't be negative.");
        if (refundAmount != null && refundAmount.signum() < 0) return form(model, p, "Refund can't be negative.");

        payments.save(p);
        ra.addFlashAttribute("success", "Payment saved.");
        return "redirect:" + AdminGradeController.safeReturn(returnTo, "/admin/payments");
    }

    @PostMapping("/{id}/mark-paid")
    public String markPaid(@PathVariable Long id, @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        Payment p = payments.findById(id).orElseThrow(() -> new NotFoundException("Payment"));
        p.setStatus(PaymentStatus.PAID);
        p.setPaidOn(LocalDate.now());
        payments.save(p);
        ra.addFlashAttribute("success", "Payment marked as paid.");
        return "redirect:" + AdminGradeController.safeReturn(returnTo, "/admin/payments");
    }

    @PostMapping("/{id}/mark-refunded")
    public String markRefunded(@PathVariable Long id, @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        Payment p = payments.findById(id).orElseThrow(() -> new NotFoundException("Payment"));
        p.setStatus(PaymentStatus.REFUNDED);
        p.setRefundedOn(LocalDate.now());
        payments.save(p);
        ra.addFlashAttribute("success", "Refund recorded.");
        return "redirect:" + AdminGradeController.safeReturn(returnTo, "/admin/payments");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        onlinePayments.unlinkPayment(id);
        payments.deleteById(id);
        ra.addFlashAttribute("success", "Payment deleted.");
        return "redirect:" + AdminGradeController.safeReturn(returnTo, "/admin/payments");
    }
}
