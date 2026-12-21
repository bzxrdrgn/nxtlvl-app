package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.ExpenseRepository;
import com.lmscrm.repository.TeacherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public TeacherService(TeacherRepository teachers, ExpenseRepository expenses, CourseRepository courses,
                          AppUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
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
        Teacher t = get(id);
        AppUser account = t.getAccount();
        for (Course c : courses.findEditableBy(id)) {
            if (c.getTeacher() != null && c.getTeacher().getId().equals(id)) c.setTeacher(null);
            c.getEditors().removeIf(e -> e.getId().equals(id));
            courses.save(c);
        }
        for (Expense e : expenses.findByTeacherIdOrderByDueDateDesc(id)) { e.setTeacher(null); expenses.save(e); }
        teachers.delete(t);
        teachers.flush();
        if (account != null) users.delete(account);
    }

    public java.util.Optional<Teacher> findByName(String name) { return teachers.findFirstByFullNameIgnoreCase(name); }

    public static final int MIN_PASSWORD = 8;

    /**
     * Gives the teacher a sign-in (role TEACHER) for the teacher portal. Returns an error message, or null when done.
     */
    @Transactional
    public String createAccount(Teacher t, String email, String password) {
        if (t.getAccount() != null) return t.getFullName() + " already has a sign-in.";
        String e = email == null ? "" : email.trim().toLowerCase();
        if (!e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return "Please enter a valid email address.";
        if (users.findByEmailIgnoreCase(e).isPresent()) return "Another account already uses " + e + ".";
        if (password == null || password.length() < MIN_PASSWORD)
            return "The password must be at least " + MIN_PASSWORD + " characters.";
        AppUser u = new AppUser();
        u.setFullName(t.getFullName());
        u.setEmail(e);
        u.setRole(Role.TEACHER);
        u.setStatus(null);
        u.setPasswordHash(encoder.encode(password));
        u.setEnabled(true);
        t.setAccount(users.save(u));
        if (t.getEmail() == null || t.getEmail().isBlank()) t.setEmail(e);
        teachers.save(t);
        return null;
    }

    /** Sets a new password on the teacher's sign-in. Returns an error message, or null when done. */
    @Transactional
    public String resetPassword(Teacher t, String password) {
        if (t.getAccount() == null) return t.getFullName() + " has no sign-in yet.";
        if (password == null || password.length() < MIN_PASSWORD)
            return "The password must be at least " + MIN_PASSWORD + " characters.";
        AppUser u = t.getAccount();
        u.setPasswordHash(encoder.encode(password));
        users.save(u);
        return null;
    }

    /** Lets the teacher sign in, or stops them. */
    @Transactional
    public void setSignInEnabled(Teacher t, boolean enabled) {
        if (t.getAccount() == null) return;
        t.getAccount().setEnabled(enabled);
        users.save(t.getAccount());
    }

    /** Removes the sign-in; the teacher record, courses and pay stay. */
    @Transactional
    public void removeAccount(Teacher t) {
        AppUser u = t.getAccount();
        if (u == null) return;
        t.setAccount(null);
        teachers.saveAndFlush(t);
        users.delete(u);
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
