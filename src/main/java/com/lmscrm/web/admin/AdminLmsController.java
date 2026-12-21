package com.lmscrm.web.admin;

import com.lmscrm.domain.*;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.SubmissionRepository;
import com.lmscrm.service.*;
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

    private static String toCourse(HttpServletRequest req, Long courseId, Long sectionId) {
        return "redirect:" + CourseAccess.base(req) + "/courses/" + courseId + (sectionId == null ? "" : "#section-" + sectionId);
    }

    // ------------------------------------------------------------ sections

    @PostMapping("/courses/{courseId}/sections")
    public String addSection(HttpServletRequest req, @PathVariable Long courseId, @RequestParam String title,
                             @RequestParam(required = false) String description, RedirectAttributes ra) {
        try {
            CourseSection s = lms.addSection(access.check(courses.get(courseId)), title, description);
            ra.addFlashAttribute("success", "Section added.");
            return toCourse(req, courseId, s.getId());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return toCourse(req, courseId, null);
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
        return toCourse(req, s.getCourse().getId(), id);
    }

    @PostMapping("/sections/{id}/move")
    public String moveSection(HttpServletRequest req, @PathVariable Long id, @RequestParam int by) {
        CourseSection s = section(id);
        lms.moveSection(id, by);
        return toCourse(req, s.getCourse().getId(), id);
    }

    @PostMapping("/sections/{id}/delete")
    public String deleteSection(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        Long courseId = section(id).getCourse().getId();
        lms.deleteSection(id);
        ra.addFlashAttribute("success", "Section deleted.");
        return toCourse(req, courseId, null);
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
        return toCourse(req, s.getCourse().getId(), id);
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
        return toCourse(req, it.getSection().getCourse().getId(), it.getSection().getId());
    }

    @PostMapping("/items/{id}/move")
    public String moveItem(HttpServletRequest req, @PathVariable Long id, @RequestParam int by) {
        ContentItem it = item(id);
        lms.moveItem(id, by);
        return toCourse(req, it.getSection().getCourse().getId(), it.getSection().getId());
    }

    @PostMapping("/items/{id}/delete")
    public String deleteItem(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        ContentItem it = item(id);
        Long courseId = it.getSection().getCourse().getId(), sectionId = it.getSection().getId();
        lms.deleteItem(id);
        ra.addFlashAttribute("success", "Deleted.");
        return toCourse(req, courseId, sectionId);
    }

    // ------------------------------------------------------------ assignments

    /** One assignment: everyone in the course, what they handed in, and a grading form for each. */
    @GetMapping("/items/{id}")
    public String itemPage(@PathVariable Long id, Model model) {
        ContentItem it = item(id);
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
