package com.lmscrm.repository;

import com.lmscrm.domain.Expense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {
    List<Expense> findAllByOrderByDueDateDescIdDesc();
    List<Expense> findByTeacherIdOrderByDueDateDesc(Long teacherId);
}
