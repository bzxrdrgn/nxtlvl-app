package com.lmscrm.repository;

import com.lmscrm.domain.ContentItem;
import com.lmscrm.domain.ContentType;
import com.lmscrm.domain.Material;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ContentItemRepository extends JpaRepository<ContentItem, Long> {
    List<ContentItem> findBySectionIdOrderByPositionAscIdAsc(Long sectionId);
    List<ContentItem> findBySectionCourseIdOrderBySectionPositionAscPositionAscIdAsc(Long courseId);
    List<ContentItem> findByTypeAndSectionCourseIdIn(ContentType type, Collection<Long> courseIds);
    List<ContentItem> findByType(ContentType type);
    List<ContentItem> findByMaterial(Material material);
    boolean existsByMaterialId(Long materialId);
}
