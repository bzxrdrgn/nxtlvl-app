package com.lmscrm.repository;

import com.lmscrm.domain.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {
    List<Course> findAllByOrderByTitleAsc();
    List<Course> findByTeacherIdOrderByTitleAsc(Long teacherId);

    /** Courses a teacher teaches or unlocked with the course key. */
    @Query("select distinct c from Course c left join c.teacher t left join c.editors e "
            + "where t.id = :teacherId or e.id = :teacherId order by c.title")
    List<Course> findEditableBy(@Param("teacherId") Long teacherId);
}
