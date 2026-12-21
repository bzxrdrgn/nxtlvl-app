package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.ExpenseRepository;
import com.lmscrm.repository.TeacherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class TeacherService {

    private static final Logger log = LoggerFactory.getLogger(TeacherService.class);

    private final TeacherRepository teachers;
    private final ExpenseRepository expenses;
    private final CourseRepository courses;

    public TeacherService(TeacherRepository teachers, ExpenseRepository expenses, CourseRepository courses) {
        this.teachers = teachers;
        this.expenses = expenses;
        this.courses = courses;
    }

    public Teacher get(Long id) { return teachers.findById(id).orElseThrow(() -> new NotFoundException("Teacher")); }

    /** One row of the teachers list. */
    public record Row(Teacher teacher, List<Course> courses, BigDecimal due, BigDecimal paid) {
        public String dueColor() { return due.signum() > 0 ? "red" : "green"; }
    }

    public List<Row> rows() {
        return teachers.findAllByOrderByFullNameAsc().stream().map(this::row).toList();
    }

    public Row row(Teacher t) {
        List<Expense> pay = expenses.findByTeacherIdOrderByDueDateDesc(t.getId());
        return new Row(t, courses.findByTeacherIdOrderByTitleAsc(t.getId()),
                pay.stream().filter(e -> !e.isPaid()).map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add),
                pay.stream().filter(Expense::isPaid).map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Deletes a teacher but keeps their courses and pay history (detached). */
    @Transactional
    public void delete(Long id) {
        for (Course c : courses.findByTeacherIdOrderByTitleAsc(id)) { c.setTeacher(null); courses.save(c); }
        for (Expense e : expenses.findByTeacherIdOrderByDueDateDesc(id)) { e.setTeacher(null); expenses.save(e); }
        teachers.deleteById(id);
    }

    /**
     * Teacher pay used to be recorded with only a payee name. Turns each such name into a teacher record and links
     * the pay (and the course, when it has no teacher yet) to it. Safe to run again.
     */
    @Transactional
    public int linkTeacherPay() {
        int linked = 0;
        for (Expense e : expenses.findAll()) {
            if (e.getCategory() != ExpenseCategory.TEACHER || e.getTeacher() != null
                    || e.getPayee() == null || e.getPayee().isBlank()) continue;
            Teacher t = teachers.findFirstByFullNameIgnoreCase(e.getPayee().trim())
                    .orElseGet(() -> teachers.save(new Teacher(e.getPayee().trim())));
            e.setTeacher(t);
            expenses.save(e);
            if (e.getCourse() != null && e.getCourse().getTeacher() == null) {
                e.getCourse().setTeacher(t);
                courses.save(e.getCourse());
            }
            linked++;
        }
        if (linked > 0) log.info("Linked {} teacher payment(s) to teacher records", linked);
        return linked;
    }
}
