package com.lmscrm.web.teacher;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.*;
import com.lmscrm.service.Charts.Tab;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

/**
 * The teacher side: a dashboard, the courses they teach (the same course builder admins use, limited to their own
 * courses), grading and their profile. Section, content and grading actions live in AdminLmsController, which serves
 * both /admin and /teacher.
 */
@Controller
@RequestMapping("/teacher")
public class TeacherPortalController {

    /** One course on the teacher's list. */
    public record CourseRow(Course course, long students, int sections, long toGrade) {}

    /** One student the teacher teaches, with the teacher's courses they are in. */
    public record StudentRow(AppUser student, List<Course> courses) {}

    private final CourseAccess access;
    private final CourseService courseService;
    private final LmsService lms;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final AnnouncementRepository announcements;
    private final CourseSectionRepository sections;
    private final SubmissionRepository submissions;
    private final StorageService storage;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final CourseRepository courseRepo;
    private final CourseKeys keys;

    public TeacherPortalController(CourseRepository courseRepo, CourseKeys keys, CourseAccess access, CourseService courseService, LmsService lms,
                                   MaterialRepository materials, EnrollmentRepository enrollments,
                                   AnnouncementRepository announcements, CourseSectionRepository sections,
                                   SubmissionRepository submissions, StorageService storage,
                                   AppUserRepository users, PasswordEncoder encoder) {
        this.courseRepo = courseRepo;
        this.keys = keys;
        this.access = access;
        this.courseService = courseService;
        this.lms = lms;
        this.materials = materials;
        this.enrollments = enrollments;
        this.announcements = announcements;
        this.sections = sections;
        this.submissions = submissions;
        this.storage = storage;
        this.users = users;
        this.encoder = encoder;
    }

    private List<CourseRow> rows(List<Course> mine, List<Submission> pending) {
        List<CourseRow> out = new ArrayList<>();
        for (Course c : mine)
            out.add(new CourseRow(c, enrollments.countByCourseId(c.getId()),
                    sections.findByCourseIdOrderByPositionAscIdAsc(c.getId()).size(),
                    pending.stream().filter(s -> s.getItem().getSection().getCourse().getId().equals(c.getId())).count()));
        return out;
    }

    private List<Submission> pending(List<Course> mine) {
        Set<Long> ids = new HashSet<>(mine.stream().map(Course::getId).toList());
        return submissions.findByGradeIsNullOrderBySubmittedAtAsc().stream()
                .filter(s -> ids.contains(s.getItem().getSection().getCourse().getId())).toList();
    }

    @GetMapping
    public String home(Model model) {
        List<Course> mine = access.myCourses();
        List<Submission> pending = pending(mine);
        Map<Long, StudentRow> students = new LinkedHashMap<>();
        for (Course c : mine)
            for (Enrollment e : enrollments.findByCourseIdOrderByStudentFullNameAsc(c.getId()))
                students.computeIfAbsent(e.getStudent().getId(), k -> new StudentRow(e.getStudent(), new ArrayList<>()))
                        .courses().add(c);
        List<StudentRow> studentRows = students.values().stream()
                .sorted(Comparator.comparing(r -> r.student().getFullName().toLowerCase(Locale.ROOT))).toList();
        model.addAttribute("courses", rows(mine, pending));
        model.addAttribute("pending", pending);
        model.addAttribute("students", studentRows);
        model.addAttribute("tabs", List.of(
                new Tab("courses", "My courses", mine.size() + (mine.size() == 1 ? " course" : " courses"), "blue"),
                new Tab("grade", "To grade", pending.size() + " waiting", pending.isEmpty() ? "green" : "yellow"),
                new Tab("students", "Students", studentRows.size() + (studentRows.size() == 1 ? " student" : " students"), "gray")));
        return "teacher/home";
    }

    @GetMapping("/courses")
    public String courses(Model model) {
        List<Course> mine = access.myCourses();
        model.addAttribute("rows", rows(mine, pending(mine)));
        Set<Long> ids = new HashSet<>(mine.stream().map(Course::getId).toList());
        model.addAttribute("lockable", courseRepo.findAllByOrderByTitleAsc().stream()
                .filter(c -> c.isLocked() && !ids.contains(c.getId())).toList());
        return "teacher/courses";
    }

    /** Unlocks an existing course with its course key. */
    @PostMapping("/courses/unlock")
    public String unlock(@RequestParam Long courseId, @RequestParam String key, RedirectAttributes ra) {
        Course c = courseService.get(courseId);
        if (keys.unlock(c, access.currentTeacher(), key)) {
            ra.addFlashAttribute("success", "Unlocked. You can now edit " + c.getTitle() + ".");
            return "redirect:/teacher/courses/" + c.getId();
        }
        ra.addFlashAttribute("error", "That course key is not correct.");
        return "redirect:/teacher/courses";
    }

