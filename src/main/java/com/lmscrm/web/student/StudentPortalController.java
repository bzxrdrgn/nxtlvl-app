package com.lmscrm.web.student;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.AnalyticsService;
import com.lmscrm.service.NotFoundException;
import com.lmscrm.service.StorageService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** The student-facing learning portal. Every query is scoped to the signed-in student. */
@Controller
@RequestMapping("/student")
public class StudentPortalController {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final MaterialRepository materials;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final AnnouncementRepository announcements;
    private final StorageService storage;
    private final AnalyticsService analytics;
    private final PasswordEncoder encoder;

    public StudentPortalController(AppUserRepository users, EnrollmentRepository enrollments, MaterialRepository materials,
                                   GradeRepository grades, PaymentRepository payments,
                                   AnnouncementRepository announcements, StorageService storage,
                                   AnalyticsService analytics, PasswordEncoder encoder) {
        this.users = users;
        this.enrollments = enrollments;
        this.materials = materials;
        this.grades = grades;
        this.payments = payments;
        this.announcements = announcements;
        this.storage = storage;
        this.analytics = analytics;
        this.encoder = encoder;
    }

    private AppUser me(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new NotFoundException("User"));
    }

    private Course enrolledCourse(AppUser me, Long courseId) {
        return enrollments.findByStudentIdAndCourseId(me.getId(), courseId)
                .map(Enrollment::getCourse)
                .filter(Course::isPublished)
                .orElseThrow(() -> new NotFoundException("Course"));
    }

    @GetMapping
    public String home(Authentication auth, Model model) {
        AppUser me = me(auth);
        List<Enrollment> mine = enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId());
        model.addAttribute("enrollments", mine);
        model.addAttribute("summary", analytics.summarize(me));
        model.addAttribute("announcements", announcements.findForCourses(
                mine.stream().map(e -> e.getCourse().getId()).toList()).stream().limit(5).toList());
        model.addAttribute("recentGrades", grades.findByStudentIdOrderByGradedOnDesc(me.getId()).stream().limit(5).toList());
        return "student/home";
    }

    @GetMapping("/courses/{courseId}")
    public String course(@PathVariable Long courseId, Authentication auth, Model model) {
        AppUser me = me(auth);
        Course c = enrolledCourse(me, courseId);
        model.addAttribute("course", c);
        model.addAttribute("materials", materials.findByCourseIdOrderByUploadedAtDesc(courseId));
        model.addAttribute("grades", grades.findByStudentIdOrderByGradedOnDesc(me.getId()).stream()
                .filter(g -> g.getCourse().getId().equals(courseId)).toList());
        model.addAttribute("announcements", announcements.findForCourses(List.of(courseId)).stream()
                .filter(a -> a.getCourse() != null).toList());
        return "student/course";
    }

    @GetMapping("/materials/{materialId}/download")
    public ResponseEntity<?> download(@PathVariable Long materialId, Authentication auth) {
        AppUser me = me(auth);
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        enrolledCourse(me, m.getCourse().getId()); // 404 unless enrolled
        return storage.download(m);
    }

    @GetMapping("/grades")
    public String grades(Authentication auth, Model model) {
        AppUser me = me(auth);
        model.addAttribute("grades", grades.findByStudentIdOrderByGradedOnDesc(me.getId()));
        model.addAttribute("summary", analytics.summarize(me));
        return "student/grades";
    }

    @GetMapping("/payments")
    public String payments(Authentication auth, Model model) {
        AppUser me = me(auth);
        model.addAttribute("payments", payments.findByStudentIdOrderByDueDateDesc(me.getId()));
        model.addAttribute("summary", analytics.summarize(me));
        return "student/payments";
    }

    @GetMapping("/profile")
    public String profile() { return "student/profile"; }

    @PostMapping("/profile")
    public String updateProfile(Authentication auth, @RequestParam(required = false) String phone,
                                @RequestParam(required = false) String address, RedirectAttributes ra) {
        AppUser me = me(auth);
        me.setPhone(phone);
        me.setAddress(address);
        users.save(me);
        ra.addFlashAttribute("success", "Profile updated.");
        return "redirect:/student/profile";
    }

    @PostMapping("/password")
    public String changePassword(Authentication auth, @RequestParam String current, @RequestParam String next,
                                 RedirectAttributes ra) {
        AppUser me = me(auth);
        if (!encoder.matches(current, me.getPasswordHash())) {
            ra.addFlashAttribute("error", "Your current password is not correct.");
        } else if (next == null || next.length() < 6) {
            ra.addFlashAttribute("error", "The new password must be at least 6 characters.");
        } else {
            me.setPasswordHash(encoder.encode(next));
            users.save(me);
            ra.addFlashAttribute("success", "Password changed.");
        }
        return "redirect:/student/profile";
    }
}
