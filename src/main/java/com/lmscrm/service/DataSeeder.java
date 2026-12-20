package com.lmscrm.service;

import com.lmscrm.config.SeedProperties;
import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Creates the first admin on an empty database, plus optional demo data. */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final SeedProperties props;
    private final AppUserRepository users;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final AnnouncementRepository announcements;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;

    public DataSeeder(SeedProperties props, AppUserRepository users, CourseRepository courses,
                      EnrollmentRepository enrollments, GradeRepository grades, PaymentRepository payments,
                      AnnouncementRepository announcements, PasswordEncoder encoder,
                      PlatformTransactionManager txManager) {
        this.tx = new TransactionTemplate(txManager);
        this.props = props;
        this.users = users;
        this.courses = courses;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.announcements = announcements;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            tx.executeWithoutResult(status -> seed());
        } catch (DataIntegrityViolationException e) {
            // Several app instances can start at once on a fresh database (as on Vercel); another one seeded it first.
            log.info("Database was seeded by another instance");
        }
    }

    private void seed() {
        if (users.count() > 0) return;

        AppUser admin = new AppUser();
        admin.setFullName("Administrator");
        admin.setEmail(props.adminEmail());
        admin.setPasswordHash(encoder.encode(props.adminPassword()));
        admin.setRole(Role.ADMIN);
        admin.setStatus(null);
        users.save(admin);
        log.warn("Created admin account {} - change its password after first sign-in.", props.adminEmail());

        if (props.demo()) seedDemo();
    }

    private void seedDemo() {
        Course java = course("Java Fundamentals", "Variables, control flow, OOP and collections.", "299");
        Course spring = course("Spring Boot in Practice", "Build REST APIs and web apps with Spring Boot.", "449");
        Course sql = course("SQL for Analysts", "Queries, joins, aggregation and reporting.", "199");

        AppUser alice = student("Alice Johnson", "alice@student.local", StudentStatus.ACTIVE);
        AppUser bob = student("Bob Martinez", "bob@student.local", StudentStatus.ACTIVE);
        AppUser chen = student("Chen Wei", "chen@student.local", StudentStatus.PAUSED);
        student("Dana Smith", "dana@student.local", StudentStatus.LEAD);

        enroll(alice, java); enroll(alice, spring);
        enroll(bob, java); enroll(bob, sql);
        enroll(chen, sql);

        grade(alice, java, "Quiz 1", 92); grade(alice, java, "Midterm", 88); grade(alice, spring, "Project 1", 95);
        grade(bob, java, "Quiz 1", 71); grade(bob, java, "Midterm", 64); grade(bob, sql, "Quiz 1", 80);
        grade(chen, sql, "Quiz 1", 48); grade(chen, sql, "Midterm", 55);

        LocalDate today = LocalDate.now();
        pay(alice, java, "299", PaymentStatus.PAID, today.minusMonths(3), today.minusMonths(3));
        pay(alice, spring, "449", PaymentStatus.PAID, today.minusMonths(1), today.minusMonths(1).plusDays(2));
        pay(bob, java, "299", PaymentStatus.PAID, today.minusMonths(2), today.minusMonths(2));
        pay(bob, sql, "199", PaymentStatus.PENDING, today.plusDays(10), null);
        pay(chen, sql, "199", PaymentStatus.PENDING, today.minusDays(12), null);

        Announcement a = new Announcement();
        a.setTitle("Welcome to NXTLVL APP");
        a.setBody("Your course materials, grades and payments are all in one place now.");
        announcements.save(a);
    }

    private Course course(String title, String desc, String price) {
        Course c = new Course();
        c.setTitle(title);
        c.setDescription(desc);
        c.setPrice(new BigDecimal(price));
        return courses.save(c);
    }

    private AppUser student(String name, String email, StudentStatus status) {
        AppUser u = new AppUser();
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode("student123"));
        u.setStatus(status);
        return users.save(u);
    }

    private void enroll(AppUser s, Course c) { enrollments.save(new Enrollment(s, c)); }

    private void grade(AppUser s, Course c, String what, double score) {
        Grade g = new Grade();
        g.setStudent(s); g.setCourse(c); g.setAssessment(what); g.setScore(score); g.setMaxScore(100);
        grades.save(g);
    }

    private void pay(AppUser s, Course c, String amount, PaymentStatus status, LocalDate due, LocalDate paidOn) {
        Payment p = new Payment();
        p.setStudent(s); p.setCourse(c); p.setAmount(new BigDecimal(amount));
        p.setStatus(status); p.setDueDate(due); p.setPaidOn(paidOn);
        p.setMethod(paidOn == null ? null : "Card");
        payments.save(p);
    }
}
