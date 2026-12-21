package com.lmscrm.web.admin;

import com.lmscrm.web.Crumbs;
import com.lmscrm.domain.*;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * Lesson scheduling, attendance registers and the LMS calendar. Shared by admins (/admin/..., every course) and
 * teachers (/teacher/..., only the courses they can edit).
 */
@Controller
@RequestMapping({"/admin", "/teacher"})
public class LessonController {

    private final LessonService lessons;
    private final CourseService courses;
    private final CourseRepository courseRepo;
    private final CourseAccess access;
    private final CalendarService calendar;

    public LessonController(LessonService lessons, CourseService courses, CourseRepository courseRepo, CourseAccess access,
                            CalendarService calendar) {
        this.lessons = lessons;
        this.courses = courses;
        this.courseRepo = courseRepo;
        this.access = access;
        this.calendar = calendar;
    }

    private Lesson lesson(Long id) { Lesson l = lessons.get(id); access.check(l.getCourse()); return l; }

    // ------------------------------------------------------------ lessons of a course

    @GetMapping("/courses/{id}/lessons")
    public String list(HttpServletRequest req, @PathVariable Long id, Model model) {
        Course c = access.check(courses.get(id));
        model.addAttribute("crumbs", Crumbs.course(CourseAccess.base(req), c));
        List<Lesson> all = lessons.lessonsOf(c);
        LocalDate today = LocalDate.now();
        model.addAttribute("course", c);
        model.addAttribute("upcoming", all.stream().filter(l -> !l.getDate().isBefore(today)).toList());
        model.addAttribute("past", all.stream().filter(l -> l.getDate().isBefore(today)).sorted(
                Comparator.comparing(Lesson::getDate).reversed()).toList());
        model.addAttribute("summaries", lessons.lessonSummaries(c));
        model.addAttribute("students", lessons.courseAttendance(c));
        model.addAttribute("today", today);
        return "admin/lessons";
    }

    @PostMapping("/courses/{id}/lessons")
    public String schedule(HttpServletRequest req, @PathVariable Long id, @RequestParam(required = false) String title,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end,
                           @RequestParam(required = false) String location, @RequestParam(required = false) String notes,
                           @RequestParam(defaultValue = "1") int weeks, RedirectAttributes ra) {
        Course c = access.check(courses.get(id));
        try {
            List<Lesson> made = lessons.schedule(c, title, date, start, end, location, notes, weeks);
            ra.addFlashAttribute("success", made.size() == 1 ? "Lesson scheduled." : made.size() + " weekly lessons scheduled.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + CourseAccess.base(req) + "/courses/" + id + "/lessons";
    }

    // ------------------------------------------------------------ one lesson: details and register

    @GetMapping("/lessons/{id}")
    public String lessonPage(HttpServletRequest req, @PathVariable Long id, Model model) {
        Lesson l = lesson(id);
        String side = CourseAccess.base(req);
        List<Crumbs.Crumb> trail = new java.util.ArrayList<>(Crumbs.course(side, l.getCourse()));
        trail.add(new Crumbs.Crumb("Lessons & attendance", side + "/courses/" + l.getCourse().getId() + "/lessons"));
        model.addAttribute("crumbs", trail);
        List<LessonService.RegisterRow> register = lessons.register(l);
        model.addAttribute("lesson", l);
        model.addAttribute("course", l.getCourse());
        model.addAttribute("register", register);
        model.addAttribute("statuses", AttendanceStatus.values());
        model.addAttribute("summary", LessonService.summarize(register.stream()
                .map(LessonService.RegisterRow::mark).filter(Objects::nonNull).toList()));
        return "admin/lesson";
    }

    @PostMapping("/lessons/{id}/edit")
    public String edit(HttpServletRequest req, @PathVariable Long id, @RequestParam(required = false) String title,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end,
                       @RequestParam(required = false) String location, @RequestParam(required = false) String notes,
                       RedirectAttributes ra) {
        Lesson l = lesson(id);
        try {
            lessons.update(l, title, date, start, end, location, notes);
            ra.addFlashAttribute("success", "Lesson saved.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + CourseAccess.base(req) + "/lessons/" + id;
    }

    @PostMapping("/lessons/{id}/delete")
    public String delete(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        Lesson l = lesson(id);
        Long courseId = l.getCourse().getId();
        lessons.delete(l);
        ra.addFlashAttribute("success", "Lesson deleted.");
        return "redirect:" + CourseAccess.base(req) + "/courses/" + courseId + "/lessons";
    }

    /** The register form posts status_{studentId} and note_{studentId} for each student. */
    @PostMapping("/lessons/{id}/attendance")
    public String attendance(HttpServletRequest req, @PathVariable Long id, @RequestParam Map<String, String> form,
                             RedirectAttributes ra) {
        Lesson l = lesson(id);
        Map<Long, String> statuses = new HashMap<>();
        Map<Long, String> notes = new HashMap<>();
        form.forEach((k, v) -> {
            try {
                if (k.startsWith("status_")) statuses.put(Long.valueOf(k.substring(7)), v);
                else if (k.startsWith("note_")) notes.put(Long.valueOf(k.substring(5)), v);
            } catch (NumberFormatException ignored) {
                // not a register field
            }
        });
        try {
            int n = lessons.saveRegister(l, statuses, notes);
            ra.addFlashAttribute("success", "Attendance saved (" + n + (n == 1 ? " student" : " students") + " marked).");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", "Unknown attendance mark.");
        }
        return "redirect:" + CourseAccess.base(req) + "/lessons/" + id;
    }

    @PostMapping("/lessons/{id}/attendance/all-present")
    public String allPresent(HttpServletRequest req, @PathVariable Long id, RedirectAttributes ra) {
        int n = lessons.markRestPresent(lesson(id));
        ra.addFlashAttribute("success", n + (n == 1 ? " student" : " students") + " marked present.");
        return "redirect:" + CourseAccess.base(req) + "/lessons/" + id;
    }

    // ------------------------------------------------------------ calendar

    @GetMapping("/calendar")
    public String calendar(HttpServletRequest req, @RequestParam(required = false) String month,
                           @RequestParam(required = false) Long course, Model model) {
        String base = CourseAccess.base(req);
        List<Course> choices = access.isTeacher() ? access.myCourses() : courseRepo.findAllByOrderByTitleAsc();
        Collection<Long> ids;
        if (course != null && choices.stream().anyMatch(c -> c.getId().equals(course))) ids = List.of(course);
        else ids = access.isTeacher() ? choices.stream().map(Course::getId).toList() : null;
        CalendarService.Links links = new CalendarService.Links(
                l -> base + "/lessons/" + l.getId(), it -> base + "/items/" + it.getId());
        model.addAttribute("cal", calendar.month(CalendarService.parseMonth(month), ids, links));
        model.addAttribute("courses", choices);
        model.addAttribute("selectedCourse", ids != null && ids.size() == 1 && course != null ? course : null);
        model.addAttribute("side", base.substring(1));
        model.addAttribute("courseParam", course == null ? "" : "&course=" + course);
        return "calendar";
    }
}
