package com.lmscrm.web.student;

import com.lmscrm.domain.AppUser;
import com.lmscrm.domain.Course;
import com.lmscrm.domain.Enrollment;
import com.lmscrm.domain.OnlinePayment;
import com.lmscrm.finik.CheckoutService;
import com.lmscrm.finik.FinikService;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.OnlinePaymentRepository;
import com.lmscrm.service.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Students buy access to courses online with Finik QR. */
@Controller
@RequestMapping("/student")
public class StudentCheckoutController {

    private final CheckoutService checkout;
    private final FinikService finik;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final OnlinePaymentRepository online;
    private final AppUserRepository users;
    private final String baseUrl;

    public StudentCheckoutController(CheckoutService checkout, FinikService finik, CourseRepository courses,
                                     EnrollmentRepository enrollments, OnlinePaymentRepository online,
                                     AppUserRepository users, @Value("${app.base-url:}") String baseUrl) {
        this.checkout = checkout;
        this.finik = finik;
        this.courses = courses;
        this.enrollments = enrollments;
        this.online = online;
        this.users = users;
        this.baseUrl = baseUrl.trim().replaceAll("/+$", "");
    }

    private AppUser me(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new NotFoundException("User"));
    }

    /** Courses on sale, with the ones the student already has marked. */
    @GetMapping("/catalog")
    public String catalog(Authentication auth, Model model) {
        AppUser me = me(auth);
        Set<Long> mine = enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                .map(Enrollment::getCourse).map(Course::getId).collect(Collectors.toSet());
        List<Course> forSale = courses.findAllByOrderByTitleAsc().stream().filter(Course::isForSale).toList();
        model.addAttribute("courses", forSale);
        model.addAttribute("mine", mine);
        model.addAttribute("payments", online.findByStudentIdOrderByCreatedAtDesc(me.getId()).stream()
                .filter(p -> p.getStatus() != com.lmscrm.domain.OnlinePaymentStatus.FAILED).toList());
        model.addAttribute("enabled", finik.isEnabled());
        return "student/catalog";
    }

    @PostMapping("/courses/{id}/buy")
    public String buy(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        AppUser me = me(auth);
        Course c = courses.findById(id).filter(Course::isForSale).orElseThrow(() -> new NotFoundException("Course"));
        try {
            String base = baseUrl.isEmpty() ? ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString() : baseUrl;
            OnlinePayment op = checkout.start(me, c, base);
            return "redirect:" + op.getPaymentUrl();
        } catch (IllegalArgumentException | FinikService.FinikException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/student/catalog";
        }
    }

    /** Where Finik sends the student back to. Shows whether the payment has been confirmed yet. */
    @GetMapping("/payments/{id}")
    public String payment(@PathVariable String id, Authentication auth, Model model) {
        AppUser me = me(auth);
        OnlinePayment op = online.findById(id).filter(p -> p.getStudent().getId().equals(me.getId()))
                .orElseThrow(() -> new NotFoundException("Payment"));
        model.addAttribute("op", op);
        model.addAttribute("crumbs", List.of(com.lmscrm.web.Crumbs.home("/student"),
                new com.lmscrm.web.Crumbs.Crumb("Course catalog", "/student/catalog")));
        return "student/payment";
    }
}
