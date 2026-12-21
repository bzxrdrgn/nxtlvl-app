package com.lmscrm.repository;

import com.lmscrm.domain.OnlinePayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface OnlinePaymentRepository extends JpaRepository<OnlinePayment, String> {
    List<OnlinePayment> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    boolean existsByTransactionId(String transactionId);

    @Modifying
    @Transactional
    @Query("delete from OnlinePayment o where o.student.id = :studentId")
    void deleteByStudentId(@Param("studentId") Long studentId);

    @Modifying
    @Transactional
    @Query("delete from OnlinePayment o where o.course.id = :courseId")
    void deleteByCourseId(@Param("courseId") Long courseId);

    @Modifying
    @Transactional
    @Query("update OnlinePayment o set o.payment = null where o.payment.id = :paymentId")
    void unlinkPayment(@Param("paymentId") Long paymentId);
}
