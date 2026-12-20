package com.lmscrm.web.admin;

import com.lmscrm.domain.Announcement;
import com.lmscrm.domain.Course;
import com.lmscrm.domain.Material;
import com.lmscrm.repository.*;
import com.lmscrm.service.CourseService;
import com.lmscrm.service.NotFoundException;
import com.lmscrm.service.StorageService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin/courses")
public class AdminCourseController {

    private final CourseRepository courses;
    private final CourseService courseService;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final AnnouncementRepository announcements;
    private final StorageService storage;

    public AdminCourseController(CourseRepository courses, CourseService courseService, MaterialRepository materials,
                                 EnrollmentRepository enrollments, GradeRepository grades,
                                 AnnouncementRepository announcements, StorageService storage) {
        this.courses = courses;
        this.courseService = courseService;
        this.materials = materials;
        this.enrollments = enrollments;
        this.grades = grades;
        this.announcements = announcements;
        this.storage = storage;
    }

    @GetMapping
    public String list(Model model) {
        Map<Course, long[]> rows = new LinkedHashMap<>();
        for (Course c : courses.findAllByOrderByTitleAsc()) {
            rows.put(c, new long[]{enrollments.countByCourseId(c.getId()), materials.countByCourseId(c.getId())});
        }
        model.addAttribute("rows", rows);
        return "admin/courses";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("course", new Course());
        return "admin/course-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("course", courseService.get(id));
        model.addAttribute("directUpload", storage.directUpload());
        return "admin/course-form";
    }

    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("course") Course form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) return "admin/course-form";
        Course c = form.getId() == null ? new Course() : courseService.get(form.getId());
        c.setTitle(form.getTitle());
        c.setDescription(form.getDescription());
        c.setPrice(form.getPrice());
        c.setPublished(form.isPublished());
        c = courses.save(c);
        ra.addFlashAttribute("success", "Course saved.");
        return "redirect:/admin/courses/" + c.getId();
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("course", courseService.get(id));
        model.addAttribute("directUpload", storage.directUpload());
        model.addAttribute("materials", materials.findByCourseIdOrderByUploadedAtDesc(id));
        model.addAttribute("enrollments", enrollments.findByCourseIdOrderByStudentFullNameAsc(id));
        model.addAttribute("grades", grades.findByCourseIdOrderByGradedOnDesc(id));
        model.addAttribute("announcements", announcements.findAllByOrderByPostedAtDesc().stream()
                .filter(a -> a.getCourse() != null && a.getCourse().getId().equals(id)).toList());
        return "admin/course-detail";
    }

    @PostMapping("/{id}/materials")
    public String upload(@PathVariable Long id, @RequestParam("file") MultipartFile file,
                         @RequestParam(required = false) String title,
                         @RequestParam(required = false) String description, RedirectAttributes ra) {
        try {
            Material m = courseService.upload(id, title, description, file);
            ra.addFlashAttribute("success", "Uploaded " + m.getTitle() + ".");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/courses/" + id;
    }

    /** Direct uploads (S3 storage): step 1, get a signed link the browser PUTs the file to. */
    @PostMapping(value = "/{id}/materials/presign", produces = "application/json")
    @ResponseBody
    public java.util.Map<String, String> presign(@PathVariable Long id, @RequestParam String fileName,
                                                 @RequestParam(required = false) String contentType) {
        courseService.get(id); // 404 for an unknown course
        StorageService.DirectUpload up = storage.prepareDirectUpload(fileName, contentType);
        return java.util.Map.of("storedName", up.storedName(), "uploadUrl", up.uploadUrl());
    }

    /** Direct uploads (S3 storage): step 2, record the material once the file is in the bucket. */
    @PostMapping("/{id}/materials/complete")
    public String completeUpload(@PathVariable Long id, @RequestParam String storedName,
                                 @RequestParam String fileName, @RequestParam(required = false) String contentType,
                                 @RequestParam(required = false) String title,
                                 @RequestParam(required = false) String description, RedirectAttributes ra) {
        try {
            Material m = courseService.completeDirectUpload(id, storedName, fileName, contentType, title, description);
            ra.addFlashAttribute("success", "Uploaded " + m.getTitle() + ".");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/courses/" + id;
    }

    @GetMapping("/materials/{materialId}/download")
    public ResponseEntity<?> download(@PathVariable Long materialId) {
        Material m = materials.findById(materialId).orElseThrow(() -> new NotFoundException("Material"));
        return storage.download(m);
    }

    @PostMapping("/{id}/materials/{materialId}/delete")
    public String deleteMaterial(@PathVariable Long id, @PathVariable Long materialId, RedirectAttributes ra) {
        courseService.deleteMaterial(materialId);
        ra.addFlashAttribute("success", "Material deleted.");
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

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        courseService.delete(id);
        ra.addFlashAttribute("success", "Course deleted.");
        return "redirect:/admin/courses";
    }
}
