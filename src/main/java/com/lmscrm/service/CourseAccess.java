package com.lmscrm.service;

import com.lmscrm.domain.AppUser;
import com.lmscrm.domain.Course;
import com.lmscrm.domain.Teacher;
import com.lmscrm.repository.AppUserRepository;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.TeacherRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Who may work on which course. Admins may work on every course; a teacher only on the courses they teach.
 * The shared LMS pages call {@link #check} before reading or changing a course.
 */
@Component
public class CourseAccess {

    private final AppUserRepository users;
    private final TeacherRepository teachers;
    private final CourseRepository courses;

    public CourseAccess(AppUserRepository users, TeacherRepository teachers, CourseRepository courses) {
        this.users = users;
        this.teachers = teachers;
        this.courses = courses;
    }

    private static boolean hasRole(String role) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getAuthorities().stream().anyMatch(g -> g.getAuthority().equals("ROLE_" + role));
    }

    public boolean isTeacher() { return hasRole("TEACHER") && !hasRole("ADMIN"); }

    /** The teacher record of the signed-in teacher. */
    public Teacher currentTeacher() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        AppUser me = users.findByEmailIgnoreCase(a.getName()).orElseThrow(() -> new NotFoundException("Account"));
        return teachers.findByAccountId(me.getId()).orElseThrow(() -> new NotFoundException("Teacher"));
    }

    /** The courses the signed-in teacher teaches. */
    public List<Course> myCourses() { return courses.findByTeacherIdOrderByTitleAsc(currentTeacher().getId()); }

    /** Lets the request through, or answers "not found" when a teacher opens someone else's course. */
    public Course check(Course c) {
        if (isTeacher() && (c.getTeacher() == null || !c.getTeacher().getId().equals(currentTeacher().getId())))
            throw new NotFoundException("Course");
        return c;
    }

    /** "/admin" or "/teacher", for redirects back to the side the request came from. */
    public static String base(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/teacher") ? "/teacher" : "/admin";
    }
}
