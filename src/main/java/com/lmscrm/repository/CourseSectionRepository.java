package com.lmscrm.repository;

import com.lmscrm.domain.CourseSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseSectionRepository extends JpaRepository<CourseSection, Long> {
    List<CourseSection> findByCourseIdOrderByPositionAscIdAsc(Long courseId);
}
