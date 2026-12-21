package com.lmscrm.web;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.*;
import java.util.function.Predicate;

/** The search box in the side menu: finds pages, people, courses and records. Students only see their own things. */
@Controller
public class SearchController {

    public record Hit(String title, String detail, String link) {}
    public record Group(String name, List<Hit> hits) {}

    private record Page(String title, String link, String keywords) {}

    private static final List<Page> ADMIN_PAGES = List.of(
            new Page("CRM dashboard", "/admin", "home overview crm"),
            new Page("Students", "/admin/students", "clients students list add student"),
            new Page("Teachers", "/admin/teachers", "teachers staff tutors pay"),
            new Page("Sales leads", "/admin/leads", "sales leads pipeline board prospects"),
            new Page("Finances", "/admin/finances", "finances money income revenue expenses assets liabilities equity ifrs accounting balance"),
            new Page("Student payments", "/admin/payments", "payments tuition invoices due received refunds"),
            new Page("Expenses & teacher pay", "/admin/expenses", "expenses bills costs teacher pay rent marketing"),
            new Page("Finance analytics", "/admin/analytics/finance", "finance analytics charts cash flow profit trend"),
            new Page("LMS dashboard", "/admin/lms", "lms learning dashboard"),
            new Page("Courses", "/admin/courses", "courses classes content sections videos"),
            new Page("Calendar", "/admin/calendar", "calendar schedule lessons timetable deadlines exams"),
            new Page("To grade", "/admin/submissions", "grade hand-ins submissions homework queue"),
            new Page("Gradebook", "/admin/grades", "grades gradebook scores marks"),
            new Page("Performance analytics", "/admin/analytics/performance", "performance analytics median average grades"),
            new Page("Announcements", "/admin/announcements", "announcements news messages"),
            new Page("Account", "/admin/account", "account password email settings"));

    private static final List<Page> STUDENT_PAGES = List.of(
            new Page("Dashboard", "/student", "home overview dashboard"),
            new Page("My courses", "/student/courses", "courses classes"),
            new Page("Course catalog", "/student/catalog", "buy courses pay payment finik qr catalog shop"),
            new Page("Calendar", "/student/calendar", "calendar schedule lessons timetable deadlines exams"),
            new Page("Assignments", "/student/assignments", "assignments homework hand-in to do"),
            new Page("My grades", "/student/grades", "grades scores marks"),
            new Page("Profile", "/student/profile", "profile account password settings"));

    private static final List<Page> TEACHER_PAGES = List.of(
            new Page("Dashboard", "/teacher", "home overview dashboard"),
            new Page("My courses", "/teacher/courses", "courses classes content sections videos"),
            new Page("Calendar", "/teacher/calendar", "calendar schedule lessons timetable deadlines exams attendance"),
            new Page("To grade", "/teacher/submissions", "grade hand-ins submissions homework queue"),
            new Page("Profile", "/teacher/profile", "profile account password settings"));

    private final com.lmscrm.service.CourseAccess access;
    private final AppUserRepository users;
    private final TeacherRepository teachers;
    private final CourseRepository courses;
    private final LeadRepository leads;
    private final PaymentRepository payments;
    private final ExpenseRepository expenses;
    private final AnnouncementRepository announcements;
    private final ContentItemRepository items;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;

    public SearchController(AppUserRepository users, TeacherRepository teachers, CourseRepository courses,
                            LeadRepository leads, PaymentRepository payments, ExpenseRepository expenses,
                            AnnouncementRepository announcements, ContentItemRepository items,
                            EnrollmentRepository enrollments, GradeRepository grades,
                            com.lmscrm.service.CourseAccess access) {
        this.access = access;
        this.users = users;
        this.teachers = teachers;
        this.courses = courses;
        this.leads = leads;
        this.payments = payments;
        this.expenses = expenses;
        this.announcements = announcements;
        this.items = items;
        this.enrollments = enrollments;
        this.grades = grades;
    }

    private static final int MAX = 8;

    /** True when every word of the query appears in one of the texts. */
    private static Predicate<String[]> matcher(String q) {
        String[] words = q.toLowerCase(Locale.ROOT).trim().split("\\s+");
        return texts -> {
            String all = String.join(" ", Arrays.stream(texts).filter(Objects::nonNull).toList()).toLowerCase(Locale.ROOT);
            return Arrays.stream(words).allMatch(all::contains);
        };
    }

