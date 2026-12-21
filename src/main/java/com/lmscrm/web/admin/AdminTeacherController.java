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
                new Tab("courses", "Courses", row.courses().size() + (row.courses().size() == 1 ? " course" : " courses"), "blue"),
                t.getAccount() == null ? new Tab("signin", "Sign-in", "No account", "gray")
                        : t.getAccount().isEnabled() ? new Tab("signin", "Sign-in", "Can sign in", "green")
                        : new Tab("signin", "Sign-in", "Blocked", "red")));
        model.addAttribute("minPassword", TeacherService.MIN_PASSWORD);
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

    // ------------------------------------------------------------ sign-in for the teacher portal

    private static String toSignIn(Long id) { return "redirect:/admin/teachers/" + id + "#signin"; }

    @PostMapping("/{id}/account")
    public String createAccount(@PathVariable Long id, @RequestParam String email, @RequestParam String password,
                                RedirectAttributes ra) {
        Teacher t = service.get(id);
        String error = service.createAccount(t, email, password);
        if (error != null) ra.addFlashAttribute("error", error);
        else ra.addFlashAttribute("success", "Sign-in created. " + t.getFullName() + " can now sign in with "
                + t.getAccount().getEmail() + " and the password you set.");
        return toSignIn(id);
    }

    @PostMapping("/{id}/account/password")
    public String resetPassword(@PathVariable Long id, @RequestParam String password, RedirectAttributes ra) {
        Teacher t = service.get(id);
        String error = service.resetPassword(t, password);
        if (error != null) ra.addFlashAttribute("error", error);
        else ra.addFlashAttribute("success", "Password changed. Give " + t.getFullName() + " the new password.");
        return toSignIn(id);
    }

    @PostMapping("/{id}/account/enabled")
    public String setEnabled(@PathVariable Long id, @RequestParam boolean enabled, RedirectAttributes ra) {
        Teacher t = service.get(id);
        service.setSignInEnabled(t, enabled);
        ra.addFlashAttribute("success", enabled ? t.getFullName() + " can sign in again." : t.getFullName() + " can no longer sign in.");
        return toSignIn(id);
    }

    @PostMapping("/{id}/account/delete")
    public String removeAccount(@PathVariable Long id, RedirectAttributes ra) {
        Teacher t = service.get(id);
        service.removeAccount(t);
        ra.addFlashAttribute("success", "Sign-in removed. The teacher, their courses and pay are kept.");
        return toSignIn(id);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        service.delete(id);
        ra.addFlashAttribute("success", "Teacher deleted, with their sign-in. Their courses and pay history were kept.");
        return "redirect:/admin/teachers";
    }
}
