package com.lmscrm.web.admin;

import com.lmscrm.domain.Expense;
import com.lmscrm.domain.ExpenseCategory;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.ExpenseRepository;
import com.lmscrm.repository.TeacherRepository;
import com.lmscrm.service.NotFoundException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** CRM: money going out, including what the school owes its teachers. */
@Controller
@RequestMapping("/admin/expenses")
public class AdminExpenseController {

    private final ExpenseRepository expenses;
    private final CourseRepository courses;
    private final TeacherRepository teachers;

    public AdminExpenseController(ExpenseRepository expenses, CourseRepository courses, TeacherRepository teachers) {
        this.expenses = expenses;
        this.teachers = teachers;
        this.courses = courses;
    }

    @GetMapping
    public String list(@RequestParam(required = false) ExpenseCategory category,
                       @RequestParam(required = false) String show, Model model) {
        List<Expense> shown = expenses.findAllByOrderByDueDateDescIdDesc().stream()
                .filter(e -> category == null || e.getCategory() == category)
                .filter(e -> !"due".equals(show) || !e.isPaid())
                .filter(e -> !"paid".equals(show) || e.isPaid())
                .toList();
        model.addAttribute("expenses", shown);
        model.addAttribute("category", category);
        model.addAttribute("show", show);
        model.addAttribute("categories", ExpenseCategory.values());
        model.addAttribute("totalPaid", shown.stream().filter(Expense::isPaid).map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("totalDue", shown.stream().filter(e -> !e.isPaid()).map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        return "admin/expenses";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) ExpenseCategory category,
                             @RequestParam(required = false) Long teacherId, Model model) {
        Expense e = new Expense();
        e.setDueDate(LocalDate.now());
        if (category != null) e.setCategory(category);
        if (teacherId != null) teachers.findById(teacherId).ifPresent(t -> {
            e.setTeacher(t);
            e.setPayee(t.getFullName());
            e.setCategory(ExpenseCategory.TEACHER);
        });
        return form(model, e, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) { return form(model, get(id), null); }

    private Expense get(Long id) { return expenses.findById(id).orElseThrow(() -> new NotFoundException("Expense")); }

    private String form(Model model, Expense e, String error) {
        model.addAttribute("expense", e);
        model.addAttribute("categories", ExpenseCategory.values());
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        model.addAttribute("teachers", teachers.findAllByOrderByFullNameAsc());
        model.addAttribute("error", error);
        return "admin/expense-form";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam ExpenseCategory category,
                       @RequestParam(required = false) String payee, @RequestParam(required = false) String description,
                       @RequestParam(required = false) Long courseId, @RequestParam(required = false) Long teacherId,
                       @RequestParam(required = false) BigDecimal amount,
                       @RequestParam(defaultValue = "USD") String currency,
                       @RequestParam(required = false) LocalDate dueDate, @RequestParam(required = false) LocalDate paidOn,
                       @RequestParam(required = false) boolean paid, Model model, RedirectAttributes ra) {
        Expense e = id == null ? new Expense() : get(id);
        e.setCategory(category);
        e.setTeacher(teacherId == null ? null : teachers.findById(teacherId).orElse(null));
        e.setPayee((payee == null || payee.isBlank()) && e.getTeacher() != null ? e.getTeacher().getFullName() : payee);
        e.setDescription(description);
        e.setCourse(courseId == null ? null : courses.findById(courseId).orElse(null));
        e.setAmount(amount);
        e.setCurrency(currency == null || currency.isBlank() ? "USD" : currency.trim().toUpperCase());
        e.setDueDate(dueDate == null ? LocalDate.now() : dueDate);
        e.setPaidOn(paid ? (paidOn == null ? LocalDate.now() : paidOn) : null);
        if (amount == null || amount.signum() <= 0) return form(model, e, "Amount must be more than zero.");
        expenses.save(e);
        ra.addFlashAttribute("success", "Expense saved.");
        return "redirect:/admin/expenses";
    }

    @PostMapping("/{id}/mark-paid")
    public String markPaid(@PathVariable Long id, @RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        Expense e = get(id);
        e.setPaidOn(LocalDate.now());
        expenses.save(e);
        ra.addFlashAttribute("success", "Marked as paid.");
        return "redirect:" + AdminGradeController.safeReturn(returnTo, "/admin/expenses");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        expenses.deleteById(id);
        ra.addFlashAttribute("success", "Expense deleted.");
        return "redirect:/admin/expenses";
    }
}
