package com.lmscrm;

import com.lmscrm.domain.Material;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.MaterialRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PlatformTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired MaterialRepository materials;
    @Autowired com.lmscrm.repository.AppUserRepository users;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired com.lmscrm.repository.CourseSectionRepository sections;

    @Test
    void anonymousUsersAreSentToLogin() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void seededAdminCanSignIn() throws Exception {
        mvc.perform(formLogin("/login").user("admin@lms.local").password("admin123"))
                .andExpect(authenticated().withRoles("ADMIN"));
    }

    @Test
    @WithUserDetails("alice@student.local")
    void studentsCannotOpenTheBusinessSide() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/students")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/leads")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/analytics/finance")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/courses")).andExpect(status().isForbidden());
        // The payments page is CRM data and no longer part of the student side.
        mvc.perform(get("/student/payments")).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("admin@lms.local")
    void adminPagesRender() throws Exception {
        for (String url : List.of("/admin", "/admin/lms", "/admin/students", "/admin/courses",
                "/admin/grades", "/admin/payments", "/admin/announcements", "/admin/account",
                "/admin/students/new", "/admin/courses/new", "/admin/grades/new", "/admin/payments/new",
                "/admin/leads", "/admin/leads/new", "/admin/teachers", "/admin/teachers/new", "/admin/finances", "/admin/expenses", "/admin/expenses/new", "/admin/submissions",
                "/admin/analytics/finance", "/admin/analytics/finance?by=week", "/admin/analytics/finance?by=quarter&date=2026-02-10",
                "/admin/analytics/finance?by=year", "/admin/analytics/performance", "/admin/analytics/performance?by=all",
                "/admin/analytics/performance?by=week", "/admin/analytics/performance?by=quarter", "/admin/analytics/performance?by=year")) {
            mvc.perform(get(url)).andExpect(status().isOk());
        }
        for (var c : courses.findAll()) {
            mvc.perform(get("/admin/courses/{id}", c.getId())).andExpect(status().isOk());
            mvc.perform(get("/admin/analytics/performance?course=" + c.getId())).andExpect(status().isOk());
        }
        for (var s : users.findByRoleOrderByFullNameAsc(com.lmscrm.domain.Role.STUDENT)) {
            mvc.perform(get("/admin/students/{id}", s.getId())).andExpect(status().isOk());
        }
        mvc.perform(get("/admin/performance")).andExpect(redirectedUrl("/admin/analytics/performance"));
        mvc.perform(get("/admin")).andExpect(content().string(containsString("Students who need attention")))
                .andExpect(content().string(containsString("Due to teachers"))).andExpect(content().string(containsString("data-tab=\"finance\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Hand-ins to grade"))));
        // The LMS has its own dashboard.
        mvc.perform(get("/admin/lms")).andExpect(content().string(containsString("data-tab=\"grade\"")))
                .andExpect(content().string(containsString("Java Fundamentals")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Due to teachers"))));
        mvc.perform(get("/admin/students/export.csv")).andExpect(status().isOk())
                .andExpect(content().string(containsString("alice@student.local")));
    }

    @Test
    @WithUserDetails("admin@lms.local")
    void adminCanCreateAStudent() throws Exception {
        mvc.perform(post("/admin/students/save").with(csrf())
                        .param("fullName", "Test Person").param("email", "test.person@student.local")
                        .param("status", "ACTIVE").param("enabled", "true").param("password", "secret12"))
                .andExpect(status().is3xxRedirection());
        var saved = users.findByEmailIgnoreCase("test.person@student.local").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(com.lmscrm.domain.Role.STUDENT);
        assertThat(encoder.matches("secret12", saved.getPasswordHash())).isTrue();
    }

    @Test
    void uploadedMaterialIsOnlyDownloadableByEnrolledStudents() throws Exception {
        Long javaId = courses.findAll().stream().filter(c -> c.getTitle().equals("Java Fundamentals")).findFirst().orElseThrow().getId();
        Long sectionId = sections.findByCourseIdOrderByPositionAscIdAsc(javaId).getFirst().getId();
        MockMultipartFile file = new MockMultipartFile("file", "week1.pdf", "application/pdf", "PDF-BYTES".getBytes());

        mvc.perform(multipart("/admin/sections/{id}/items", sectionId).file(file).param("type", "FILE").param("title", "Week 1 slides")
                        .with(csrf()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin@lms.local").roles("ADMIN")))
                .andExpect(status().is3xxRedirection());

        Material m = materials.findByCourseIdOrderByUploadedAtDesc(javaId).getFirst();
        assertThat(m.getTitle()).isEqualTo("Week 1 slides");

        // Alice is enrolled in Java Fundamentals; Chen is not.
        mvc.perform(get("/student/materials/{id}/download", m.getId())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("alice@student.local").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(content().bytes("PDF-BYTES".getBytes()));
        mvc.perform(get("/student/materials/{id}/download", m.getId())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("chen@student.local").roles("STUDENT")))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("alice@student.local")
    void studentPortalRenders() throws Exception {
        // Dashboard: key figures at a glance.
        mvc.perform(get("/student")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Average grade")))
                .andExpect(content().string(containsString("Homework 1")));
        // My courses: only the courses Alice is registered on, with no grades or assignments.
        mvc.perform(get("/student/courses")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Java Fundamentals")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("SQL"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Midterm"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Homework 1"))));
        mvc.perform(get("/student/grades")).andExpect(status().isOk()).andExpect(content().string(containsString("Midterm")));
        mvc.perform(get("/student/assignments")).andExpect(status().isOk()).andExpect(content().string(containsString("Homework 1")));
        Long javaId = courses.findAll().stream().filter(c -> c.getTitle().equals("Java Fundamentals")).findFirst().orElseThrow().getId();
        String coursePage = mvc.perform(get("/student/courses/{id}", javaId)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Week 1")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Midterm"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Homework 1"))))
                .andReturn().getResponse().getContentAsString();
        // Each section has its own page, with the videos and files of that section.
        var firstSection = java.util.regex.Pattern.compile("/student/sections/(\\d+)").matcher(coursePage);
        org.assertj.core.api.Assertions.assertThat(firstSection.find()).isTrue();
        mvc.perform(get("/student/sections/{id}", firstSection.group(1))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-yt=\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Homework 1"))));
        // The student side never shows money.
        mvc.perform(get("/student")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("Amount due"))));
        mvc.perform(get("/student/profile")).andExpect(status().isOk());
    }

    @Test
    void adminCanChangeTheSignInEmail() throws Exception {
        users.findByEmailIgnoreCase("new@lms.local").ifPresent(users::delete);
        users.findByEmailIgnoreCase("second@lms.local").ifPresent(users::delete);
        com.lmscrm.domain.AppUser a = new com.lmscrm.domain.AppUser();
        a.setFullName("Second Admin"); a.setEmail("second@lms.local");
        a.setPasswordHash(encoder.encode("secret123")); a.setRole(com.lmscrm.domain.Role.ADMIN); a.setStatus(null);
        users.save(a);
        var as = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("second@lms.local").roles("ADMIN");
        mvc.perform(get("/admin/account").with(as)).andExpect(content().string(containsString("second@lms.local")));
        // Wrong password and taken emails are refused.
        mvc.perform(post("/admin/account/email").with(csrf()).with(as).param("email", "new@lms.local").param("current", "nope"))
                .andExpect(redirectedUrl("/admin/account"));
        mvc.perform(post("/admin/account/email").with(csrf()).with(as).param("email", "alice@student.local").param("current", "secret123"))
                .andExpect(redirectedUrl("/admin/account"));
        assertThat(users.findByEmailIgnoreCase("second@lms.local")).isPresent();
        mvc.perform(post("/admin/account/email").with(csrf()).with(as).param("email", " New@LMS.local ").param("current", "secret123"))
                .andExpect(redirectedUrl("/login?emailChanged"));
        assertThat(users.findByEmailIgnoreCase("new@lms.local")).isPresent();
        assertThat(users.findByEmailIgnoreCase("second@lms.local")).isEmpty();
        mvc.perform(formLogin("/login").user("new@lms.local").password("secret123")).andExpect(authenticated().withRoles("ADMIN"));
    }
}
