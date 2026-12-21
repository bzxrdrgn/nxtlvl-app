package com.lmscrm.repository;

import com.lmscrm.domain.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    List<Attendance> findByLessonId(Long lessonId);
    List<Attendance> findByLessonCourseId(Long courseId);
    List<Attendance> findByStudentIdAndLessonCourseId(Long studentId, Long courseId);
    List<Attendance> findByStudentId(Long studentId);

    @Modifying
    @Query("delete from Attendance a where a.lesson.id = :lessonId")
    void deleteByLessonId(@Param("lessonId") Long lessonId);

    @Modifying
    @Query("delete from Attendance a where a.lesson.id in (select l.id from Lesson l where l.course.id = :courseId)")
    void deleteByCourseId(@Param("courseId") Long courseId);

    @Modifying
    @Query("delete from Attendance a where a.student.id = :studentId")
    void deleteByStudentId(@Param("studentId") Long studentId);
}
