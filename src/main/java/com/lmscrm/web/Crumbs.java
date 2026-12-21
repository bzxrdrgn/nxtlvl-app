package com.lmscrm.web;

import com.lmscrm.domain.Course;
import com.lmscrm.domain.CourseSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Breadcrumbs shown at the top of every page: the pages above the current one, starting with the dashboard. The
 * current page itself is added by the template (fragments/layout :: crumbs(title)).
 *
 * Pages get a trail worked out from their address (e.g. /admin/students/5 -> CRM dashboard > Students). Pages deep
 * inside a course (sections, items, lessons) set the "crumbs" model attribute themselves with {@link #course}.
 */
public final class Crumbs {

    public record Crumb(String label, String url) {}

    private Crumbs() {}

    private static final Crumb CRM = new Crumb("CRM dashboard", "/admin");
    private static final Crumb LMS = new Crumb("LMS dashboard", "/admin/lms");
    private static final Crumb TEACHER = new Crumb("Dashboard", "/teacher");
    private static final Crumb STUDENT = new Crumb("Dashboard", "/student");

    /** Admin pages: first path segment -> its list page, and whether it belongs to the LMS side. */
    private static final Map<String, Object[]> ADMIN = Map.ofEntries(
            Map.entry("students", new Object[]{"Students", false}),
            Map.entry("teachers", new Object[]{"Teachers", false}),
            Map.entry("leads", new Object[]{"Sales leads", false}),
            Map.entry("payments", new Object[]{"Payments", false}),
            Map.entry("expenses", new Object[]{"Expenses", false}),
            Map.entry("finances", new Object[]{"Finances", false}),
            Map.entry("account", new Object[]{"Account", false}),
            Map.entry("search", new Object[]{"Search", false}),
            Map.entry("courses", new Object[]{"Courses", true}),
            Map.entry("calendar", new Object[]{"Calendar", true}),
            Map.entry("grades", new Object[]{"Gradebook", true}),
            Map.entry("submissions", new Object[]{"To grade", true}),
            Map.entry("announcements", new Object[]{"Announcements", true}));

    private static final Map<String, String> TEACHER_PAGES = Map.of(
            "courses", "My courses", "calendar", "Calendar", "submissions", "To grade",
            "profile", "Profile", "search", "Search");

    private static final Map<String, String> STUDENT_PAGES = Map.of(
            "courses", "My courses", "calendar", "Calendar", "assignments", "Assignments",
            "grades", "My grades", "profile", "Profile", "search", "Search", "catalog", "Course catalog");

    /** The dashboard a side starts from: "/admin" (LMS pages), "/teacher" or "/student". */
    public static Crumb home(String side) {
        return switch (side) {
            case "/teacher" -> TEACHER;
            case "/student" -> STUDENT;
            default -> LMS;
        };
    }

    /** Dashboard > Courses > Course, for pages inside a course on the given side. */
    public static List<Crumb> course(String side, Course c) {
        List<Crumb> list = new ArrayList<>();
        list.add(home(side));
        list.add(new Crumb("/admin".equals(side) ? "Courses" : "My courses", side + "/courses"));
        list.add(new Crumb(c.getTitle(), side + "/courses/" + c.getId()));
        return list;
    }

    /** Dashboard > Courses > Course > Section. */
    public static List<Crumb> section(String side, CourseSection s) {
        List<Crumb> list = course(side, s.getCourse());
        list.add(new Crumb(s.getTitle(), side + "/sections/" + s.getId()));
        return list;
    }

    /** The trail worked out from a page's address; empty on dashboards and pages outside the portals. */
    public static List<Crumb> forPath(String path) {
        String[] p = path.replaceAll("/+$", "").split("/");
        // p[0] is "", p[1] the side, p[2] the page
        if (p.length < 3) return List.of();
        String side = p[1], page = p[2];
        boolean deeper = p.length > 3;
        List<Crumb> list = new ArrayList<>();
        switch (side) {
            case "admin" -> {
                if ("lms".equals(page)) return List.of();
                if ("analytics".equals(page)) {
                    boolean perf = deeper && "performance".equals(p[3]);
                    list.add(perf ? LMS : CRM);
                    return list;
                }
                Object[] info = ADMIN.get(page);
                boolean lms = info == null ? true : (Boolean) info[1];
                list.add(lms ? LMS : CRM);
                if (info != null && deeper) list.add(new Crumb((String) info[0], "/admin/" + page));
            }
            case "teacher" -> {
                list.add(TEACHER);
                String label = TEACHER_PAGES.get(page);
                if (label != null && deeper) list.add(new Crumb(label, "/teacher/" + page));
            }
            case "student" -> {
                list.add(STUDENT);
                String label = STUDENT_PAGES.get(page);
                if (label != null && deeper) list.add(new Crumb(label, "/student/" + page));
            }
            default -> { return List.of(); }
        }
        return list;
    }
}
