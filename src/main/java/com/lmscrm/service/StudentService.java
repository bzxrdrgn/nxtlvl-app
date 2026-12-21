package com.lmscrm.service;

import com.lmscrm.domain.AppUser;
import com.lmscrm.domain.Role;
import com.lmscrm.repository.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final AttendanceRepository attendance;
    private final OnlinePaymentRepository onlinePayments;
    private final PaymentRepository payments;
    private final ContactNoteRepository notes;
    private final PasswordEncoder encoder;
    private final LmsService lms;
    private final LeadRepository leads;

    public StudentService(AppUserRepository users, EnrollmentRepository enrollments, GradeRepository grades,
                          PaymentRepository payments, ContactNoteRepository notes, PasswordEncoder encoder,
                          LmsService lms, LeadRepository leads, AttendanceRepository attendance,
                          OnlinePaymentRepository onlinePayments) {
        this.onlinePayments = onlinePayments;
        this.attendance = attendance;
        this.lms = lms;
        this.leads = leads;
        this.users = users;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.notes = notes;
        this.encoder = encoder;
    }

    public AppUser get(Long id) {
        return users.findById(id).filter(u -> u.getRole() == Role.STUDENT)
                .orElseThrow(() -> new NotFoundException("Student"));
    }

    /** Creates or updates a student. A blank password on update keeps the current one. */
    @Transactional
    public AppUser save(AppUser form, String rawPassword) {
        AppUser target = form.getId() == null ? new AppUser() : get(form.getId());
        users.findByEmailIgnoreCase(form.getEmail())
                .filter(other -> !other.getId().equals(target.getId()))
                .ifPresent(other -> { throw new IllegalArgumentException("Another account already uses " + form.getEmail()); });

        target.setFullName(form.getFullName());
        target.setEmail(form.getEmail());
        target.setPhone(form.getPhone());
        target.setAddress(form.getAddress());
        target.setDateOfBirth(form.getDateOfBirth());
        target.setStatus(form.getStatus());
        target.setNotes(form.getNotes());
        target.setEnabled(form.isEnabled());
        target.setRole(Role.STUDENT);

        if (rawPassword != null && !rawPassword.isBlank()) {
            if (rawPassword.length() < 6) throw new IllegalArgumentException("Password must be at least 6 characters.");
            target.setPasswordHash(encoder.encode(rawPassword));
        } else if (target.getPasswordHash() == null) {
            throw new IllegalArgumentException("Set a password so the student can sign in.");
        }
        return users.save(target);
    }

    @Transactional
    public void delete(Long id) {
        AppUser s = get(id);
        lms.deleteSubmissionsOf(id);
        for (var l : leads.findAll()) {
            if (l.getStudent() != null && l.getStudent().getId().equals(id)) l.setStudent(null);
        }
        attendance.deleteByStudentId(id);
        grades.deleteByStudentId(id);
        onlinePayments.deleteByStudentId(id);
        payments.deleteByStudentId(id);
        enrollments.deleteByStudentId(id);
        notes.deleteByStudentId(id);
        users.delete(s);
    }
}
