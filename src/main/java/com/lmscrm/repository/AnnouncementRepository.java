package com.lmscrm.repository;

import com.lmscrm.domain.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {
    List<Announcement> findAllByOrderByPostedAtDesc();

    @Query("select a from Announcement a where a.course is null or a.course.id in :courseIds order by a.postedAt desc")
    List<Announcement> findForCourses(@Param("courseIds") Collection<Long> courseIds);

    void deleteByCourseId(Long courseId);
}
