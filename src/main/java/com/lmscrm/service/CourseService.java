package com.lmscrm.service;

import com.lmscrm.domain.Course;
import com.lmscrm.domain.Material;
import com.lmscrm.domain.Payment;
import com.lmscrm.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseService {

    private final CourseRepository courses;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final AttendanceRepository attendance;
    private final LessonRepository lessons;
    private final PaymentRepository payments;
    private final AnnouncementRepository announcements;
    private final StorageService storage;
    private final LmsService lms;
    private final LeadRepository leads;
    private final ExpenseRepository expenses;
    private final OnlinePaymentRepository onlinePayments;

    public CourseService(CourseRepository courses, MaterialRepository materials, EnrollmentRepository enrollments,
                         GradeRepository grades, PaymentRepository payments, AnnouncementRepository announcements,
                         StorageService storage, LmsService lms, LeadRepository leads, ExpenseRepository expenses, AttendanceRepository attendance, LessonRepository lessons,
                         OnlinePaymentRepository onlinePayments) {
        this.onlinePayments = onlinePayments;
        this.attendance = attendance;
        this.lessons = lessons;
        this.lms = lms;
        this.leads = leads;
        this.expenses = expenses;
        this.courses = courses;
        this.materials = materials;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.announcements = announcements;
        this.storage = storage;
    }

    public Course get(Long id) {
        return courses.findById(id).orElseThrow(() -> new NotFoundException("Course"));
    }

    @Transactional
    public void deleteMaterial(Long materialId) {
        materials.findById(materialId).ifPresent(m -> {
            storage.delete(m.getStoredFileName());
            materials.delete(m);
        });
    }

    @Transactional
    public void delete(Long courseId) {
        Course c = get(courseId);
        attendance.deleteByCourseId(courseId);
        lessons.deleteByCourseId(courseId);
        lms.deleteCourseContent(courseId);
        materials.findByCourseIdOrderByUploadedAtDesc(courseId).forEach(m -> deleteMaterial(m.getId()));
        grades.deleteByCourseId(courseId);
        enrollments.deleteByCourseId(courseId);
        onlinePayments.deleteByCourseId(courseId);
        announcements.deleteByCourseId(courseId);
        // Keep payment history but detach it from the deleted course.
        for (Payment p : payments.findAll()) {
            if (p.getCourse() != null && p.getCourse().getId().equals(courseId)) p.setCourse(null);
        }
        for (var l : leads.findAll()) {
            if (l.getCourse() != null && l.getCourse().getId().equals(courseId)) l.setCourse(null);
        }
        for (var x : expenses.findAll()) {
            if (x.getCourse() != null && x.getCourse().getId().equals(courseId)) x.setCourse(null);
        }
        courses.delete(c);
    }
}
