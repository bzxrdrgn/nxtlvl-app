package com.lmscrm.repository;

import com.lmscrm.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByStudentIdOrderByDueDateDesc(Long studentId);
    List<Payment> findAllByOrderByDueDateDesc();
    void deleteByStudentId(Long studentId);
}