    @GetMapping("/courses/new")
    public String createForm(Model model) {
        model.addAttribute("course", new Course());
        return "teacher/course-form";
    }

    @GetMapping("/courses/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("course", access.check(courseService.get(id)));
        return "teacher/course-form";
    }

    /**
     * Creates a course (the teacher who creates it becomes its teacher) or saves one they can edit. Price and
     * the assigned teacher stay with admins, because they drive payments and teacher pay.
     */
    @PostMapping("/courses/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam String title,
                       @RequestParam(required = false) String description, @RequestParam(required = false) boolean published,
                       @RequestParam(required = false) String courseKey, @RequestParam(required = false) boolean removeKey,
                       Model model, RedirectAttributes ra) {
        Course c = id == null ? new Course() : access.check(courseService.get(id));
        String keyError = CourseKeys.validate(courseKey);
        if (title == null || title.isBlank() || keyError != null) {
            Course shown = new Course();
            shown.setId(id);
            shown.setTitle(title);
            shown.setDescription(description);
            shown.setPublished(published);
            shown.setAccessKeyHash(c.getAccessKeyHash());
            model.addAttribute("course", shown);
            model.addAttribute("error", keyError != null ? keyError : "Please enter a title.");
            model.addAttribute("keyError", keyError);
            return "teacher/course-form";
        }
        c.setTitle(title.trim());
        c.setDescription(description);
        c.setPublished(published);
        keys.apply(c, courseKey, removeKey);
        if (id == null) c.setTeacher(access.currentTeacher());
        c = courseRepo.save(c);
        ra.addFlashAttribute("success", id == null ? "Course created. Add sections and content below." : "Course saved.");
        return "redirect:/teacher/courses/" + c.getId();
    }

    /** The course builder, limited to the teacher's own course. */
    @GetMapping("/courses/{id}")
    public String course(@PathVariable Long id, Model model) {
        Course course = access.check(courseService.get(id));
        model.addAttribute("course", course);
        model.addAttribute("directUpload", storage.directUpload());
        model.addAttribute("outline", lms.outline(id));
        model.addAttribute("contentTypes", ContentType.values());
        model.addAttribute("looseMaterials", materials.findLooseByCourseId(id));
        model.addAttribute("enrollments", enrollments.findByCourseIdOrderByStudentFullNameAsc(id));
        model.addAttribute("announcements", announcements.findAllByOrderByPostedAtDesc().stream()
                .filter(a -> a.getCourse() != null && a.getCourse().getId().equals(id)).toList());
        return "admin/course-detail";
    }

    @GetMapping("/courses/materials/{materialId}/download")
    public ResponseEntity<?> download(@PathVariable Long materialId) {
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        access.check(m.getCourse());
        return storage.download(m);
    }

    @PostMapping("/courses/{id}/materials/{materialId}/delete")
    public String deleteMaterial(@PathVariable Long id, @PathVariable Long materialId, RedirectAttributes ra) {
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        access.check(m.getCourse());
        courseService.deleteMaterial(materialId);
        ra.addFlashAttribute("success", "File deleted.");
        return "redirect:/teacher/courses/" + id;
    }

    @PostMapping("/courses/{id}/announcements")
    public String announce(@PathVariable Long id, @RequestParam String title, @RequestParam(required = false) String body,
                           RedirectAttributes ra) {
        Course course = access.check(courseService.get(id));
        if (title != null && !title.isBlank()) {
            Announcement a = new Announcement();
            a.setCourse(course);
            a.setTitle(title.trim());
            a.setBody(body);
            announcements.save(a);
            ra.addFlashAttribute("success", "Announcement posted.");
        }
        return "redirect:/teacher/courses/" + id;
    }

    @GetMapping("/profile")
    public String profile(Model model) {
        model.addAttribute("teacher", access.currentTeacher());
        model.addAttribute("courses", access.myCourses());
        return "teacher/profile";
    }

    @PostMapping("/password")
    public String changePassword(Authentication auth, @RequestParam String current, @RequestParam String next,
                                 RedirectAttributes ra) {
        AppUser me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        if (!encoder.matches(current, me.getPasswordHash())) {
            ra.addFlashAttribute("error", "Your current password is not correct.");
        } else if (next == null || next.length() < 8) {
            ra.addFlashAttribute("error", "The new password must be at least 8 characters.");
        } else {
            me.setPasswordHash(encoder.encode(next));
            users.save(me);
            ra.addFlashAttribute("success", "Password changed.");
        }
        return "redirect:/teacher/profile";
    }
}
