package com.lmscrm.web.admin;

import com.lmscrm.domain.*;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.SubmissionRepository;
import com.lmscrm.service.*;
import com.lmscrm.web.Crumbs;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/**
 * Course builder actions (sections and content) and assignment grading. Shared by admins (/admin/...) and teachers
 * (/teacher/..., only for the courses they teach).
 */
@Controller
@RequestMapping({"/admin", "/teacher"})
public class AdminLmsController {

    private final LmsService lms;
    private final CourseService courses;
    private final FileUploads uploads;
    private final SubmissionRepository submissions;
    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final StorageService storage;
    private final CourseAccess access;

    public AdminLmsController(LmsService lms, CourseService courses, FileUploads uploads, SubmissionRepository submissions,
                              AppUserRepository users, EnrollmentRepository enrollments, StorageService storage,
                              CourseAccess access) {
        this.access = access;
        this.lms = lms;
        this.courses = courses;
        this.uploads = uploads;
        this.submissions = submissions;
        this.users = users;
        this.enrollments = enrollments;
        this.storage = storage;
    }

    private CourseSection section(Long id) { CourseSection s = lms.section(id); access.check(s.getCourse()); return s; }
    private ContentItem item(Long id) { ContentItem it = lms.item(id); access.check(it.getSection().getCourse()); return it; }

    private static String toCourse(HttpServletRequest req, Long courseId) {
        return "redirect:" + CourseAccess.base(req) + "/courses/" + courseId;
    }

    private static String toSection(HttpServletRequest req, Long sectionId) {
        return "redirect:" + CourseAccess.base(req) + "/sections/" + sectionId;
    }

    // ------------------------------------------------------------ sections

    /** One section on its own page: its content, the forms to add more, and links to the sections before and after. */
    @GetMapping("/sections/{id}")
    public String sectionPage(HttpServletRequest req, @PathVariable Long id, Model model) {
        CourseSection s = section(id);
        LmsService.SectionPage sp = lms.sectionPage(lms.outline(s.getCourse().getId()), id);
        model.addAttribute("sp", sp);
        model.addAttribute("sv", sp.view());
        model.addAttribute("course", s.getCourse());
        model.addAttribute("directUpload", storage.directUpload());
        model.addAttribute("crumbs", Crumbs.course(CourseAccess.base(req), s.getCourse()));
        return "admin/section";
    }

    @PostMapping("/courses/{courseId}/sections")
    public String addSection(HttpServletRequest req, @PathVariable Long courseId, @RequestParam String title,
                             @RequestParam(required = false) String description, RedirectAttributes ra) {
        try {
            CourseSection s = lms.addSection(access.check(courses.get(courseId)), title, description);
            ra.addFlashAttribute("success", "Section added.");
            return toSection(req, s.getId());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return toCourse(req, courseId);
        }
    }

    @PostMapping("/sections/{id}/edit")
    public String editSection(HttpServletRequest req, @PathVariable Long id, @RequestParam String title,
                              @RequestParam(required = false) String description, RedirectAttributes ra) {
        CourseSection s = section(id);
        if (title != null && !title.isBlank()) {
            lms.renameSection(id, title.trim(), description);
            ra.addFlashAttribute("success", "Section saved.");
        }
        return toSection(req, id);
    }

    @PostMapping("/sections/{id}/move")
    public String moveSection(HttpServletRequest req, @PathVariable Long id, @RequestParam int by) {
        CourseSection s = section(id);
        lms.moveSection(id, by);
        return toCourse(req, s.getCourse().getId());
    }

    @PostMapping("/sections/{id}/delete")
    public String deleteSection(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        Long courseId = section(id).getCourse().getId();
        lms.deleteSection(id);
        ra.addFlashAttribute("success", "Section deleted.");
        return toCourse(req, courseId);
    }

    // ------------------------------------------------------------ content

