package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.AccountsService;
import com.lmscrm.service.Period;
import com.lmscrm.service.TeacherService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TeachersFinancesSearchTests {

    @Autowired MockMvc mvc;
    @Autowired TeacherRepository teachers;
    @Autowired ExpenseRepository expenses;
    @Autowired CourseRepository courses;
    @Autowired AppUserRepository users;
    @Autowired TeacherService teacherService;
    @Autowired AccountsService accounts;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");

    @Test
    void teacherPayIsLinkedToTeacherRecords() throws Exception {
        // The demo data records teacher pay by payee name only; startup turns those into teachers.
        Teacher maria = teachers.findFirstByFullNameIgnoreCase("Maria Lopez").orElseThrow();
        assertThat(expenses.findByTeacherIdOrderByDueDateDesc(maria.getId())).hasSize(2);
        assertThat(courses.findByTeacherIdOrderByTitleAsc(maria.getId())).extracting(Course::getTitle).contains("Java Fundamentals");
        assertThat(teacherService.linkTeacherPay()).isZero(); // nothing left to link: safe to run again

        mvc.perform(get("/admin/teachers").with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Maria Lopez")));
        mvc.perform(get("/admin/teachers/{id}", maria.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-tab=\"pay\"")))
                .andExpect(content().string(containsString("Java Fundamentals, this month")));

        // Add a teacher and pay them through the expense form.
        mvc.perform(post("/admin/teachers/save").with(csrf()).with(ADMIN).param("fullName", "Ada Byron").param("subjects", "Math"))
                .andExpect(status().is3xxRedirection());
        Teacher ada = teachers.findFirstByFullNameIgnoreCase("Ada Byron").orElseThrow();
        mvc.perform(post("/admin/expenses/save").with(csrf()).with(ADMIN).param("category", "TEACHER")
                .param("teacherId", ada.getId().toString()).param("amount", "120").param("description", "Workshop"))
                .andExpect(status().is3xxRedirection());
        Expense pay = expenses.findByTeacherIdOrderByDueDateDesc(ada.getId()).getFirst();
        assertThat(pay.getPayee()).isEqualTo("Ada Byron");
        assertThat(teacherService.row(ada).due()).isEqualByComparingTo("120");

        mvc.perform(post("/admin/teachers/{id}/delete", ada.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(expenses.findById(pay.getId())).isPresent(); // pay history is kept
    }

    @Test
    void financesBalance() throws Exception {
        AccountsService.Statements s = accounts.statements(Period.containing(Period.Granularity.MONTH, LocalDate.now()));
        // Equity (assets minus liabilities) equals all income minus all expenses ever recognised.
        AccountsService.Statements all = accounts.statements(Period.containing(Period.Granularity.YEAR, LocalDate.now()));
        assertThat(s.totalAssets()).isEqualByComparingTo(s.cash().add(s.receivables().total()));
        assertThat(s.totalLiabilities()).isEqualByComparingTo(
                s.teacherPayables().total().add(s.otherPayables().total()).add(s.refundsDue().total()));
        assertThat(all.equity()).isEqualByComparingTo(s.equity()); // balance-sheet figures don't depend on the period
        assertThat(s.profit()).isEqualByComparingTo(s.netRevenue().subtract(s.totalExpenses()));

        for (String url : new String[]{"/admin/finances", "/admin/finances?by=year", "/admin/finances?by=week&date=2026-01-05"})
            mvc.perform(get(url).with(ADMIN)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-tab=\"liabilities\"")))
                    .andExpect(content().string(containsString("Equity (retained earnings)")));
    }

    @Test
    void searchFindsThingsButStudentsOnlySeeTheirOwn() throws Exception {
        mvc.perform(get("/admin/search").param("q", "alice").with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alice Johnson")));
        mvc.perform(get("/admin/search").param("q", "finances").with(ADMIN))
                .andExpect(content().string(containsString("href=\"/admin/finances\"")));
        mvc.perform(get("/admin/search").param("q", "maria").with(ADMIN))
                .andExpect(content().string(containsString("Teachers")));
        mvc.perform(get("/admin/search").with(ADMIN)).andExpect(status().isOk());

        RequestPostProcessor chen = user("chen@student.local").roles("STUDENT");
        mvc.perform(get("/student/search").param("q", "sql").with(chen)).andExpect(status().isOk())
                .andExpect(content().string(containsString("SQL for Analysts")));
        // Chen isn't on Java Fundamentals, and never sees other students or admin pages.
        mvc.perform(get("/student/search").param("q", "java").with(chen))
                .andExpect(content().string(not(containsString("Java Fundamentals"))));
        mvc.perform(get("/student/search").param("q", "alice").with(chen))
                .andExpect(content().string(not(containsString("Alice Johnson"))));
        mvc.perform(get("/admin/search").param("q", "alice").with(chen)).andExpect(status().isForbidden());
    }

    @Test
    void studentPageIsADashboard() throws Exception {
        AppUser chen = users.findByEmailIgnoreCase("chen@student.local").orElseThrow();
        mvc.perform(get("/admin/students/{id}", chen.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-tab=\"finances\"")))
                .andExpect(content().string(containsString("Payments due")))
                .andExpect(content().string(containsString("Payments done")))
                .andExpect(content().string(containsString("data-tab=\"study\"")));
    }
}
