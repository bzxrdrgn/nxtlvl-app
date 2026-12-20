package com.lmscrm.web.admin;

import com.lmscrm.domain.Announcement;
import com.lmscrm.repository.AnnouncementRepository;
import com.lmscrm.repository.CourseRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/announcements")
public class AdminAnnouncementController {

    private final AnnouncementRepository announcements;
    private final CourseRepository courses;

    public AdminAnnouncementController(AnnouncementRepository announcements, CourseRepository courses) {
        this.announcements = announcements;
        this.courses = courses;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("announcements", announcements.findAllByOrderByPostedAtDesc());
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        return "admin/announcements";
    }

    @PostMapping
    public String create(@RequestParam String title, @RequestParam(required = false) String body,
                         @RequestParam(required = false) Long courseId, RedirectAttributes ra) {
        if (title != null && !title.isBlank()) {
            Announcement a = new Announcement();
            a.setTitle(title.trim());
            a.setBody(body);
            a.setCourse(courseId == null ? null : courses.findById(courseId).orElse(null));
            announcements.save(a);
            ra.addFlashAttribute("success", "Announcement posted.");
        }
        return "redirect:/admin/announcements";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        announcements.deleteById(id);
        ra.addFlashAttribute("success", "Announcement deleted.");
        return "redirect:/admin/announcements";
    }
}
