package com.lmscrm.repository;

import com.lmscrm.domain.Material;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaterialRepository extends JpaRepository<Material, Long> {
    List<Material> findByCourseIdOrderByUploadedAtDesc(Long courseId);
    long countByCourseId(Long courseId);
}
