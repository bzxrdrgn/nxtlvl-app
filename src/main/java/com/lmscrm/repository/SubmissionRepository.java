package com.lmscrm.repository;

import com.lmscrm.domain.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    List<Submission> findByItemIdOrderBySubmittedAtAsc(Long itemId);
    Optional<Submission> findByItemIdAndStudentId(Long itemId, Long studentId);
    List<Submission> findByStudentId(Long studentId);
    List<Submission> findByGradeIsNullOrderBySubmittedAtAsc();
    long countByGradeIsNull();
    long countByItemId(Long itemId);
    boolean existsByStoredFileName(String storedFileName);
}
