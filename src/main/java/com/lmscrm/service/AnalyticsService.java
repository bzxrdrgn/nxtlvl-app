package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Calculations behind the business dashboard and student performance views. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final CourseRepository courses;

    public AnalyticsService(AppUserRepository users, EnrollmentRepository enrollments, GradeRepository grades,
                            PaymentRepository payments, CourseRepository courses) {
        this.users = users;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.courses = courses;
    }

    public StudentSummary summarize(AppUser s) {
        List<Grade> g = grades.findByStudentIdOrderByGradedOnDesc(s.getId());
        List<Payment> p = payments.findByStudentIdOrderByDueDateDesc(s.getId());
        Double avg = g.isEmpty() ? null : round1(g.stream().mapToDouble(Grade::getPercent).average().orElse(0));
        BigDecimal paid = sum(p.stream().filter(x -> x.getStatus() == PaymentStatus.PAID));
        BigDecimal outstanding = sum(p.stream().filter(x -> x.getStatus() == PaymentStatus.PENDING || x.getStatus() == PaymentStatus.OVERDUE));
        int overdue = (int) p.stream().filter(Payment::isEffectivelyOverdue).count();
        int courseCount = enrollments.findByStudentIdOrderByEnrolledAtDesc(s.getId()).size();
        return new StudentSummary(s, courseCount, g.size(), avg, paid, outstanding, overdue);
    }

    public List<StudentSummary> allStudentSummaries() {
        return users.findByRoleOrderByFullNameAsc(Role.STUDENT).stream().map(this::summarize).toList();
    }

    public Dashboard dashboard() {
        List<StudentSummary> rows = allStudentSummaries();
        List<Payment> all = payments.findAll();
        List<Grade> allGrades = grades.findAll();

        BigDecimal revenue = sum(all.stream().filter(p -> p.getStatus() == PaymentStatus.PAID));
        BigDecimal outstanding = sum(all.stream().filter(p -> p.getStatus() == PaymentStatus.PENDING || p.getStatus() == PaymentStatus.OVERDUE));
        long overdue = all.stream().filter(Payment::isEffectivelyOverdue).count();
        Double avg = allGrades.isEmpty() ? null : round1(allGrades.stream().mapToDouble(Grade::getPercent).average().orElse(0));

        // Revenue for the last 6 months, oldest first.
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM yyyy");
        YearMonth now = YearMonth.now();
        LinkedHashMap<String, BigDecimal> monthly = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = now.minusMonths(i);
            monthly.put(ym.format(fmt), sum(all.stream().filter(p -> p.getStatus() == PaymentStatus.PAID
                    && p.getPaidOn() != null && YearMonth.from(p.getPaidOn()).equals(ym))));
        }

        // Average grade per course.
        Map<String, Double> byCourse = allGrades.stream().collect(Collectors.groupingBy(
                g -> g.getCourse().getTitle(), TreeMap::new,
                Collectors.averagingDouble(Grade::getPercent)));
        byCourse.replaceAll((k, v) -> round1(v));

        List<StudentSummary> atRisk = rows.stream().filter(StudentSummary::atRisk).toList();

        return new Dashboard(
                users.countByRole(Role.STUDENT),
                users.countByRoleAndStatus(Role.STUDENT, StudentStatus.ACTIVE),
                users.countByRoleAndStatus(Role.STUDENT, StudentStatus.LEAD),
                courses.count(),
                revenue, outstanding, overdue, avg, monthly, byCourse, atRisk);
    }

    public record Dashboard(long students, long activeStudents, long leads, long courses,
                            BigDecimal revenue, BigDecimal outstanding, long overduePayments,
                            Double averageGrade, Map<String, BigDecimal> monthlyRevenue,
                            Map<String, Double> averageByCourse, List<StudentSummary> atRisk) {

        public BigDecimal maxMonthly() {
            return monthlyRevenue.values().stream().max(Comparator.naturalOrder())
                    .filter(v -> v.signum() > 0).orElse(BigDecimal.ONE);
        }

        public String averageGradeLabel() {
            return averageGrade == null ? "–" : String.format("%.1f%%", averageGrade);
        }
    }

    private static BigDecimal sum(java.util.stream.Stream<Payment> s) {
        return s.map(Payment::getAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static double round1(double v) { return Math.round(v * 10) / 10.0; }

    /** Payments that are pending and past due get flagged as overdue. Returns how many changed. */
    @Transactional
    public int markOverduePayments() {
        int n = 0;
        for (Payment p : payments.findAll()) {
            if (p.getStatus() == PaymentStatus.PENDING && p.getDueDate() != null && p.getDueDate().isBefore(LocalDate.now())) {
                p.setStatus(PaymentStatus.OVERDUE);
                n++;
            }
        }
        return n;
    }
}
