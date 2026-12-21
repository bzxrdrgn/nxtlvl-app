package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SectionPagesTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired CourseSectionRepository sections;
    @Autowired ContentItemRepository items;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");
    static final RequestPostProcessor MARIA = user("maria@teacher.local").roles("TEACHER");
    static final RequestPostProcessor ALICE = user("alice@student.local").roles("STUDENT");
    static final RequestPostProcessor CHEN = user("chen@student.local").roles("STUDENT");

    Course course(String title) {
        return courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void eachSectionHasItsOwnPageWithBreadcrumbs() throws Exception {
        Course java = course("Java Fundamentals");
        List<CourseSection> secs = sections.findByCourseIdOrderByPositionAscIdAsc(java.getId());
        CourseSection first = secs.get(0), second = secs.get(1);

        // The course page lists the sections and links to their pages instead of showing all content.
        mvc.perform(get("/admin/courses/{id}", java.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/admin/sections/" + first.getId())))
                .andExpect(content().string(not(containsString("+ Add a YouTube video"))))
                .andExpect(content().string(containsString("class=\"crumbs\"")));

        // The section page: breadcrumbs back to the course, its content, the add forms and a link to the next section.
        mvc.perform(get("/admin/sections/{id}", first.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("LMS dashboard")))
                .andExpect(content().string(containsString("href=\"/admin/courses/" + java.getId() + "\"")))
                .andExpect(content().string(containsString("+ Add a YouTube video")))
                .andExpect(content().string(containsString("/admin/sections/" + second.getId())));

        // Adding content goes back to the section page.
        mvc.perform(post("/admin/sections/{id}/items", first.getId()).with(csrf()).with(ADMIN)
                        .param("type", "TEXT").param("title", "Extra reading").param("body", "Read this"))
                .andExpect(redirectedUrl("/admin/sections/" + first.getId()));

        // Teachers get the same page for their course.
        mvc.perform(get("/teacher/sections/{id}", first.getId()).with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/teacher/courses/" + java.getId() + "\"")));

        // Students: the course page lists sections, each section has a page; not enrolled -> 404.
        mvc.perform(get("/student/courses/{id}", java.getId()).with(ALICE)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/student/sections/" + first.getId())));
        mvc.perform(get("/student/sections/{id}", first.getId()).with(ALICE)).andExpect(status().isOk())
                .andExpect(content().string(containsString("My courses")))
                .andExpect(content().string(containsString("Extra reading")))
                .andExpect(content().string(containsString("/student/sections/" + second.getId())));
        mvc.perform(get("/student/sections/{id}", first.getId()).with(CHEN)).andExpect(status().isNotFound());
    }

    @Test
    void everyPageHasBreadcrumbsBackToItsDashboard() throws Exception {
        mvc.perform(get("/admin/students").with(ADMIN)).andExpect(content().string(containsString("CRM dashboard")))
                .andExpect(content().string(containsString("class=\"crumbs\"")));
        mvc.perform(get("/admin/courses").with(ADMIN)).andExpect(content().string(containsString("LMS dashboard")));
        mvc.perform(get("/student/grades").with(ALICE)).andExpect(content().string(containsString("class=\"crumbs\"")));
        mvc.perform(get("/teacher/calendar").with(MARIA)).andExpect(content().string(containsString("class=\"crumbs\"")));
        // Dashboards are the top, so they have none.
        mvc.perform(get("/admin").with(ADMIN)).andExpect(content().string(not(containsString("class=\"crumbs\""))));
        mvc.perform(get("/student").with(ALICE)).andExpect(content().string(not(containsString("class=\"crumbs\""))));
    }
}
