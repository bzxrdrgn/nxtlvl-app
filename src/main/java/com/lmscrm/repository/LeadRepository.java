package com.lmscrm.repository;

import com.lmscrm.domain.Lead;
import com.lmscrm.domain.LeadStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeadRepository extends JpaRepository<Lead, Long> {
    List<Lead> findAllByOrderByStageChangedAtDesc();
    List<Lead> findByStageOrderByStageChangedAtDesc(LeadStage stage);
    long countByStage(LeadStage stage);
}
