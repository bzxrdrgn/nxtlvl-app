package com.lmscrm.web.admin;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

/** LMS side for admins: courses and their structure (sections, videos, files, readings, assignments). */
@Controller
@RequestMapping("/admin/courses")
public class AdminCourseController {

    private final CourseRepository courses;
    private final CourseService courseService;
    private final LmsService lms;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final AnnouncementRepository announcements;
    private final CourseSectionRepository sections;
    private final StorageService storage;
    private final TeacherRepository teachers;
    private final CourseKeys keys;
    private final com.lmscrm.finik.FinikService finik;

    public AdminCourseController(CourseRepository courses, CourseService courseService, LmsService lms,
                                 MaterialRepository materials, EnrollmentRepository enrollments,
                                 AnnouncementRepository announcements, CourseSectionRepository sections,
                                 StorageService storage, TeacherRepository teachers, CourseKeys keys,
                                 com.lmscrm.finik.FinikService finik) {
        this.finik = finik;
        this.keys = keys;
        this.teachers = teachers;
        this.courses = courses;
        this.courseService = courseService;
        this.lms = lms;
        this.materials = materials;
        this.enrollments = enrollments;
        this.announcements = announcements;
        this.sections = sections;
        this.storage = storage;
    }

    @ModelAttribute("teachers")
    public java.util.List<Teacher> teachers() { return teachers.findAllByOrderByFullNameAsc(); }

    @GetMapping
    public String list(Model model) {
        Map<Course, long[]> rows = new LinkedHashMap<>();
        for (Course c : courses.findAllByOrderByTitleAsc()) {
            rows.put(c, new long[]{enrollments.countByCourseId(c.getId()),
                    sections.findByCourseIdOrderByPositionAscIdAsc(c.getId()).size()});
        }
        model.addAttribute("rows", rows);
        return "admin/courses";
    }

    @ModelAttribute("finikEnabled")
    public boolean finikEnabled() { return finik.isEnabled(); }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("course", new Course());
        return "admin/course-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("course", courseService.get(id));
        return "admin/course-form";
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("course") Course form, BindingResult result,
                       @RequestParam(required = false) Long teacherId, @RequestParam(required = false) String courseKey,
                       @RequestParam(required = false) boolean removeKey, Model model, RedirectAttributes ra) {
        String keyError = CourseKeys.validate(courseKey);
        if (keyError != null) model.addAttribute("keyError", keyError);
        if (result.hasErrors() || keyError != null) {
            if (form.getId() != null) form.setAccessKeyHash(courseService.get(form.getId()).getAccessKeyHash());
            return "admin/course-form";
        }
        Course c = form.getId() == null ? new Course() : courseService.get(form.getId());
        keys.apply(c, courseKey, removeKey);
        c.setTitle(form.getTitle());
        c.setDescription(form.getDescription());
        c.setPrice(form.getPrice());
        c.setOnlinePrice(form.getOnlinePrice() == null || form.getOnlinePrice().signum() <= 0 ? null : form.getOnlinePrice());
        c.setPublished(form.isPublished());
        c.setTeacher(teacherId == null ? null : teachers.findById(teacherId).orElse(null));
        c = courses.save(c);
        ra.addFlashAttribute("success", "Course saved.");
        return "redirect:/admin/courses/" + c.getId();
    }

    /** The course builder. */
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("course", courseService.get(id));
        model.addAttribute("directUpload", storage.directUpload());
        model.addAttribute("outline", lms.outline(id));
        model.addAttribute("contentTypes", ContentType.values());
        model.addAttribute("looseMaterials", materials.findLooseByCourseId(id));
        model.addAttribute("enrollments", enrollments.findByCourseIdOrderByStudentFullNameAsc(id));
        model.addAttribute("announcements", announcements.findAllByOrderByPostedAtDesc().stream()
                .filter(a -> a.getCourse() != null && a.getCourse().getId().equals(id)).toList());
        return "admin/course-detail";
    }

    @GetMapping("/materials/{materialId}/download")
    public ResponseEntity<?> download(@PathVariable Long materialId) {
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        return storage.download(m);
    }

    @PostMapping("/{id}/materials/{materialId}/delete")
    public String deleteMaterial(@PathVariable Long id, @PathVariable Long materialId, RedirectAttributes ra) {
        courseService.deleteMaterial(materialId);
        ra.addFlashAttribute("success", "File deleted.");
        return "redirect:/admin/courses/" + id;
    }

    @PostMapping("/{id}/announcements")
    public String announce(@PathVariable Long id, @RequestParam String title, @RequestParam(required = false) String body,
                           RedirectAttributes ra) {
        if (title != null && !title.isBlank()) {
            Announcement a = new Announcement();
            a.setCourse(courseService.get(id));
            a.setTitle(title.trim());
            a.setBody(body);
            announcements.save(a);
            ra.addFlashAttribute("success", "Announcement posted.");
        }
        return "redirect:/admin/courses/" + id;
    }

    /** Takes away the edit access a teacher got with the course key. */
    @PostMapping("/{id}/editors/{teacherId}/remove")
    public String removeEditor(@PathVariable Long id, @PathVariable Long teacherId, RedirectAttributes ra) {
        keys.revoke(courseService.get(id), teacherId);
        ra.addFlashAttribute("success", "Access removed.");
        return "redirect:/admin/courses/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        courseService.delete(id);
        ra.addFlashAttribute("success", "Course deleted.");
        return "redirect:/admin/courses";
    }
}
