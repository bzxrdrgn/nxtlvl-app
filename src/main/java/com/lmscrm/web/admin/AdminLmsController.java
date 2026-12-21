package com.lmscrm.web.admin;

import com.lmscrm.domain.*;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.SubmissionRepository;
import com.lmscrm.service.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/** Course builder actions (sections and content) and assignment grading. */
@Controller
@RequestMapping("/admin")
public class AdminLmsController {

    private final LmsService lms;
    private final CourseService courses;
    private final FileUploads uploads;
    private final SubmissionRepository submissions;
    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final StorageService storage;

    public AdminLmsController(LmsService lms, CourseService courses, FileUploads uploads, SubmissionRepository submissions,
                              AppUserRepository users, EnrollmentRepository enrollments, StorageService storage) {
        this.lms = lms;
        this.courses = courses;
        this.uploads = uploads;
        this.submissions = submissions;
        this.users = users;
        this.enrollments = enrollments;
        this.storage = storage;
    }

    private static String toCourse(Long courseId, Long sectionId) {
        return "redirect:/admin/courses/" + courseId + (sectionId == null ? "" : "#section-" + sectionId);
    }

    // ------------------------------------------------------------ sections

    @PostMapping("/courses/{courseId}/sections")
    public String addSection(@PathVariable Long courseId, @RequestParam String title,
                             @RequestParam(required = false) String description, RedirectAttributes ra) {
        try {
            CourseSection s = lms.addSection(courses.get(courseId), title, description);
            ra.addFlashAttribute("success", "Section added.");
            return toCourse(courseId, s.getId());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return toCourse(courseId, null);
        }
    }

    @PostMapping("/sections/{id}/edit")
    public String editSection(@PathVariable Long id, @RequestParam String title,
                              @RequestParam(required = false) String description, RedirectAttributes ra) {
        CourseSection s = lms.section(id);
        if (title != null && !title.isBlank()) {
            lms.renameSection(id, title.trim(), description);
            ra.addFlashAttribute("success", "Section saved.");
        }
        return toCourse(s.getCourse().getId(), id);
    }

    @PostMapping("/sections/{id}/move")
    public String moveSection(@PathVariable Long id, @RequestParam int by) {
        CourseSection s = lms.section(id);
        lms.moveSection(id, by);
        return toCourse(s.getCourse().getId(), id);
    }

    @PostMapping("/sections/{id}/delete")
    public String deleteSection(@PathVariable Long id, RedirectAttributes ra) {
        Long courseId = lms.section(id).getCourse().getId();
        lms.deleteSection(id);
        ra.addFlashAttribute("success", "Section deleted.");
        return toCourse(courseId, null);
    }

    // ------------------------------------------------------------ content

    @PostMapping("/sections/{id}/items")
    public String addItem(@PathVariable Long id, @RequestParam ContentType type,
                          @RequestParam(required = false) String title, @RequestParam(required = false) String body,
                          @RequestParam(required = false) String youtube,
                          @RequestParam(required = false) MultipartFile file,
                          @RequestParam(required = false) String storedName, @RequestParam(required = false) String fileName,
                          @RequestParam(required = false) String contentType,
                          @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) Double maxScore,
                          RedirectAttributes ra) {
        CourseSection s = lms.section(id);
        try {
            FileUploads.Upload up = type == ContentType.FILE || type == ContentType.ASSIGNMENT
                    ? uploads.accept(file, storedName, fileName, contentType) : null;
            ContentItem it = lms.addItem(s, type, title, body, youtube, up, dueDate, maxScore);
            ra.addFlashAttribute("success", type.getLabel() + " \u201c" + it.getTitle() + "\u201d added.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return toCourse(s.getCourse().getId(), id);
    }

    @PostMapping("/items/{id}/edit")
    public String editItem(@PathVariable Long id, @RequestParam(required = false) String title,
                           @RequestParam(required = false) String body, @RequestParam(required = false) String youtube,
                           @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) Double maxScore,
                           @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        ContentItem it = lms.item(id);
        try {
            lms.updateItem(id, title, body, youtube, dueDate, maxScore);
            ra.addFlashAttribute("success", "Saved.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        if ("item".equals(returnTo)) return "redirect:/admin/items/" + id;
        return toCourse(it.getSection().getCourse().getId(), it.getSection().getId());
    }

    @PostMapping("/items/{id}/move")
    public String moveItem(@PathVariable Long id, @RequestParam int by) {
        ContentItem it = lms.item(id);
        lms.moveItem(id, by);
        return toCourse(it.getSection().getCourse().getId(), it.getSection().getId());
    }

    @PostMapping("/items/{id}/delete")
    public String deleteItem(@PathVariable Long id, RedirectAttributes ra) {
        ContentItem it = lms.item(id);
        Long courseId = it.getSection().getCourse().getId(), sectionId = it.getSection().getId();
        lms.deleteItem(id);
        ra.addFlashAttribute("success", "Deleted.");
        return toCourse(courseId, sectionId);
    }

    // ------------------------------------------------------------ assignments

    /** One assignment: everyone in the course, what they handed in, and a grading form for each. */
    @GetMapping("/items/{id}")
    public String item(@PathVariable Long id, Model model) {
        ContentItem it = lms.item(id);
        model.addAttribute("item", it);
        model.addAttribute("course", it.getSection().getCourse());
        model.addAttribute("roster", it.isAssignment() ? lms.roster(it) : java.util.List.of());
        return "admin/item";
    }

    @PostMapping("/items/{id}/grade")
    public String grade(@PathVariable Long id, @RequestParam Long studentId, @RequestParam Double score,
                        @RequestParam(required = false) String feedback, @RequestParam(required = false) String returnTo,
                        RedirectAttributes ra) {
        ContentItem it = lms.item(id);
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
        return "queue".equals(returnTo) ? "redirect:/admin/submissions" : "redirect:/admin/items/" + id;
    }

    @GetMapping("/submissions")
    public String queue(Model model) {
        model.addAttribute("pending", submissions.findByGradeIsNullOrderBySubmittedAtAsc());
        return "admin/submissions";
    }

    @GetMapping("/submissions/{id}/file")
    public ResponseEntity<?> submissionFile(@PathVariable Long id) {
        Submission s = submissions.findById(id).filter(Submission::hasFile).orElseThrow(() -> new NotFoundException("File"));
        return storage.download(s);
    }
}
