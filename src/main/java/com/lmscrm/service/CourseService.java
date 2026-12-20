package com.lmscrm.service;

import com.lmscrm.domain.Course;
import com.lmscrm.domain.Material;
import com.lmscrm.domain.Payment;
import com.lmscrm.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CourseService {

    private final CourseRepository courses;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final AnnouncementRepository announcements;
    private final StorageService storage;

    public CourseService(CourseRepository courses, MaterialRepository materials, EnrollmentRepository enrollments,
                         GradeRepository grades, PaymentRepository payments, AnnouncementRepository announcements,
                         StorageService storage) {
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
    public Material upload(Long courseId, String title, String description, MultipartFile file) {
        Course c = get(courseId);
        Material m = new Material();
        m.setCourse(c);
        m.setStoredFileName(storage.store(file));
        m.setOriginalFileName(file.getOriginalFilename());
        m.setContentType(file.getContentType());
        m.setSizeBytes(file.getSize());
        m.setTitle(title == null || title.isBlank() ? file.getOriginalFilename() : title);
        m.setDescription(description);
        return materials.save(m);
    }

    /** Records a material whose bytes the browser already uploaded straight to object storage. */
    @Transactional
    public Material completeDirectUpload(Long courseId, String storedName, String originalFileName, String contentType,
                                         String title, String description) {
        Course c = get(courseId);
        if (!StorageService.isValidStoredName(storedName)) throw new IllegalArgumentException("Upload failed, please try again.");
        long size = storage.sizeOf(storedName);
        if (size < 0) throw new IllegalArgumentException("The file did not finish uploading, please try again.");
        Material m = new Material();
        m.setCourse(c);
        m.setStoredFileName(storedName);
        m.setOriginalFileName(originalFileName);
        m.setContentType(contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType);
        m.setSizeBytes(size);
        m.setTitle(title == null || title.isBlank() ? originalFileName : title);
        m.setDescription(description);
        return materials.save(m);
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
        materials.findByCourseIdOrderByUploadedAtDesc(courseId).forEach(m -> deleteMaterial(m.getId()));
        grades.deleteByCourseId(courseId);
        enrollments.deleteByCourseId(courseId);
        announcements.deleteByCourseId(courseId);
        // Keep payment history but detach it from the deleted course.
        for (Payment p : payments.findAll()) {
            if (p.getCourse() != null && p.getCourse().getId().equals(courseId)) p.setCourse(null);
        }
        courses.delete(c);
    }
}
