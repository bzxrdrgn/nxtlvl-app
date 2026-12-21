package com.lmscrm.web.student;

import com.lmscrm.domain.AppUser;
import com.lmscrm.domain.Course;
import com.lmscrm.domain.Enrollment;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.service.CalendarService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** The student's calendar: lessons and deadlines of the published courses they are enrolled in. */
@Controller
public class StudentCalendarController {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final CalendarService calendar;

    public StudentCalendarController(AppUserRepository users, EnrollmentRepository enrollments, CalendarService calendar) {
        this.users = users;
        this.enrollments = enrollments;
        this.calendar = calendar;
    }

    @GetMapping("/student/calendar")
    public String calendar(@RequestParam(required = false) String month, @RequestParam(required = false) Long course,
                           Authentication auth, Model model) {
        AppUser me = users.findByEmailIgnoreCase(auth.getName()).orElseThrow();
        List<Course> mine = enrollments.findByStudentIdOrderByEnrolledAtDesc(me.getId()).stream()
                .map(Enrollment::getCourse).filter(Course::isPublished).toList();
        List<Long> ids = course != null && mine.stream().anyMatch(c -> c.getId().equals(course)) ? List.of(course)
                : mine.stream().map(Course::getId).toList();
        CalendarService.Links links = new CalendarService.Links(
                l -> "/student/courses/" + l.getCourse().getId() + "#lessons", it -> "/student/items/" + it.getId());
        model.addAttribute("cal", calendar.month(CalendarService.parseMonth(month), ids, links));
        model.addAttribute("courses", mine);
        model.addAttribute("selectedCourse", ids.size() == 1 && course != null ? course : null);
        model.addAttribute("side", "student");
        model.addAttribute("courseParam", course == null ? "" : "&course=" + course);
        return "calendar";
    }
}
