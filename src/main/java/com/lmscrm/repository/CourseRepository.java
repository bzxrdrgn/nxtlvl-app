package com.lmscrm.repository;

import com.lmscrm.domain.Course;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {
    List<Course> findAllByOrderByTitleAsc();
    List<Course> findByTeacherIdOrderByTitleAsc(Long teacherId);
}
