package com.lmscrm.repository;

import com.lmscrm.domain.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {
    List<Teacher> findAllByOrderByFullNameAsc();
    Optional<Teacher> findFirstByFullNameIgnoreCase(String fullName);
    Optional<Teacher> findByAccountId(Long accountId);
}