    @PostMapping("/sections/{id}/items")
    public String addItem(HttpServletRequest req, @PathVariable Long id, @RequestParam ContentType type,
                          @RequestParam(required = false) String title, @RequestParam(required = false) String body,
                          @RequestParam(required = false) String youtube,
                          @RequestParam(required = false) MultipartFile file,
                          @RequestParam(required = false) String storedName, @RequestParam(required = false) String fileName,
                          @RequestParam(required = false) String contentType,
                          @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) Double maxScore,
                          @RequestParam(required = false) boolean exam, RedirectAttributes ra) {
        CourseSection s = section(id);
        try {
            FileUploads.Upload up = type == ContentType.FILE || type == ContentType.ASSIGNMENT
                    ? uploads.accept(file, storedName, fileName, contentType) : null;
            ContentItem it = lms.addItem(s, type, title, body, youtube, up, dueDate, maxScore, exam);
            ra.addFlashAttribute("success", it.getKindLabel() + " \u201c" + it.getTitle() + "\u201d added.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return toSection(req, id);
    }

    @PostMapping("/items/{id}/edit")
    public String editItem(HttpServletRequest req, @PathVariable Long id, @RequestParam(required = false) String title,
                           @RequestParam(required = false) String body, @RequestParam(required = false) String youtube,
                           @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) Double maxScore,
                           @RequestParam(required = false) String returnTo, @RequestParam(required = false) Boolean exam,
                           RedirectAttributes ra) {
        ContentItem it = item(id);
        try {
            lms.updateItem(id, title, body, youtube, dueDate, maxScore, it.isAssignment() ? Boolean.TRUE.equals(exam) : null);
            ra.addFlashAttribute("success", "Saved.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        if ("item".equals(returnTo)) return "redirect:" + CourseAccess.base(req) + "/items/" + id;
        return toSection(req, it.getSection().getId());
    }

    @PostMapping("/items/{id}/move")
    public String moveItem(HttpServletRequest req, @PathVariable Long id, @RequestParam int by) {
        ContentItem it = item(id);
        lms.moveItem(id, by);
        return toSection(req, it.getSection().getId());
    }

    @PostMapping("/items/{id}/delete")
    public String deleteItem(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        ContentItem it = item(id);
        Long sectionId = it.getSection().getId();
        lms.deleteItem(id);
        ra.addFlashAttribute("success", "Deleted.");
        return toSection(req, sectionId);
    }

    // ------------------------------------------------------------ assignments

    /** One assignment: everyone in the course, what they handed in, and a grading form for each. */
    @GetMapping("/items/{id}")
    public String itemPage(HttpServletRequest req, @PathVariable Long id, Model model) {
        ContentItem it = item(id);
        model.addAttribute("crumbs", Crumbs.section(CourseAccess.base(req), it.getSection()));
        model.addAttribute("item", it);
        model.addAttribute("course", it.getSection().getCourse());
        model.addAttribute("roster", it.isAssignment() ? lms.roster(it) : java.util.List.of());
        return "admin/item";
    }

    @PostMapping("/items/{id}/grade")
    public String grade(HttpServletRequest req, @PathVariable Long id, @RequestParam Long studentId, @RequestParam Double score,
                        @RequestParam(required = false) String feedback, @RequestParam(required = false) String returnTo,
                        RedirectAttributes ra) {
        ContentItem it = item(id);
        AppUser s = users.findById(studentId).filter(u -> u.getRole() == Role.STUDENT)
                .orElseThrow(() -> new NotFoundException("Student"));
        if (!enrollments.existsByStudentIdAndCourseId(studentId, it.getSection().getCourse().getId())) {
            ra.addFlashAttribute("error", s.getFullName() + " is not enrolled in this course.");
        } else {
            try {
                lms.grade(it, s, score == null ? -1 : score, feedback);
                ra.addFlashAttribute("success", "Grade saved for " + s.getFullName() + ".");
            } catch (IllegalArgumentException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        }
        String base = CourseAccess.base(req);
        return "queue".equals(returnTo) ? "redirect:" + base + "/submissions" : "redirect:" + base + "/items/" + id;
    }

    @GetMapping("/submissions")
    public String queue(Model model) {
        java.util.List<Submission> pending = submissions.findByGradeIsNullOrderBySubmittedAtAsc();
        if (access.isTeacher()) {
            java.util.Set<Long> mine = new java.util.HashSet<>(access.myCourses().stream().map(Course::getId).toList());
            pending = pending.stream().filter(x -> mine.contains(x.getItem().getSection().getCourse().getId())).toList();
        }
        model.addAttribute("pending", pending);
        return "admin/submissions";
    }

    @GetMapping("/submissions/{id}/file")
    public ResponseEntity<?> submissionFile(@PathVariable Long id) {
        Submission s = submissions.findById(id).filter(Submission::hasFile).orElseThrow(() -> new NotFoundException("File"));
        access.check(s.getItem().getSection().getCourse());
        return storage.download(s);
    }
}