    private static void add(List<Group> out, String name, List<Hit> hits) {
        if (!hits.isEmpty()) out.add(new Group(name, hits.stream().limit(MAX).toList()));
    }

    private static String nz(String s) { return s == null ? "" : s; }

    @GetMapping("/admin/search")
    public String admin(@RequestParam(required = false) String q, Model model) {
        List<Group> out = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            var m = matcher(q);
            add(out, "Pages", ADMIN_PAGES.stream().filter(p -> m.test(new String[]{p.title(), p.keywords()}))
                    .map(p -> new Hit(p.title(), null, p.link())).toList());
            add(out, "Students", users.findByRoleOrderByFullNameAsc(Role.STUDENT).stream()
                    .filter(u -> m.test(new String[]{u.getFullName(), u.getEmail(), u.getPhone(), u.getNotes()}))
                    .map(u -> new Hit(u.getFullName(), u.getEmail(), "/admin/students/" + u.getId())).toList());
            add(out, "Teachers", teachers.findAllByOrderByFullNameAsc().stream()
                    .filter(t -> m.test(new String[]{t.getFullName(), t.getEmail(), t.getPhone(), t.getSubjects()}))
                    .map(t -> new Hit(t.getFullName(), t.getSubjects(), "/admin/teachers/" + t.getId())).toList());
            add(out, "Courses", courses.findAllByOrderByTitleAsc().stream()
                    .filter(c -> m.test(new String[]{c.getTitle(), c.getDescription()}))
                    .map(c -> new Hit(c.getTitle(), c.getTeacher() == null ? null : "Teacher: " + c.getTeacher().getFullName(), "/admin/courses/" + c.getId())).toList());
            add(out, "Course content", items.findAll().stream()
                    .filter(i -> m.test(new String[]{i.getTitle(), i.getBody()}))
                    .map(i -> new Hit(i.getTitle(), i.getType().getLabel() + " · " + i.getSection().getCourse().getTitle(), "/admin/items/" + i.getId())).toList());
            add(out, "Sales leads", leads.findAllByOrderByStageChangedAtDesc().stream()
                    .filter(l -> m.test(new String[]{l.getFullName(), l.getEmail(), l.getPhone(), l.getSource(), l.getNotes()}))
                    .map(l -> new Hit(l.getFullName(), l.getStage().getLabel(), "/admin/leads/" + l.getId() + "/edit")).toList());
            add(out, "Student payments", payments.findAllByOrderByDueDateDesc().stream()
                    .filter(p -> m.test(new String[]{p.getStudent().getFullName(), p.getCourse() == null ? null : p.getCourse().getTitle(), p.getReference(), p.getNote()}))
                    .map(p -> new Hit(p.getStudent().getFullName() + " · " + (p.getCourse() == null ? "General" : p.getCourse().getTitle()),
                            p.getAmount() + " " + p.getCurrency() + " · " + p.getDisplayStatus().getLabel(), "/admin/payments/" + p.getId() + "/edit")).toList());
            add(out, "Expenses & teacher pay", expenses.findAllByOrderByDueDateDescIdDesc().stream()
                    .filter(e -> m.test(new String[]{e.getPayee(), e.getDescription(), e.getCategory().getLabel(), e.getTeacher() == null ? null : e.getTeacher().getFullName()}))
                    .map(e -> new Hit(nz(e.getPayee()) + (e.getDescription() == null ? "" : " · " + e.getDescription()),
                            e.getAmount() + " " + e.getCurrency() + " · " + e.getStatusLabel(), "/admin/expenses/" + e.getId() + "/edit")).toList());
            add(out, "Announcements", announcements.findAllByOrderByPostedAtDesc().stream()
                    .filter(a -> m.test(new String[]{a.getTitle(), a.getBody()}))
                    .map(a -> new Hit(a.getTitle(), a.getCourse() == null ? "Everyone" : a.getCourse().getTitle(), "/admin/announcements")).toList());
        }
        return results(model, q, out, "admin");
    }

    @GetMapping("/student/search")
    public String student(@RequestParam(required = false) String q, Authentication auth, Model model) {
        List<Group> out = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            var m = matcher(q);
            AppUser me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
            List<Course> mine = enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                    .map(Enrollment::getCourse).filter(Course::isPublished).toList();
            List<Long> ids = mine.stream().map(Course::getId).toList();
            add(out, "Pages", STUDENT_PAGES.stream().filter(p -> m.test(new String[]{p.title(), p.keywords()}))
                    .map(p -> new Hit(p.title(), null, p.link())).toList());
            add(out, "My courses", mine.stream().filter(c -> m.test(new String[]{c.getTitle(), c.getDescription()}))
                    .map(c -> new Hit(c.getTitle(), null, "/student/courses/" + c.getId())).toList());
            List<Hit> content = new ArrayList<>();
            for (Long id : ids)
                for (ContentItem i : items.findBySectionCourseIdOrderBySectionPositionAscPositionAscIdAsc(id))
                    if (m.test(new String[]{i.getTitle(), i.getBody()}))
                        content.add(new Hit(i.getTitle(), i.getType().getLabel() + " · " + i.getSection().getCourse().getTitle(),
                                i.isAssignment() ? "/student/items/" + i.getId()
                                        : "/student/sections/" + i.getSection().getId() + "#item-" + i.getId()));
            add(out, "Course content", content);
            add(out, "My grades", grades.findByStudentIdOrderByGradedOnDesc(me.getId()).stream()
                    .filter(g -> m.test(new String[]{g.getAssessment(), g.getCourse().getTitle()}))
                    .map(g -> new Hit(g.getAssessment(), g.getCourse().getTitle() + " · " + g.getPercent() + "%", "/student/grades")).toList());
            add(out, "Announcements", (ids.isEmpty() ? List.<Announcement>of() : announcements.findForCourses(ids)).stream()
                    .filter(a -> m.test(new String[]{a.getTitle(), a.getBody()}))
                    .map(a -> new Hit(a.getTitle(), a.getCourse() == null ? "Everyone" : a.getCourse().getTitle(), "/student#announcements")).toList());
        }
        return results(model, q, out, "student");
    }

    @GetMapping("/teacher/search")
    public String teacher(@RequestParam(required = false) String q, Model model) {
        List<Group> out = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            var m = matcher(q);
            List<Course> mine = access.myCourses();
            add(out, "Pages", TEACHER_PAGES.stream().filter(p -> m.test(new String[]{p.title(), p.keywords()}))
                    .map(p -> new Hit(p.title(), null, p.link())).toList());
            add(out, "My courses", mine.stream().filter(c -> m.test(new String[]{c.getTitle(), c.getDescription()}))
                    .map(c -> new Hit(c.getTitle(), null, "/teacher/courses/" + c.getId())).toList());
            List<Hit> content = new ArrayList<>();
            Map<Long, Hit> students = new LinkedHashMap<>();
            for (Course c : mine) {
                for (ContentItem i : items.findBySectionCourseIdOrderBySectionPositionAscPositionAscIdAsc(c.getId()))
                    if (m.test(new String[]{i.getTitle(), i.getBody()}))
                        content.add(new Hit(i.getTitle(), i.getType().getLabel() + " · " + c.getTitle(),
                                i.isAssignment() ? "/teacher/items/" + i.getId()
                                        : "/teacher/sections/" + i.getSection().getId() + "#item-" + i.getId()));
                for (Enrollment e : enrollments.findByCourseIdOrderByStudentFullNameAsc(c.getId()))
                    if (m.test(new String[]{e.getStudent().getFullName(), e.getStudent().getEmail()}))
                        students.putIfAbsent(e.getStudent().getId(),
                                new Hit(e.getStudent().getFullName(), c.getTitle(), "/teacher/courses/" + c.getId()));
            }
            add(out, "Course content", content);
            add(out, "My students", new ArrayList<>(students.values()));
        }
        return results(model, q, out, "teacher");
    }

    private String results(Model model, String q, List<Group> groups, String side) {
        model.addAttribute("q", q);
        model.addAttribute("groups", groups);
        model.addAttribute("side", side);
        return "search";
    }
}
