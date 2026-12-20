package com.lmscrm.repository;

import com.lmscrm.domain.ContactNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContactNoteRepository extends JpaRepository<ContactNote, Long> {
    List<ContactNote> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    void deleteByStudentId(Long studentId);
}
