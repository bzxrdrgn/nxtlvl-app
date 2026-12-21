package com.lmscrm.repository;

import com.lmscrm.domain.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    List<Lesson> findByCourseIdOrderByDateAscStartTimeAsc(Long courseId);
    List<Lesson> findByDateBetweenOrderByDateAscStartTimeAsc(LocalDate from, LocalDate to);
    List<Lesson> findByCourseIdInAndDateBetweenOrderByDateAscStartTimeAsc(Collection<Long> courseIds, LocalDate from, LocalDate to);
    void deleteByCourseId(Long courseId);
}
