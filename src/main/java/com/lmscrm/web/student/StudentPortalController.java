package com.lmscrm.web.student;

import com.lmscrm.web.Crumbs;
import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * The student side: learning only (courses, videos, files, assignments, grades). No CRM data.
 * Every query is scoped to the signed-in student and the courses they are enrolled in.
 */
@Controller
@RequestMapping("/student")
public class StudentPortalController {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final MaterialRepository materials;
    private final GradeRepository grades;
    private final AnnouncementRepository announcements;
    private final SubmissionRepository submissions;
    private final StorageService storage;
    private final AnalyticsService analytics;
    private final LmsService lms;
    private final FileUploads uploads;
    private final PasswordEncoder encoder;
    private final LessonService lessons;

    public StudentPortalController(AppUserRepository users, EnrollmentRepository enrollments, MaterialRepository materials,
                                   GradeRepository grades, AnnouncementRepository announcements,
                                   SubmissionRepository submissions, StorageService storage, AnalyticsService analytics,
                                   LmsService lms, FileUploads uploads, PasswordEncoder encoder, LessonService lessons) {
        this.lessons = lessons;
        this.users = users;
        this.enrollments = enrollments;
        this.materials = materials;
        this.grades = grades;
        this.announcements = announcements;
        this.submissions = submissions;
        this.storage = storage;
        this.analytics = analytics;
        this.lms = lms;
        this.uploads = uploads;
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

    private ContentItem enrolledItem(AppUser me, Long itemId) {
        ContentItem it = lms.item(itemId);
        enrolledCourse(me, it.getSection().getCourse().getId()); // 404 unless enrolled
        return it;
    }

    private List<Long> myCourseIds(AppUser me) {
        return enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                .map(e -> e.getCourse().getId()).toList();
    }

    /** Dashboard: the key information at a glance. */
    @GetMapping
    public String home(Authentication auth, Model model) {
        AppUser me = me(auth);
        List<Course> myCourses = enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                .map(Enrollment::getCourse).filter(Course::isPublished).toList();
        List<Long> ids = myCourses.stream().map(Course::getId).toList();
        List<LmsService.AssignmentRow> all = lms.assignmentsFor(me, ids);
        List<LmsService.AssignmentRow> todo = all.stream().filter(a -> a.grade() == null && a.submission() == null).toList();
        List<Grade> myGrades = grades.findByStudentIdOrderByGradedOnDesc(me.getId());
        StudentSummary summary = analytics.summarize(me);

        List<Charts.Figure> figs = new java.util.ArrayList<>();
        String C = "Courses", A = "Assignments", G = "Grades";
        figs.add(Charts.Figure.of(C, "My courses", String.valueOf(ids.size()), "blue", "/student/courses"));
        long missing = todo.stream().filter(a -> a.item().isPastDue()).count();
        figs.add(Charts.Figure.of(A, "To do", String.valueOf(todo.size() - missing), "gray", "/student/assignments"));
        figs.add(Charts.Figure.of(A, "Missing (past the due date)", String.valueOf(missing), "red", "/student/assignments"));
        figs.add(Charts.Figure.of(A, "Handed in, waiting for a grade", String.valueOf(all.stream().filter(a -> a.grade() == null && a.submission() != null).count()), "green", "/student/assignments"));
        figs.add(Charts.Figure.of(A, "Graded", String.valueOf(all.stream().filter(a -> a.grade() != null).count()), "blue", "/student/assignments"));
        figs.add(Charts.Figure.of(G, "Average grade", summary.averageLabel(), summary.averageColor(), "/student/grades"));
        for (GradeBand band : GradeBand.values())
            figs.add(Charts.Figure.of(G, band.getLabel() + " grades", String.valueOf(myGrades.stream().filter(g -> g.getBand() == band).count()), band.getColor(), "/student/grades"));

        model.addAttribute("figures", figs);
        model.addAttribute("figureGroups", Charts.groupsOf(figs));
        model.addAttribute("myCourses", myCourses);
        model.addAttribute("todoCount", todo.size());
        model.addAttribute("averageLabel", summary.averageLabel());
        model.addAttribute("averageColor", summary.averageColor());
        model.addAttribute("todo", todo.stream().limit(6).toList());
        model.addAttribute("announcements", announcements.findForCourses(ids).stream().limit(5).toList());
        model.addAttribute("recentGrades", myGrades.stream().limit(5).toList());
        return "student/home";
    }

    /** The course outline without assignments: those live on the Assignments page. */
    private List<LmsService.SectionView> courseContent(Long courseId) {
        return lms.outline(courseId).stream()
                .map(s -> new LmsService.SectionView(s.section(), s.items().stream().filter(i -> !i.isAssignment()).toList()))
                .toList();
    }

    /** One card per enrolled course, with what the course contains. */
    public record CourseCard(Enrollment enrollment, List<LmsService.SectionView> outline) {
        public long count(ContentType t) {
            return outline.stream().flatMap(s -> s.items().stream()).filter(i -> i.getType() == t).count();
        }
    }

    @GetMapping("/courses")
    public String courses(Authentication auth, Model model) {
        AppUser me = me(auth);
        model.addAttribute("cards", enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                .filter(e -> e.getCourse().isPublished())
                .map(e -> new CourseCard(e, courseContent(e.getCourse().getId()))).toList());
        return "student/courses";
    }

    @GetMapping("/courses/{courseId}")
    public String course(@PathVariable Long courseId, Authentication auth, Model model) {
        AppUser me = me(auth);
        Course c = enrolledCourse(me, courseId);
        model.addAttribute("course", c);
        model.addAttribute("outline", courseContent(courseId));
        model.addAttribute("looseMaterials", materials.findLooseByCourseId(courseId));
        model.addAttribute("announcements", announcements.findForCourses(List.of(courseId)).stream()
                .filter(a -> a.getCourse() != null).toList());
        java.time.LocalDate today = java.time.LocalDate.now();
        model.addAttribute("upcomingLessons", lessons.lessonsOf(c).stream().filter(l -> !l.getDate().isBefore(today)).limit(6).toList());
        List<Attendance> marks = lessons.marksOf(me, c);
        model.addAttribute("myAttendance", marks);
        model.addAttribute("attendanceSummary", LessonService.summarize(marks));
        return "student/course";
    }

    /** One section of a course on its own page, with links to the sections before and after it. */
    @GetMapping("/sections/{sectionId}")
    public String section(@PathVariable Long sectionId, Authentication auth, Model model) {
        AppUser me = me(auth);
        CourseSection s = lms.section(sectionId);
        Course c = enrolledCourse(me, s.getCourse().getId()); // 404 unless enrolled
        LmsService.SectionPage sp = lms.sectionPage(courseContent(c.getId()), sectionId);
        model.addAttribute("course", c);
        model.addAttribute("sp", sp);
        model.addAttribute("sv", sp.view());
        model.addAttribute("crumbs", Crumbs.course("/student", c));
        return "student/section";
    }

    @GetMapping("/items/{itemId}")
    public String item(@PathVariable Long itemId, Authentication auth, Model model) {
        AppUser me = me(auth);
        ContentItem it = enrolledItem(me, itemId);
        model.addAttribute("crumbs", it.isAssignment()
                ? List.of(Crumbs.home("/student"), new Crumbs.Crumb("Assignments", "/student/assignments"))
                : Crumbs.section("/student", it.getSection()));
        model.addAttribute("item", it);
        model.addAttribute("course", it.getSection().getCourse());
        model.addAttribute("directUpload", storage.directUpload());
        model.addAttribute("submission", submissions.findByItemIdAndStudentId(itemId, me.getId()).orElse(null));
        model.addAttribute("grade", grades.findByItemId(itemId).stream()
                .filter(g -> g.getStudent().getId().equals(me.getId())).findFirst().orElse(null));
        return "student/item";
    }

    @PostMapping("/items/{itemId}/submit")
    public String submit(@PathVariable Long itemId, Authentication auth,
                         @RequestParam(required = false) String answer,
                         @RequestParam(required = false) MultipartFile file,
                         @RequestParam(required = false) String storedName, @RequestParam(required = false) String fileName,
                         @RequestParam(required = false) String contentType, RedirectAttributes ra) {
        AppUser me = me(auth);
        ContentItem it = enrolledItem(me, itemId);
        try {
            lms.submit(me, it, answer, uploads.accept(file, storedName, fileName, contentType));
            ra.addFlashAttribute("success", "Handed in. Your teacher will grade it soon.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/student/items/" + itemId;
    }

    @GetMapping("/materials/{materialId}/download")
    public ResponseEntity<?> download(@PathVariable Long materialId, Authentication auth) {
        AppUser me = me(auth);
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        enrolledCourse(me, m.getCourse().getId()); // 404 unless enrolled
        return storage.download(m);
    }

    @GetMapping("/submissions/{id}/file")
    public ResponseEntity<?> mySubmissionFile(@PathVariable Long id, Authentication auth) {
        AppUser me = me(auth);
        Submission s = submissions.findById(id)
                .filter(x -> x.getStudent().getId().equals(me.getId()) && x.hasFile())
                .orElseThrow(() -> new NotFoundException("File"));
        return storage.download(s);
    }

    @GetMapping("/assignments")
    public String assignments(Authentication auth, Model model) {
        AppUser me = me(auth);
        model.addAttribute("rows", lms.assignmentsFor(me, myCourseIds(me)));
        return "student/assignments";
    }

    @GetMapping("/grades")
    public String grades(Authentication auth, Model model) {
        AppUser me = me(auth);
        model.addAttribute("grades", grades.findByStudentIdOrderByGradedOnDesc(me.getId()));
        model.addAttribute("summary", analytics.summarize(me));
        return "student/grades";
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
