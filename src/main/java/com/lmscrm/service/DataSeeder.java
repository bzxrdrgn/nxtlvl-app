package com.lmscrm.service;

import com.lmscrm.config.SeedProperties;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final LmsService lms;
    private final LeadRepository leads;
    private final ExpenseRepository expenses;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final TeacherService teacherService;
    private LessonService lessonService;

    /** Set separately so the seeder's long constructor stays as it is. */
    @org.springframework.beans.factory.annotation.Autowired
    void setLessonService(LessonService lessonService) { this.lessonService = lessonService; }

    public DataSeeder(SeedProperties props, AppUserRepository users, CourseRepository courses,
                      EnrollmentRepository enrollments, GradeRepository grades, PaymentRepository payments,
                      AnnouncementRepository announcements, PasswordEncoder encoder,
                      PlatformTransactionManager txManager, LmsService lms, LeadRepository leads,
                      ExpenseRepository expenses, TeacherService teacherService) {
        this.teacherService = teacherService;
        this.lms = lms;
        this.leads = leads;
        this.expenses = expenses;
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
        try {
            teacherService.linkTeacherPay();
        } catch (RuntimeException e) {
            log.warn("Could not link teacher pay to teacher records: {}", e.getMessage());
        }
        if (props.demo()) {
            try {
                demoTeacherSignIn();
            } catch (RuntimeException e) {
                log.warn("Could not create the demo teacher sign-in: {}", e.getMessage());
            }
        }
    }

    /** Demo data only: Maria Lopez (teaches Java Fundamentals) signs in as maria@teacher.local / teacher123. */
    private void demoTeacherSignIn() {
        teacherService.findByName("Maria Lopez")
                .filter(t -> t.getAccount() == null && users.findByEmailIgnoreCase("maria@teacher.local").isEmpty())
                .ifPresent(t -> teacherService.createAccount(t, "maria@teacher.local", "teacher123"));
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
        LocalDate today = LocalDate.now();
        Course java = course("Java Fundamentals", "Variables, control flow, OOP and collections.", "299");
        Course spring = course("Spring Boot in Practice", "Build REST APIs and web apps with Spring Boot.", "449");
        Course sql = course("SQL for Analysts", "Queries, joins, aggregation and reporting.", "199");
        // Sold online with Finik QR (prices in som).
        java.setOnlinePrice(new BigDecimal("26000"));
        spring.setOnlinePrice(new BigDecimal("39000"));
        sql.setOnlinePrice(new BigDecimal("17500"));
        courses.saveAll(List.of(java, spring, sql));

        AppUser alice = student("Alice Johnson", "alice@student.local", StudentStatus.ACTIVE);
        AppUser bob = student("Bob Martinez", "bob@student.local", StudentStatus.ACTIVE);
        AppUser chen = student("Chen Wei", "chen@student.local", StudentStatus.PAUSED);
        AppUser eva = student("Eva Novak", "eva@student.local", StudentStatus.FINISHED);
        AppUser finn = student("Finn O'Brien", "finn@student.local", StudentStatus.CANCELLED);

        enroll(alice, java); enroll(alice, spring);
        enroll(bob, java); enroll(bob, sql);
        enroll(chen, sql);
        enroll(eva, java);
        enroll(finn, sql);

        // Java course structure: two sections with videos, a homework file, a reading and assignments.
        CourseSection basics = lms.addSection(java, "Week 1 · Getting started", "Install the JDK and write your first program.");
        CourseSection oop = lms.addSection(java, "Week 2 · Objects and classes", null);
        lms.addItem(basics, ContentType.VIDEO, "Java in 100 seconds", "A quick overview before we start.",
                "https://www.youtube.com/watch?v=l9AzO1FMgM8", null, null, null);
        lms.addItem(basics, ContentType.TEXT, "Setting up your computer",
                "1. Install JDK 21.\n2. Install IntelliJ IDEA Community.\n3. Create a new project and run Hello World.",
                null, null, null, null);
        ContentItem hw1 = lms.addItem(basics, ContentType.ASSIGNMENT, "Homework 1 · Hello, Java",
                "Write a program that asks for your name and greets you. Paste your code or attach the .java file.",
                null, null, today.minusDays(20), 100.0);
        lms.addItem(oop, ContentType.VIDEO, "Classes and objects", null, "https://youtu.be/IUqKuGNasdM", null, null, null);
        ContentItem hw2 = lms.addItem(oop, ContentType.ASSIGNMENT, "Homework 2 · Bank account class",
                "Model a bank account with deposit and withdraw methods.", null, null, today.plusDays(7), 50.0);

        CourseSection sqlBasics = lms.addSection(sql, "Module 1 · SELECT basics", null);
        ContentItem sqlQuiz = lms.addItem(sqlBasics, ContentType.ASSIGNMENT, "Quiz · Filtering rows",
                "Answer the five questions in the reading.", null, null, today.minusDays(5), 10.0);
        lms.addItem(sqlBasics, ContentType.ASSIGNMENT, "Final exam · Reporting queries",
                "Two hours, open notes. Bring your laptop.", null, null, today.plusDays(12), 100.0, true);

        // Weekly Java lessons: three already held (with attendance), five to come.
        LocalDate firstLesson = today.minusWeeks(3).with(DayOfWeek.TUESDAY);
        var javaLessons = lessonService.schedule(java, "Java class", firstLesson, LocalTime.of(18, 0),
                LocalTime.of(19, 30), "Room 2", null, 8);
        AttendanceStatus[][] marks = {
                {AttendanceStatus.PRESENT, AttendanceStatus.PRESENT, AttendanceStatus.PRESENT},
                {AttendanceStatus.PRESENT, AttendanceStatus.LATE, AttendanceStatus.ABSENT},
                {AttendanceStatus.PRESENT, AttendanceStatus.EXCUSED, AttendanceStatus.PRESENT}};
        AppUser[] javaStudents = {alice, bob, eva};
        for (int w = 0; w < 3; w++) {
            if (!javaLessons.get(w).getDate().isBefore(today)) break;
            Map<Long, String> st = new HashMap<>();
            for (int i = 0; i < javaStudents.length; i++) st.put(javaStudents[i].getId(), marks[w][i].name());
            lessonService.saveRegister(javaLessons.get(w), st, Map.of());
        }
        lessonService.schedule(sql, "SQL workshop", today.plusDays(2), LocalTime.of(10, 0), LocalTime.of(12, 0),
                "https://meet.example.com/sql", null, 4);

        lms.submit(alice, hw1, "System.out.println(\"Hello, \" + name);", null);
        lms.submit(bob, hw1, "My answer is attached in class.", null);
        lms.submit(alice, hw2, "class Account { double balance; }", null);
        lms.grade(hw1, alice, 94, "Clean and simple.");
        lms.grade(hw1, bob, 68, "Works, but read the input with Scanner.");
        lms.grade(hw1, eva, 85, null);
        lms.submit(chen, sqlQuiz, "1 B, 2 A, 3 D, 4 C, 5 A", null);

        grade(alice, java, basics, "Quiz 1", 92, today.minusMonths(3)); grade(alice, java, oop, "Midterm", 88, today.minusMonths(1));
        grade(alice, spring, null, "Project 1", 95, today.minusDays(10));
        grade(bob, java, basics, "Quiz 1", 71, today.minusMonths(3)); grade(bob, java, oop, "Midterm", 64, today.minusMonths(1));
        grade(bob, sql, sqlBasics, "Quiz 1", 80, today.minusMonths(2));
        grade(chen, sql, sqlBasics, "Quiz 1", 48, today.minusMonths(2)); grade(chen, sql, null, "Midterm", 55, today.minusDays(3));
        grade(eva, java, basics, "Quiz 1", 78, today.minusMonths(4)); grade(eva, java, oop, "Midterm", 83, today.minusMonths(1));

        pay(alice, java, "299", PaymentStatus.PAID, today.minusMonths(3), today.minusMonths(3));
        pay(alice, spring, "449", PaymentStatus.PAID, today.minusMonths(1), today.minusMonths(1).plusDays(2));
        pay(bob, java, "299", PaymentStatus.PAID, today.minusMonths(2), today.minusMonths(2));
        pay(bob, sql, "199", PaymentStatus.PENDING, today.plusDays(10), null);
        pay(chen, sql, "199", PaymentStatus.PENDING, today.minusDays(12), null);
        pay(eva, java, "299", PaymentStatus.PAID, today.minusMonths(5), today.minusMonths(5));
        Payment partial = pay(eva, spring, "449", PaymentStatus.PARTIAL, today.plusDays(20), today.minusDays(2));
        partial.setAmountPaid(new BigDecimal("200"));
        Payment refund = pay(finn, sql, "199", PaymentStatus.REFUND_DUE, today.minusMonths(1), today.minusMonths(1));
        refund.setNote("Cancelled after the first week; refund agreed.");

        expense(ExpenseCategory.TEACHER, "Maria Lopez", "Java Fundamentals, last month", java, "600", today.minusMonths(1), today.minusMonths(1));
        expense(ExpenseCategory.TEACHER, "Maria Lopez", "Java Fundamentals, this month", java, "600", today.plusDays(5), null);
        expense(ExpenseCategory.TEACHER, "Tom Becker", "SQL for Analysts", sql, "350", today.minusDays(3), null);
        expense(ExpenseCategory.RENT, "Office", "Monthly rent", null, "400", today.minusMonths(2), today.minusMonths(2));
        expense(ExpenseCategory.RENT, "Office", "Monthly rent", null, "400", today.minusMonths(1), today.minusMonths(1));
        expense(ExpenseCategory.MARKETING, "Instagram ads", "Autumn campaign", null, "150", today.minusDays(9), today.minusDays(9));

        lead("Grace Kim", "grace@example.com", "Instagram", java, LeadStage.TO_CONTACT, "Asked about evening classes.");
        lead("Hassan Ali", "hassan@example.com", "Referral from Alice", spring, LeadStage.REACHED, "Call back on Friday.");
        lead("Ivy Chen", "ivy@example.com", "Website", sql, LeadStage.SIGNED, "Signed for the spring intake.");
        lead("Jack Moore", null, "Walk-in", java, LeadStage.DISMISSED, "Too expensive for now.");
        lead("Kira Petrova", "kira@example.com", "Instagram", sql, LeadStage.TO_CONTACT, null);

        Announcement a = new Announcement();
        a.setTitle("Welcome to NXTLVL APP");
        a.setBody("Your course materials, videos, assignments and grades are all in one place now.");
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

    private void grade(AppUser s, Course c, CourseSection section, String what, double score, LocalDate on) {
        Grade g = new Grade();
        g.setStudent(s); g.setCourse(c); g.setSection(section); g.setAssessment(what); g.setScore(score); g.setMaxScore(100);
        g.setGradedOn(on);
        grades.save(g);
    }

    private Payment pay(AppUser s, Course c, String amount, PaymentStatus status, LocalDate due, LocalDate paidOn) {
        Payment p = new Payment();
        p.setStudent(s); p.setCourse(c); p.setAmount(new BigDecimal(amount));
        p.setStatus(status); p.setDueDate(due); p.setPaidOn(paidOn);
        p.setMethod(paidOn == null ? null : "Card");
        return payments.save(p);
    }

    private void expense(ExpenseCategory cat, String payee, String desc, Course c, String amount, LocalDate due, LocalDate paidOn) {
        Expense e = new Expense();
        e.setCategory(cat); e.setPayee(payee); e.setDescription(desc); e.setCourse(c);
        e.setAmount(new BigDecimal(amount)); e.setDueDate(due); e.setPaidOn(paidOn);
        expenses.save(e);
    }

    private void lead(String name, String email, String source, Course c, LeadStage stage, String notes) {
        Lead l = new Lead();
        l.setFullName(name); l.setEmail(email); l.setSource(source); l.setCourse(c); l.setStage(stage); l.setNotes(notes);
        leads.save(l);
    }
}
