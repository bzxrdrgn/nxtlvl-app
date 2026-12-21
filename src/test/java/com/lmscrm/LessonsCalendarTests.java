package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LessonsCalendarTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired LessonRepository lessons;
    @Autowired AttendanceRepository attendance;
    @Autowired AppUserRepository users;
    @Autowired CourseSectionRepository sections;
    @Autowired ContentItemRepository items;

    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");
    static final RequestPostProcessor MARIA = user("maria@teacher.local").roles("TEACHER");
    static final RequestPostProcessor CHEN = user("chen@student.local").roles("STUDENT");
    static final RequestPostProcessor ALICE = user("alice@student.local").roles("STUDENT");

    Course course(String title) {
        return courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void scheduleLessonsAndTakeAttendance() throws Exception {
        Course spring = course("Spring Boot in Practice");
        LocalDate start = LocalDate.now().minusDays(1);
        mvc.perform(post("/admin/courses/{id}/lessons", spring.getId()).with(csrf()).with(ADMIN)
                        .param("title", "Spring lab").param("date", start.toString()).param("start", "18:00").param("end", "17:00"))
                .andExpect(flash().attribute("error", "The lesson must end after it starts."));
        mvc.perform(post("/admin/courses/{id}/lessons", spring.getId()).with(csrf()).with(ADMIN)
                        .param("title", "Spring lab").param("date", start.toString()).param("start", "18:00").param("end", "19:30")
                        .param("location", "https://meet.example.com/spring").param("weeks", "3"))
                .andExpect(flash().attribute("success", "3 weekly lessons scheduled."));
        var made = lessons.findByCourseIdOrderByDateAscStartTimeAsc(spring.getId());
        assertThat(made).extracting(Lesson::getTitle).contains("Spring lab (1/3)", "Spring lab (3/3)");
        Lesson first = made.stream().filter(l -> l.getTitle().equals("Spring lab (1/3)")).findFirst().orElseThrow();
        assertThat(made.stream().filter(l -> l.getTitle().equals("Spring lab (3/3)")).findFirst().orElseThrow().getDate())
                .isEqualTo(start.plusWeeks(2));

        mvc.perform(get("/admin/courses/{id}/lessons", spring.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Spring lab (2/3)")))
                .andExpect(content().string(containsString("Not taken")));

        AppUser alice = users.findByEmailIgnoreCase("alice@student.local").orElseThrow();
        AppUser chen = users.findByEmailIgnoreCase("chen@student.local").orElseThrow();
        mvc.perform(get("/admin/lessons/{id}", first.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alice Johnson")))
                .andExpect(content().string(containsString("status_" + alice.getId())));
        // Chen isn't enrolled in Spring: the mark is ignored.
        mvc.perform(post("/admin/lessons/{id}/attendance", first.getId()).with(csrf()).with(ADMIN)
                        .param("status_" + alice.getId(), "LATE").param("note_" + alice.getId(), "Bus was late")
                        .param("status_" + chen.getId(), "PRESENT"))
                .andExpect(flash().attributeExists("success"));
        var marks = attendance.findByLessonId(first.getId());
        assertThat(marks).hasSize(1);
        assertThat(marks.getFirst().getStatus()).isEqualTo(AttendanceStatus.LATE);
        assertThat(marks.getFirst().getNote()).isEqualTo("Bus was late");
        // Clearing a mark removes it.
        mvc.perform(post("/admin/lessons/{id}/attendance", first.getId()).with(csrf()).with(ADMIN).param("status_" + alice.getId(), ""));
        assertThat(attendance.findByLessonId(first.getId())).isEmpty();
        mvc.perform(post("/admin/lessons/{id}/attendance/all-present", first.getId()).with(csrf()).with(ADMIN));
        assertThat(attendance.findByLessonId(first.getId())).extracting(Attendance::getStatus).containsOnly(AttendanceStatus.PRESENT);

        // The student sees the lessons and their attendance on the course page.
        mvc.perform(get("/student/courses/{id}", spring.getId()).with(ALICE)).andExpect(status().isOk())
                .andExpect(content().string(containsString("My attendance")))
                .andExpect(content().string(containsString("Spring lab (2/3)")))
                .andExpect(content().string(containsString("Join online")));

        mvc.perform(post("/admin/lessons/{id}/delete", first.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(lessons.findById(first.getId())).isEmpty();
    }

    @Test
    void calendarShowsLessonsAndDeadlines() throws Exception {
        Course sql = course("SQL for Analysts");
        Course java = course("Java Fundamentals");
        // Demo data: an SQL exam due in 12 days, weekly Java lessons and SQL workshops.
        ContentItem exam = items.findByTypeAndSectionCourseIdIn(ContentType.ASSIGNMENT, List.of(sql.getId())).stream()
                .filter(ContentItem::isExam).findFirst().orElseThrow();
        String month = "month=" + YearMonth.from(exam.getDueDate());

        mvc.perform(get("/admin/calendar?" + month).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Exam: Final exam · Reporting queries")))
                .andExpect(content().string(containsString("/admin/items/" + exam.getId())));
        mvc.perform(get("/admin/calendar?month=nonsense").with(ADMIN)).andExpect(status().isOk());
        String lessonMonth = "month=" + YearMonth.from(lessons.findByCourseIdOrderByDateAscStartTimeAsc(java.getId()).getLast().getDate());
        mvc.perform(get("/admin/calendar?" + lessonMonth + "&course=" + java.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Java class")))
                .andExpect(content().string(not(containsString("SQL workshop"))));

        // Maria teaches Java only: her calendar has Java lessons, not the SQL exam; SQL lessons are 404 for her.
        mvc.perform(get("/teacher/calendar?" + month).with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Final exam"))));
        mvc.perform(get("/teacher/calendar?" + lessonMonth).with(MARIA)).andExpect(content().string(containsString("/teacher/lessons/")));
        Lesson sqlLesson = lessons.findByCourseIdOrderByDateAscStartTimeAsc(sql.getId()).getFirst();
        mvc.perform(get("/teacher/lessons/{id}", sqlLesson.getId()).with(MARIA)).andExpect(status().isNotFound());
        mvc.perform(get("/teacher/courses/{id}/lessons", java.getId()).with(MARIA)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Attendance by student")));

        // Chen is enrolled in SQL only.
        mvc.perform(get("/student/calendar?" + month).with(CHEN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Exam: Final exam · Reporting queries")))
                .andExpect(content().string(containsString("/student/items/" + exam.getId())));
        mvc.perform(get("/student/calendar?" + lessonMonth).with(CHEN)).andExpect(content().string(not(containsString("Java class"))));
        mvc.perform(get("/student/items/{id}", exam.getId()).with(CHEN)).andExpect(content().string(containsString("Exam")));
    }

    @Test
    void assignmentsCanBeMarkedAsExams() throws Exception {
        Course java = course("Java Fundamentals");
        CourseSection week = sections.findByCourseIdOrderByPositionAscIdAsc(java.getId()).getFirst();
        mvc.perform(multipart("/admin/sections/{id}/items", week.getId()).with(csrf()).with(ADMIN)
                        .param("type", "ASSIGNMENT").param("title", "Midterm").param("exam", "true")
                        .param("dueDate", LocalDate.now().plusDays(3).toString()))
                .andExpect(flash().attribute("success", "Exam \u201cMidterm\u201d added."));
        ContentItem mid = items.findBySectionIdOrderByPositionAscIdAsc(week.getId()).stream()
                .filter(i -> i.getTitle().equals("Midterm")).findFirst().orElseThrow();
        assertThat(mid.isExam()).isTrue();
        mvc.perform(post("/admin/items/{id}/edit", mid.getId()).with(csrf()).with(ADMIN).param("title", "Midterm")
                .param("dueDate", mid.getDueDate().toString()));
        assertThat(items.findById(mid.getId()).orElseThrow().isExam()).isFalse(); // unticked box = not an exam
    }

    @Test
    void deletingACourseDeletesItsLessons() throws Exception {
        mvc.perform(post("/admin/courses/save").with(csrf()).with(ADMIN).param("title", "Temp course").param("price", "0"));
        Course temp = course("Temp course");
        mvc.perform(post("/admin/courses/{id}/lessons", temp.getId()).with(csrf()).with(ADMIN)
                .param("date", LocalDate.now().toString()).param("weeks", "2"));
        assertThat(lessons.findByCourseIdOrderByDateAscStartTimeAsc(temp.getId())).hasSize(2);
        mvc.perform(post("/admin/courses/{id}/delete", temp.getId()).with(csrf()).with(ADMIN)).andExpect(status().is3xxRedirection());
        assertThat(lessons.findByCourseIdOrderByDateAscStartTimeAsc(temp.getId())).isEmpty();
    }
}
