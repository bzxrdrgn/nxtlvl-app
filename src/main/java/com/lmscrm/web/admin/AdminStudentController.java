package com.lmscrm.web.admin;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.AnalyticsService;
import com.lmscrm.service.StudentService;
import com.lmscrm.service.StudentSummary;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/students")
public class AdminStudentController {

    private final AppUserRepository users;
    private final StudentService students;
    private final AnalyticsService analytics;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final CourseRepository courses;
    private final ContactNoteRepository notes;

    public AdminStudentController(AppUserRepository users, StudentService students, AnalyticsService analytics,
                                  EnrollmentRepository enrollments, GradeRepository grades, PaymentRepository payments,
                                  CourseRepository courses, ContactNoteRepository notes) {
        this.users = users;
        this.students = students;
        this.analytics = analytics;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.courses = courses;
        this.notes = notes;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q,
                       @RequestParam(required = false) StudentStatus status, Model model) {
        String query = q == null || q.isBlank() ? null : q.trim();
        List<StudentSummary> rows = users.search(Role.STUDENT, query, status).stream().map(analytics::summarize).toList();
        model.addAttribute("rows", rows);
        model.addAttribute("q", q);
        model.addAttribute("status", status);
        model.addAttribute("statuses", StudentStatus.values());
        return "admin/students";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        AppUser s = new AppUser();
        s.setStatus(StudentStatus.ACTIVE);
        return form(model, s);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        return form(model, students.get(id));
    }

    private String form(Model model, AppUser s) {
        model.addAttribute("student", s);
        model.addAttribute("statuses", StudentStatus.values());
        return "admin/student-form";
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("student") AppUser form, BindingResult result,
                       @RequestParam(required = false) String password, Model model, RedirectAttributes ra) {
        if (result.hasErrors()) return form(model, form);
        try {
            AppUser saved = students.save(form, password);
            ra.addFlashAttribute("success", "Saved " + saved.getFullName() + ".");
            return "redirect:/admin/students/" + saved.getId();
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return form(model, form);
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        AppUser s = students.get(id);
        List<Enrollment> enrolled = enrollments.findByStudentIdOrderByEnrolledAtDesc(id);
        model.addAttribute("s", s);
        model.addAttribute("summary", analytics.summarize(s));
        model.addAttribute("enrollments", enrolled);
        model.addAttribute("grades", grades.findByStudentIdOrderByGradedOnDesc(id));
        model.addAttribute("payments", payments.findByStudentIdOrderByDueDateDesc(id));
        model.addAttribute("notes", notes.findByStudentIdOrderByCreatedAtDesc(id));
        List<Long> enrolledIds = enrolled.stream().map(e -> e.getCourse().getId()).toList();
        model.addAttribute("availableCourses", courses.findAllByOrderByTitleAsc().stream()
                .filter(c -> !enrolledIds.contains(c.getId())).toList());
        return "admin/student-detail";
    }

    @PostMapping("/{id}/enroll")
    public String enroll(@PathVariable Long id, @RequestParam Long courseId, RedirectAttributes ra) {
        AppUser s = students.get(id);
        if (!enrollments.existsByStudentIdAndCourseId(id, courseId)) {
            Course c = courses.findById(courseId).orElseThrow();
            enrollments.save(new Enrollment(s, c));
            ra.addFlashAttribute("success", "Enrolled in " + c.getTitle() + ".");
        }
        return "redirect:/admin/students/" + id;
    }

    @PostMapping("/{id}/unenroll/{enrollmentId}")
    public String unenroll(@PathVariable Long id, @PathVariable Long enrollmentId, RedirectAttributes ra) {
        enrollments.findById(enrollmentId).filter(e -> e.getStudent().getId().equals(id)).ifPresent(enrollments::delete);
        ra.addFlashAttribute("success", "Removed from course.");
        return "redirect:/admin/students/" + id;
    }

    @PostMapping("/{id}/notes")
    public String addNote(@PathVariable Long id, @RequestParam String channel, @RequestParam String text,
                          Authentication auth, RedirectAttributes ra) {
        if (text != null && !text.isBlank()) {
            ContactNote n = new ContactNote();
            n.setStudent(students.get(id));
            n.setChannel(channel);
            n.setText(text.trim());
            n.setAuthor(auth.getName());
            notes.save(n);
            ra.addFlashAttribute("success", "Note added.");
        }
        return "redirect:/admin/students/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        students.delete(id);
        ra.addFlashAttribute("success", "Student and their records were deleted.");
        return "redirect:/admin/students";
    }

    @GetMapping(value = "/export.csv")
    public ResponseEntity<String> exportCsv() {
        StringBuilder sb = new StringBuilder("Name,Email,Phone,Status,Courses,Average %,Paid,Outstanding,Overdue payments,Joined\n");
        for (StudentSummary r : analytics.allStudentSummaries()) {
            AppUser s = r.student();
            sb.append(csv(s.getFullName())).append(',').append(csv(s.getEmail())).append(',')
              .append(csv(s.getPhone())).append(',').append(s.getStatus()).append(',')
              .append(r.courses()).append(',').append(r.averagePercent() == null ? "" : r.averagePercent()).append(',')
              .append(r.paid()).append(',').append(r.outstanding()).append(',').append(r.overduePayments()).append(',')
              .append(s.getCreatedAt().toLocalDate()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"students.csv\"")
                .contentType(new MediaType("text", "csv"))
                .body(sb.toString());
    }

    private static String csv(String v) {
        if (v == null) return "";
        String s = v;
        // Guard against spreadsheet formula injection.
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
