package com.lmscrm.web.admin;

import com.lmscrm.domain.Course;
import com.lmscrm.repository.AnnouncementRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.SubmissionRepository;
import com.lmscrm.service.AnalyticsService;
import com.lmscrm.service.Charts.Money;
import com.lmscrm.service.Charts.Tab;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
public class AdminDashboardController {

    private final AnalyticsService analytics;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final SubmissionRepository submissions;
    private final AnnouncementRepository announcements;

    public AdminDashboardController(AnalyticsService analytics, CourseRepository courses, EnrollmentRepository enrollments,
                                    SubmissionRepository submissions, AnnouncementRepository announcements) {
        this.analytics = analytics;
        this.courses = courses;
        this.enrollments = enrollments;
        this.submissions = submissions;
        this.announcements = announcements;
    }

    public record CourseRow(Course course, long enrolled) {}

    /** CRM dashboard: a ribbon with one tab per CRM page. */
    @GetMapping
    public String dashboard(Model model) {
        AnalyticsService.Dashboard d = analytics.dashboard();
        model.addAttribute("d", d);
        model.addAttribute("tabs", List.of(
                new Tab("students", "Students", d.activeStudents() + " active", "green"),
                new Tab("leads", "Sales leads", d.openLeads() + " open", d.openLeads() > 0 ? "yellow" : "gray"),
                new Tab("payments", "Payments", Money.format(d.studentsOwe()) + " owed", d.studentsOwe().signum() > 0 ? "red" : "green"),
                new Tab("expenses", "Expenses & teacher pay", Money.format(d.teachersDue()) + " due", d.teachersDue().signum() > 0 ? "red" : "green"),
                new Tab("finance", "Finance", Money.format(d.profitThisMonth()) + " profit", d.profitThisMonth().signum() >= 0 ? "green" : "red")));
        return "admin/dashboard";
    }

    /** LMS dashboard: a ribbon with one tab per LMS page. */
    @GetMapping("/lms")
    public String lms(Model model) {
        AnalyticsService.Dashboard d = analytics.dashboard();
        List<Course> all = courses.findAll();
        List<com.lmscrm.domain.Announcement> news = announcements.findAllByOrderByPostedAtDesc();
        model.addAttribute("d", d);
        model.addAttribute("courseRows", all.stream().map(c -> new CourseRow(c, enrollments.countByCourseId(c.getId()))).toList());
        model.addAttribute("pending", submissions.findByGradeIsNullOrderBySubmittedAtAsc().stream().limit(6).toList());
        model.addAttribute("announcements", news.stream().limit(3).toList());
        model.addAttribute("tabs", List.of(
                new Tab("courses", "Courses", all.size() + (all.size() == 1 ? " course" : " courses"), "gray"),
                new Tab("grade", "To grade", d.toGrade() + " hand-ins", d.toGrade() > 0 ? "blue" : "green"),
                new Tab("grades", "Grades", d.averageGradeLabel() + " average", d.averageGradeColor()),
                new Tab("news", "Announcements", news.size() + " posted", "gray")));
        return "admin/dashboard-lms";
    }

    @GetMapping("/performance")
    public String performance() { return "redirect:/admin/analytics/performance"; }

    @PostMapping("/payments/flag-overdue")
    public String flagOverdue(RedirectAttributes ra) {
        int n = analytics.markOverduePayments();
        ra.addFlashAttribute("success", n + " payment(s) marked overdue.");
        return "redirect:/admin/payments";
    }
}
