package com.lmscrm.repository;

import com.lmscrm.domain.Grade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    List<Grade> findByStudentIdOrderByGradedOnDesc(Long studentId);
    List<Grade> findByCourseIdOrderByGradedOnDesc(Long courseId);
    List<Grade> findAllByOrderByGradedOnDesc();
    void deleteByCourseId(Long courseId);
    void deleteByStudentId(Long studentId);
}
