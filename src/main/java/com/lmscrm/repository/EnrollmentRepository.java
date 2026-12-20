package com.lmscrm.repository;

import com.lmscrm.domain.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    List<Enrollment> findByStudentIdOrderByEnrolledAtDesc(Long studentId);
    List<Enrollment> findByCourseIdOrderByStudentFullNameAsc(Long courseId);
    boolean existsByStudentIdAndCourseId(Long studentId, Long courseId);
    Optional<Enrollment> findByStudentIdAndCourseId(Long studentId, Long courseId);
    long countByCourseId(Long courseId);
    void deleteByCourseId(Long courseId);
    void deleteByStudentId(Long studentId);
}
