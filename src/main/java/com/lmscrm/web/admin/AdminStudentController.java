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
    private final com.lmscrm.repository.LeadRepository leads;
    private final com.lmscrm.service.LmsService lms;

    public AdminStudentController(AppUserRepository users, StudentService students, AnalyticsService analytics,
                                  EnrollmentRepository enrollments, GradeRepository grades, PaymentRepository payments,
                                  CourseRepository courses, ContactNoteRepository notes,
                                  com.lmscrm.repository.LeadRepository leads, com.lmscrm.service.LmsService lms) {
        this.leads = leads;
        this.lms = lms;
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

    /** fromLead pre-fills the form from a sales lead who signed up. */
    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Long fromLead, Model model) {
        AppUser s = new AppUser();
        s.setStatus(StudentStatus.ACTIVE);
        if (fromLead != null) leads.findById(fromLead).ifPresent(l -> {
            s.setFullName(l.getFullName());
            s.setEmail(l.getEmail());
            s.setPhone(l.getPhone());
            s.setNotes(l.getNotes());
            model.addAttribute("leadId", l.getId());
            model.addAttribute("leadCourseId", l.getCourse() == null ? null : l.getCourse().getId());
        });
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
                       @RequestParam(required = false) String password, @RequestParam(required = false) Long leadId,
                       Model model, RedirectAttributes ra) {
        model.addAttribute("leadId", leadId);
        if (result.hasErrors()) return form(model, form);
        try {
            AppUser saved = students.save(form, password);
            if (leadId != null) leads.findById(leadId).ifPresent(l -> {
                l.setStudent(saved);
                l.setStage(com.lmscrm.domain.LeadStage.SIGNED);
                leads.save(l);
                if (l.getCourse() != null && !enrollments.existsByStudentIdAndCourseId(saved.getId(), l.getCourse().getId()))
                    enrollments.save(new Enrollment(saved, l.getCourse()));
            });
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
        List<Payment> pays = payments.findByStudentIdOrderByDueDateDesc(id);
        StudentSummary sum = analytics.summarize(s);
        model.addAttribute("paymentsDue", pays.stream().filter(p -> p.getBalanceDue().signum() > 0).toList());
        model.addAttribute("paymentsDone", pays.stream().filter(p -> p.getBalanceDue().signum() == 0).toList());
        java.math.BigDecimal refunds = pays.stream().map(Payment::getRefundTotal).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        model.addAttribute("refunds", refunds);
        model.addAttribute("tabs", List.of(
                new com.lmscrm.service.Charts.Tab("profile", "Profile", s.getStatus() == null ? "–" : s.getStatus().getLabel(),
                        s.getStatus() == null ? "gray" : s.getStatus().getColor()),
                new com.lmscrm.service.Charts.Tab("finances", "Finances",
                        com.lmscrm.service.Charts.Money.format(sum.outstanding()) + " due", sum.outstanding().signum() > 0 ? "red" : "green"),
                new com.lmscrm.service.Charts.Tab("study", "Study", sum.averageLabel() + " average", sum.averageColor()),
                new com.lmscrm.service.Charts.Tab("notes", "Contact log", notes.findByStudentIdOrderByCreatedAtDesc(id).size() + " notes", "gray")));
        model.addAttribute("notes", notes.findByStudentIdOrderByCreatedAtDesc(id));
        java.util.Set<Long> courseIds = new java.util.HashSet<>(enrolled.stream().map(e -> e.getCourse().getId()).toList());
        model.addAttribute("assignments", lms.assignmentsFor(s, courseIds));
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
              .append(csv(s.getPhone())).append(',').append(s.getStatus() == null ? "" : s.getStatus().getLabel()).append(',')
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
