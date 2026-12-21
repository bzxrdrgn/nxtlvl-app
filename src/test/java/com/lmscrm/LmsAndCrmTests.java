package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.AnalyticsService;
import com.lmscrm.service.Period;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LmsAndCrmTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired CourseSectionRepository sections;
    @Autowired ContentItemRepository items;
    @Autowired SubmissionRepository submissions;
    @Autowired GradeRepository grades;
    @Autowired AppUserRepository users;
    @Autowired LeadRepository leads;
    @Autowired EnrollmentRepository enrollments;
    @Autowired PaymentRepository payments;
    @Autowired AnalyticsService analytics;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");

    static RequestPostProcessor student(String email) { return user(email).roles("STUDENT"); }

    Course course(String title) {
        return courses.findAll().stream().filter(c -> c.getTitle().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void youtubeLinksOfEveryShapeAreRecognised() {
        String id = "l9AzO1FMgM8";
        for (String url : new String[]{id, "https://www.youtube.com/watch?v=" + id, "https://youtube.com/watch?feature=share&v=" + id,
                "https://youtu.be/" + id + "?t=30", "https://www.youtube.com/shorts/" + id, "https://www.youtube.com/embed/" + id,
                "https://m.youtube.com/watch?v=" + id, "https://www.youtube.com/live/" + id}) {
            assertThat(ContentItem.parseYoutubeId(url)).as(url).isEqualTo(id);
        }
        assertThat(ContentItem.parseYoutubeId("https://vimeo.com/123")).isNull();
        assertThat(ContentItem.parseYoutubeId("<script>")).isNull();
    }

    @Test
    void adminBuildsACourseAndAStudentHandsInAndIsGraded() throws Exception {
        Course sql = course("SQL for Analysts");
        mvc.perform(post("/admin/courses/{id}/sections", sql.getId()).with(csrf()).with(ADMIN).param("title", "Module 9 · Joins"))
                .andExpect(status().is3xxRedirection());
        CourseSection sec = sections.findByCourseIdOrderByPositionAscIdAsc(sql.getId()).getLast();
        assertThat(sec.getTitle()).isEqualTo("Module 9 · Joins");

        mvc.perform(post("/admin/sections/{id}/items", sec.getId()).with(csrf()).with(ADMIN)
                .param("type", "VIDEO").param("title", "Joins explained").param("youtube", "https://youtu.be/9yeOJ0ZMUYw"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/sections/{id}/items", sec.getId()).with(csrf()).with(ADMIN)
                .param("type", "VIDEO").param("title", "Bad").param("youtube", "not a link"))
                .andExpect(flash().attribute("error", containsString("YouTube")));
        mvc.perform(multipart("/admin/sections/{id}/items", sec.getId())
                        .file(new MockMultipartFile("file", "joins.pdf", "application/pdf", "HOMEWORK".getBytes()))
                        .param("type", "ASSIGNMENT").param("title", "Joins homework").param("maxScore", "20")
                        .param("dueDate", LocalDate.now().plusDays(3).toString()).with(csrf()).with(ADMIN))
                .andExpect(status().is3xxRedirection());
        ContentItem hw = items.findBySectionIdOrderByPositionAscIdAsc(sec.getId()).stream()
                .filter(ContentItem::isAssignment).findFirst().orElseThrow();
        assertThat(hw.getMaterial()).isNotNull();

        // Bob is enrolled in SQL; Alice is not.
        mvc.perform(get("/student/items/{id}", hw.getId()).with(student("alice@student.local"))).andExpect(status().isNotFound());
        mvc.perform(get("/student/items/{id}", hw.getId()).with(student("bob@student.local")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Joins homework")));
        mvc.perform(get("/student/materials/{id}/download", hw.getMaterial().getId()).with(student("bob@student.local")))
                .andExpect(content().bytes("HOMEWORK".getBytes()));

        mvc.perform(multipart("/student/items/{id}/submit", hw.getId())
                        .file(new MockMultipartFile("file", "answer.sql", "text/plain", "select 1".getBytes()))
                        .param("answer", "See attached").with(csrf()).with(student("bob@student.local")))
                .andExpect(status().is3xxRedirection());
        AppUser bob = users.findByEmailIgnoreCase("bob@student.local").orElseThrow();
        Submission sub = submissions.findByItemIdAndStudentId(hw.getId(), bob.getId()).orElseThrow();
        assertThat(sub.getOriginalFileName()).isEqualTo("answer.sql");

        // Other students can't read Bob's file; Bob and admins can.
        mvc.perform(get("/student/submissions/{id}/file", sub.getId()).with(student("chen@student.local"))).andExpect(status().isNotFound());
        mvc.perform(get("/student/submissions/{id}/file", sub.getId()).with(student("bob@student.local"))).andExpect(content().bytes("select 1".getBytes()));
        mvc.perform(get("/admin/submissions/{id}/file", sub.getId()).with(ADMIN)).andExpect(content().bytes("select 1".getBytes()));
        mvc.perform(get("/admin/submissions").with(ADMIN)).andExpect(content().string(containsString("Joins homework")));
        mvc.perform(get("/admin/items/{id}", hw.getId()).with(ADMIN)).andExpect(status().isOk()).andExpect(content().string(containsString("Bob Martinez")));

        mvc.perform(post("/admin/items/{id}/grade", hw.getId()).with(csrf()).with(ADMIN)
                .param("studentId", bob.getId().toString()).param("score", "25")).andExpect(flash().attribute("error", containsString("between 0 and 20")));
        mvc.perform(post("/admin/items/{id}/grade", hw.getId()).with(csrf()).with(ADMIN)
                .param("studentId", bob.getId().toString()).param("score", "11").param("feedback", "Check the LEFT JOIN"))
                .andExpect(status().is3xxRedirection());
        Grade g = grades.findByItemId(hw.getId()).getFirst();
        assertThat(g.getPercent()).isEqualTo(55.0);
        assertThat(g.getBand()).isEqualTo(GradeBand.POOR);
        assertThat(g.getSection().getId()).isEqualTo(sec.getId());
        assertThat(submissions.findById(sub.getId()).orElseThrow().getGrade()).isNotNull();

        mvc.perform(get("/student/items/{id}", hw.getId()).with(student("bob@student.local")))
                .andExpect(content().string(containsString("Check the LEFT JOIN"))).andExpect(content().string(containsString("c-red")));
        // Graded work can't be replaced.
        mvc.perform(post("/student/items/{id}/submit", hw.getId()).param("answer", "new").with(csrf()).with(student("bob@student.local")))
                .andExpect(flash().attribute("error", containsString("already been graded")));

        // Performance by section shows the new grade.
        var perf = analytics.performance(null, sql.getId(), sec.getId());
        assertThat(perf.gradeCount()).isEqualTo(1);
        assertThat(perf.byTest().getFirst().average()).isEqualTo(55.0);

        // Deleting the section keeps the grade but drops the hand-in.
        mvc.perform(post("/admin/sections/{id}/delete", sec.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(submissions.findById(sub.getId())).isEmpty();
        assertThat(grades.findById(g.getId())).isPresent();
    }

    @Test
    void signedLeadBecomesAnEnrolledStudent() throws Exception {
        Course spring = course("Spring Boot in Practice");
        Lead l = new Lead();
        l.setFullName("Nina Lead");
        l.setEmail("nina@example.com");
        l.setCourse(spring);
        l = leads.save(l);
        mvc.perform(post("/admin/leads/{id}/stage", l.getId()).param("stage", "REACHED").with(csrf()).with(ADMIN));
        assertThat(leads.findById(l.getId()).orElseThrow().getStage()).isEqualTo(LeadStage.REACHED);
        // Drag and drop on the board saves without a page reload.
        mvc.perform(post("/admin/leads/{id}/stage", l.getId()).param("stage", "DISMISSED").header("X-Requested-With", "fetch")
                        .with(csrf()).with(ADMIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("DISMISSED"));
        assertThat(leads.findById(l.getId()).orElseThrow().getStage()).isEqualTo(LeadStage.DISMISSED);
        mvc.perform(get("/admin/leads").with(ADMIN)).andExpect(content().string(containsString("data-stage=\"DISMISSED\"")));

        mvc.perform(get("/admin/students/new").param("fromLead", l.getId().toString()).with(ADMIN))
                .andExpect(content().string(containsString("nina@example.com")));
        mvc.perform(post("/admin/students/save").with(csrf()).with(ADMIN)
                        .param("fullName", "Nina Lead").param("email", "nina@example.com").param("status", "ACTIVE")
                        .param("enabled", "true").param("password", "secret12").param("leadId", l.getId().toString()))
                .andExpect(status().is3xxRedirection());
        AppUser nina = users.findByEmailIgnoreCase("nina@example.com").orElseThrow();
        Lead after = leads.findById(l.getId()).orElseThrow();
        assertThat(after.getStage()).isEqualTo(LeadStage.SIGNED);
        assertThat(after.getStudent().getId()).isEqualTo(nina.getId());
        assertThat(enrollments.existsByStudentIdAndCourseId(nina.getId(), spring.getId())).isTrue();
    }

    @Test
    void partialPaymentsAndRefundsFeedTheFinanceNumbers() throws Exception {
        AppUser chen = users.findByEmailIgnoreCase("chen@student.local").orElseThrow();
        LocalDate day = LocalDate.of(2031, 5, 14);
        mvc.perform(post("/admin/payments/save").with(csrf()).with(ADMIN).param("studentId", chen.getId().toString())
                .param("amount", "1000").param("status", "PARTIAL").param("amountPaid", "400")
                .param("dueDate", day.toString()).param("paidOn", day.toString())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/payments/save").with(csrf()).with(ADMIN).param("studentId", chen.getId().toString())
                .param("amount", "1000").param("status", "PARTIAL")).andExpect(status().isOk())
                .andExpect(content().string(containsString("partial payment")));
        mvc.perform(post("/admin/expenses/save").with(csrf()).with(ADMIN).param("category", "TEACHER").param("payee", "Ann")
                .param("amount", "150").param("dueDate", day.toString()).param("paid", "true").param("paidOn", day.plusDays(1).toString()))
                .andExpect(status().is3xxRedirection());

        Period month = Period.containing(Period.Granularity.MONTH, day);
        var f = analytics.finance(month);
        assertThat(f.revenue()).isEqualByComparingTo("400");
        assertThat(f.expensesPaid()).isEqualByComparingTo("150");
        assertThat(f.teacherPayPaid()).isEqualByComparingTo("150");
        assertThat(f.profit()).isEqualByComparingTo("250");
        assertThat(analytics.finance(Period.containing(Period.Granularity.WEEK, day)).revenue()).isEqualByComparingTo("400");
        assertThat(analytics.finance(Period.containing(Period.Granularity.YEAR, day.plusYears(1))).revenue()).isEqualByComparingTo("0");

        Payment p = payments.findByStudentIdOrderByDueDateDesc(chen.getId()).stream()
                .filter(x -> x.getStatus() == PaymentStatus.PARTIAL).findFirst().orElseThrow();
        assertThat(p.getBalanceDue()).isEqualByComparingTo("600");
        assertThat(p.getDisplayStatus().getColor()).isEqualTo("yellow");
        mvc.perform(get("/admin/analytics/finance").param("by", "month").param("date", day.toString()).with(ADMIN))
                .andExpect(content().string(containsString("May 2031"))).andExpect(content().string(containsString("400.00")));
    }

    @Test
    void periodsAndMedians() {
        LocalDate d = LocalDate.of(2026, 12, 21); // a Monday
        assertThat(Period.containing(Period.Granularity.WEEK, d.plusDays(6)).start()).isEqualTo(d);
        Period q = Period.containing(Period.Granularity.QUARTER, LocalDate.of(2026, 11, 3));
        assertThat(q.start()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(q.end()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(q.getLabel()).isEqualTo("Q4 2026");
        assertThat(q.next().getLabel()).isEqualTo("Q1 2027");
        assertThat(Period.containing(Period.Granularity.MONTH, d).trailing(12).getFirst().getLabel()).isEqualTo("January 2026");

        var all = analytics.performance(null, null, null);
        assertThat(all.gradeCount()).isGreaterThan(5);
        assertThat(all.groupMedian()).isNotNull();
        assertThat(all.students()).extracting(AnalyticsService.Stats::label).contains("Alice Johnson", "Chen Wei");
        var chen = all.students().stream().filter(s -> s.label().equals("Chen Wei")).findFirst().orElseThrow();
        assertThat(chen.getColor()).isEqualTo("red");
    }
}
