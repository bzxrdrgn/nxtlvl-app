package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TeacherPortalTests {

    @Autowired MockMvc mvc;
    @Autowired TeacherRepository teachers;
    @Autowired CourseRepository courses;
    @Autowired AppUserRepository users;
    @Autowired SubmissionRepository submissions;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");
    static final RequestPostProcessor MARIA = user("maria@teacher.local").roles("TEACHER");

    @Test
    void adminCreatesTeacherSignInAndTeacherSignsIn() throws Exception {
        mvc.perform(post("/admin/teachers/save").with(csrf()).with(ADMIN).param("fullName", "Grace Hopper").param("email", "grace@school.test"))
                .andExpect(status().is3xxRedirection());
        Teacher grace = teachers.findFirstByFullNameIgnoreCase("Grace Hopper").orElseThrow();
        mvc.perform(get("/admin/teachers/{id}", grace.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Create sign-in")))
                .andExpect(content().string(containsString("No account")));

        // Too short a password, and an email that's already taken, are refused.
        mvc.perform(post("/admin/teachers/{id}/account", grace.getId()).with(csrf()).with(ADMIN)
                .param("email", "grace@school.test").param("password", "short")).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/admin/teachers/{id}/account", grace.getId()).with(csrf()).with(ADMIN)
                .param("email", "alice@student.local").param("password", "longenough")).andExpect(flash().attributeExists("error"));
        assertThat(teachers.findById(grace.getId()).orElseThrow().getAccount()).isNull();

        mvc.perform(post("/admin/teachers/{id}/account", grace.getId()).with(csrf()).with(ADMIN)
                .param("email", "Grace@School.test").param("password", "first-pass"))
                .andExpect(redirectedUrl("/admin/teachers/" + grace.getId() + "#signin"))
                .andExpect(flash().attributeExists("success"));
        AppUser account = teachers.findById(grace.getId()).orElseThrow().getAccount();
        assertThat(account.getRole()).isEqualTo(Role.TEACHER);
        assertThat(account.getEmail()).isEqualTo("grace@school.test");

        mvc.perform(formLogin().user("grace@school.test").password("first-pass")).andExpect(authenticated().withRoles("TEACHER"));
        mvc.perform(get("/").with(user("grace@school.test").roles("TEACHER"))).andExpect(redirectedUrl("/teacher"));

        // Reset the password: the old one stops working.
        mvc.perform(post("/admin/teachers/{id}/account/password", grace.getId()).with(csrf()).with(ADMIN).param("password", "second-pass"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(formLogin().user("grace@school.test").password("first-pass")).andExpect(unauthenticated());
        mvc.perform(formLogin().user("grace@school.test").password("second-pass")).andExpect(authenticated());

        // Block, then allow again.
        mvc.perform(post("/admin/teachers/{id}/account/enabled", grace.getId()).with(csrf()).with(ADMIN).param("enabled", "false"));
        mvc.perform(formLogin().user("grace@school.test").password("second-pass")).andExpect(unauthenticated());
        mvc.perform(post("/admin/teachers/{id}/account/enabled", grace.getId()).with(csrf()).with(ADMIN).param("enabled", "true"));
        mvc.perform(formLogin().user("grace@school.test").password("second-pass")).andExpect(authenticated());

        // Deleting the teacher deletes the sign-in too.
        mvc.perform(post("/admin/teachers/{id}/delete", grace.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(users.findByEmailIgnoreCase("grace@school.test")).isEmpty();
    }

    @Test
    void teacherSeesOnlyTheirOwnCourses() throws Exception {
        // Demo data: Maria Lopez teaches Java Fundamentals and signs in as maria@teacher.local.
        Teacher maria = teachers.findFirstByFullNameIgnoreCase("Maria Lopez").orElseThrow();
        assertThat(maria.getAccount()).isNotNull();
        Course java = courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals("Java Fundamentals")).findFirst().orElseThrow();
        Course other = courses.findAllByOrderByTitleAsc().stream()
                .filter(c -> c.getTeacher() == null || !c.getTeacher().getId().equals(maria.getId())).findFirst().orElseThrow();

        mvc.perform(formLogin().user("maria@teacher.local").password("teacher123")).andExpect(authenticated().withRoles("TEACHER"));

        mvc.perform(get("/teacher").with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Java Fundamentals")))
                .andExpect(content().string(containsString("data-tab=\"grade\"")))
                .andExpect(content().string(not(containsString(other.getTitle()))));
        mvc.perform(get("/teacher/courses").with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Java Fundamentals")));
        mvc.perform(get("/teacher/courses/{id}", java.getId()).with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/teacher/sections/")))
                .andExpect(content().string(not(containsString("/admin/"))))
                .andExpect(content().string(not(containsString("Delete course"))));
        mvc.perform(get("/teacher/courses/{id}", other.getId()).with(MARIA)).andExpect(status().isNotFound());
        mvc.perform(post("/teacher/courses/{id}/sections", other.getId()).with(csrf()).with(MARIA).param("title", "Hack"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/teacher/profile").with(MARIA)).andExpect(status().isOk());
        mvc.perform(get("/teacher/search").param("q", "java").with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/teacher/courses/" + java.getId())));

        // Add a section to their own course.
        mvc.perform(post("/teacher/courses/{id}/sections", java.getId()).with(csrf()).with(MARIA).param("title", "Week 9 · Review"))
                .andExpect(redirectedUrlPattern("/teacher/courses/" + java.getId() + "#section-*"));

        // The grading queue only lists hand-ins from their courses.
        mvc.perform(get("/teacher/submissions").with(MARIA)).andExpect(status().isOk());
        for (Submission s : submissions.findByGradeIsNullOrderBySubmittedAtAsc())
            if (!s.getItem().getSection().getCourse().getId().equals(java.getId()))
                mvc.perform(get("/teacher/items/{id}", s.getItem().getId()).with(MARIA)).andExpect(status().isNotFound());

        // No CRM, finance or student-portal access.
        mvc.perform(get("/admin").with(MARIA)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/finances").with(MARIA)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/courses/{id}", java.getId()).with(MARIA)).andExpect(status().isForbidden());
        mvc.perform(get("/student").with(MARIA)).andExpect(status().isForbidden());
        // ...and students and admins don't get the teacher portal.
        mvc.perform(get("/teacher").with(user("alice@student.local").roles("STUDENT"))).andExpect(status().isForbidden());
    }

    @Test
    void adminStillUsesTheSharedCoursePages() throws Exception {
        Course java = courses.findAllByOrderByTitleAsc().getFirst();
        mvc.perform(get("/admin/courses/{id}", java.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/admin/sections/")))
                .andExpect(content().string(containsString("Delete course")))
                .andExpect(content().string(not(containsString("/teacher/"))));
        mvc.perform(get("/admin/submissions").with(ADMIN)).andExpect(status().isOk());
        mvc.perform(get("/admin/teachers").with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Can sign in")));
    }

    @Test
    void courseKeysLetTeachersCreateAndUnlockCourses() throws Exception {
        // A teacher with a sign-in and no courses.
        mvc.perform(post("/admin/teachers/save").with(csrf()).with(ADMIN).param("fullName", "Kay Key")).andExpect(status().is3xxRedirection());
        Teacher kay = teachers.findFirstByFullNameIgnoreCase("Kay Key").orElseThrow();
        mvc.perform(post("/admin/teachers/{id}/account", kay.getId()).with(csrf()).with(ADMIN)
                .param("email", "kay@teacher.test").param("password", "kay-password"));
        RequestPostProcessor KAY = user("kay@teacher.test").roles("TEACHER");

        // Kay creates a course and becomes its teacher; price stays 0 for an admin to set.
        mvc.perform(post("/teacher/courses/save").with(csrf()).with(KAY).param("title", "Kay's Python").param("published", "true"))
                .andExpect(status().is3xxRedirection());
        Course mine = courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals("Kay's Python")).findFirst().orElseThrow();
        assertThat(mine.getTeacher().getId()).isEqualTo(kay.getId());
        mvc.perform(get("/teacher/courses/{id}", mine.getId()).with(KAY)).andExpect(status().isOk());
        mvc.perform(get("/teacher/courses/{id}/edit", mine.getId()).with(KAY)).andExpect(status().isOk());

        // An admin puts a key on Spring Boot in Practice. Only the hash is stored.
        Course spring = courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals("Spring Boot in Practice")).findFirst().orElseThrow();
        mvc.perform(post("/admin/courses/save").with(csrf()).with(ADMIN).param("id", spring.getId().toString())
                .param("title", spring.getTitle()).param("price", "449").param("published", "true").param("courseKey", "short"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("at least 6 characters")));
        mvc.perform(post("/admin/courses/save").with(csrf()).with(ADMIN).param("id", spring.getId().toString())
                .param("title", spring.getTitle()).param("price", "449").param("published", "true").param("courseKey", "spring-key-1"))
                .andExpect(status().is3xxRedirection());
        spring = courses.findById(spring.getId()).orElseThrow();
        assertThat(spring.getAccessKeyHash()).isNotNull().doesNotContain("spring-key-1");
        assertThat(spring.getPrice()).isEqualByComparingTo("449");

        // Kay can't open it until she unlocks it with the right key.
        mvc.perform(get("/teacher/courses/{id}", spring.getId()).with(KAY)).andExpect(status().isNotFound());
        mvc.perform(get("/teacher/courses").with(KAY)).andExpect(content().string(containsString("Spring Boot in Practice")));
        mvc.perform(post("/teacher/courses/unlock").with(csrf()).with(KAY).param("courseId", spring.getId().toString()).param("key", "wrong-key"))
                .andExpect(flash().attribute("error", "That course key is not correct."));
        mvc.perform(get("/teacher/courses/{id}", spring.getId()).with(KAY)).andExpect(status().isNotFound());
        mvc.perform(post("/teacher/courses/unlock").with(csrf()).with(KAY).param("courseId", spring.getId().toString()).param("key", "spring-key-1"))
                .andExpect(redirectedUrl("/teacher/courses/" + spring.getId()));
        mvc.perform(get("/teacher/courses/{id}", spring.getId()).with(KAY)).andExpect(status().isOk());

        // Kay edits the details; the teacher, price and key stay unless she changes the key.
        mvc.perform(post("/teacher/courses/save").with(csrf()).with(KAY).param("id", spring.getId().toString())
                .param("title", "Spring Boot in Practice").param("description", "Updated by Kay").param("published", "true"))
                .andExpect(status().is3xxRedirection());
        Course after = courses.findById(spring.getId()).orElseThrow();
        assertThat(after.getDescription()).isEqualTo("Updated by Kay");
        assertThat(after.getPrice()).isEqualByComparingTo("449");
        assertThat(after.getAccessKeyHash()).isEqualTo(spring.getAccessKeyHash());

        // Courses without a key can't be unlocked.
        Course sql = courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals("SQL for Analysts")).findFirst().orElseThrow();
        mvc.perform(post("/teacher/courses/unlock").with(csrf()).with(KAY).param("courseId", sql.getId().toString()).param("key", "anything"))
                .andExpect(flash().attributeExists("error"));

        // The admin takes the access away again; deleting the teacher also clears it.
        mvc.perform(get("/admin/courses/{id}", spring.getId()).with(ADMIN)).andExpect(content().string(containsString("Kay Key")));
        mvc.perform(post("/admin/courses/{id}/editors/{t}/remove", spring.getId(), kay.getId()).with(csrf()).with(ADMIN))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/teacher/courses/{id}", spring.getId()).with(KAY)).andExpect(status().isNotFound());
        mvc.perform(post("/admin/teachers/{id}/delete", kay.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(courses.findById(mine.getId()).orElseThrow().getTeacher()).isNull();
    }
}
