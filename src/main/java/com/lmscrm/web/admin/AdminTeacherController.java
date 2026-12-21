package com.lmscrm.web.admin;

import com.lmscrm.domain.Expense;
import com.lmscrm.domain.Teacher;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.ExpenseRepository;
import com.lmscrm.repository.TeacherRepository;
import com.lmscrm.service.Charts.Money;
import com.lmscrm.service.Charts.Tab;
import com.lmscrm.service.TeacherService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** CRM: the people who teach, what they teach and what the school owes them. */
@Controller
@RequestMapping("/admin/teachers")
public class AdminTeacherController {

    private final TeacherRepository teachers;
    private final TeacherService service;
    private final ExpenseRepository expenses;
    private final CourseRepository courses;

    public AdminTeacherController(TeacherRepository teachers, TeacherService service, ExpenseRepository expenses,
                                  CourseRepository courses) {
        this.teachers = teachers;
        this.service = service;
        this.expenses = expenses;
        this.courses = courses;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rows", service.rows());
        return "admin/teachers";
    }

    /** Teacher dashboard: profile, pay and courses, one ribbon tab each. */
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Teacher t = service.get(id);
        TeacherService.Row row = service.row(t);
        List<Expense> pay = expenses.findByTeacherIdOrderByDueDateDesc(id);
        model.addAttribute("t", t);
        model.addAttribute("row", row);
        model.addAttribute("due", pay.stream().filter(e -> !e.isPaid()).toList());
        model.addAttribute("paid", pay.stream().filter(Expense::isPaid).toList());
        model.addAttribute("tabs", List.of(
                new Tab("profile", "Profile", t.getStatusLabel(), t.getColor()),
                new Tab("pay", "Payments", Money.format(row.due()) + " due", row.dueColor()),
                new Tab("courses", "Courses", row.courses().size() + (row.courses().size() == 1 ? " course" : " courses"), "blue")));
        return "admin/teacher-detail";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("teacher", new Teacher());
        return "admin/teacher-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("teacher", service.get(id));
        return "admin/teacher-form";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam String fullName,
                       @RequestParam(required = false) String email, @RequestParam(required = false) String phone,
                       @RequestParam(required = false) String subjects, @RequestParam(required = false) String notes,
                       @RequestParam(required = false) boolean active, Model model, RedirectAttributes ra) {
        Teacher t = id == null ? new Teacher() : service.get(id);
        t.setFullName(fullName);
        t.setEmail(email);
        t.setPhone(phone);
        t.setSubjects(subjects);
        t.setNotes(notes);
        t.setActive(id == null || active);
        if (t.getFullName() == null || t.getFullName().isBlank()) {
            model.addAttribute("teacher", t);
            model.addAttribute("error", "Please enter the teacher's name.");
            return "admin/teacher-form";
        }
        t = teachers.save(t);
        ra.addFlashAttribute("success", "Teacher saved.");
        return "redirect:/admin/teachers/" + t.getId();
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        service.delete(id);
        ra.addFlashAttribute("success", "Teacher deleted. Their courses and pay history were kept.");
        return "redirect:/admin/teachers";
    }
}
