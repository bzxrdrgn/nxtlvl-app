package com.lmscrm.repository;

import com.lmscrm.domain.Material;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaterialRepository extends JpaRepository<Material, Long> {
    List<Material> findByCourseIdOrderByUploadedAtDesc(Long courseId);
    long countByCourseId(Long courseId);
    boolean existsByStoredFileName(String storedFileName);

    /** Course files that are not part of a section (uploaded before sections existed). */
    @org.springframework.data.jpa.repository.Query(
            "select m from Material m where m.course.id = :courseId and not exists (select i from ContentItem i where i.material = m) order by m.uploadedAt desc")
    List<Material> findLooseByCourseId(@org.springframework.data.repository.query.Param("courseId") Long courseId);
}
