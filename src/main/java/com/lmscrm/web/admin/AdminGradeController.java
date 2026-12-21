package com.lmscrm.web.admin;

import com.lmscrm.domain.Grade;
import com.lmscrm.domain.Role;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.GradeRepository;
import com.lmscrm.service.NotFoundException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
@RequestMapping("/admin/grades")
public class AdminGradeController {

    private final GradeRepository grades;
    private final AppUserRepository users;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final com.lmscrm.repository.CourseSectionRepository sections;

    public AdminGradeController(GradeRepository grades, AppUserRepository users, CourseRepository courses,
                                EnrollmentRepository enrollments, com.lmscrm.repository.CourseSectionRepository sections) {
        this.sections = sections;
        this.grades = grades;
        this.users = users;
        this.courses = courses;
        this.enrollments = enrollments;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long courseId, Model model) {
        model.addAttribute("grades", courseId == null ? grades.findAllByOrderByGradedOnDesc()
                : grades.findByCourseIdOrderByGradedOnDesc(courseId));
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        model.addAttribute("courseId", courseId);
        return "admin/grades";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Long studentId,
                             @RequestParam(required = false) Long courseId, Model model) {
        Grade g = new Grade();
        if (studentId != null) users.findById(studentId).ifPresent(g::setStudent);
        if (courseId != null) courses.findById(courseId).ifPresent(g::setCourse);
        return form(model, g, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        return form(model, grades.findById(id).orElseThrow(() -> new NotFoundException("Grade")), null);
    }

    private String form(Model model, Grade g, String error) {
        model.addAttribute("grade", g);
        model.addAttribute("students", users.findByRoleOrderByFullNameAsc(Role.STUDENT));
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        model.addAttribute("sections", sections.findAll(org.springframework.data.domain.Sort.by("course.title", "position", "id")));
        model.addAttribute("error", error);
        return "admin/grade-form";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam Long studentId, @RequestParam Long courseId,
                       @RequestParam String assessment, @RequestParam double score,
                       @RequestParam(defaultValue = "100") double maxScore,
                       @RequestParam(required = false) LocalDate gradedOn,
                       @RequestParam(required = false) String feedback,
                       @RequestParam(required = false) String returnTo,
                       @RequestParam(required = false) Long sectionId,
                       Model model, RedirectAttributes ra) {
        Grade g = id == null ? new Grade() : grades.findById(id).orElseThrow(() -> new NotFoundException("Grade"));
        g.setStudent(users.findById(studentId).filter(u -> u.getRole() == Role.STUDENT).orElseThrow(() -> new NotFoundException("Student")));
        g.setCourse(courses.findById(courseId).orElseThrow(() -> new NotFoundException("Course")));
        g.setAssessment(assessment);
        g.setScore(score);
        g.setMaxScore(maxScore);
        g.setGradedOn(gradedOn == null ? LocalDate.now() : gradedOn);
        g.setFeedback(feedback);
        g.setSection(sectionId == null ? null : sections.findById(sectionId)
                .filter(x -> x.getCourse().getId().equals(courseId)).orElse(null));

        if (assessment == null || assessment.isBlank()) return form(model, g, "Name the assessment, for example Quiz 1.");
        if (maxScore <= 0 || score < 0 || score > maxScore) return form(model, g, "Score must be between 0 and the maximum score.");
        if (!enrollments.existsByStudentIdAndCourseId(studentId, courseId))
            return form(model, g, g.getStudent().getFullName() + " is not enrolled in " + g.getCourse().getTitle() + ".");

        grades.save(g);
        ra.addFlashAttribute("success", "Grade saved.");
        return "redirect:" + safeReturn(returnTo, "/admin/grades");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        grades.deleteById(id);
        ra.addFlashAttribute("success", "Grade deleted.");
        return "redirect:" + safeReturn(returnTo, "/admin/grades");
    }

    /** Only allow redirects back into the admin area. */
    static String safeReturn(String returnTo, String fallback) {
        return returnTo != null && returnTo.startsWith("/admin/") && !returnTo.startsWith("//") ? returnTo : fallback;
    }
}
