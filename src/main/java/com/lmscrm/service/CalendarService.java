package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.ContentItemRepository;
import com.lmscrm.repository.LessonRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;
import java.util.function.Function;

/**
 * The LMS calendar: lessons, assignment deadlines and exam deadlines of a set of courses, laid out as a month grid
 * (weeks start on Monday) plus a list. Deadlines come straight from the assignments' due dates, so they appear
 * automatically.
 */
@Service
public class CalendarService {

    /** Something on the calendar. kind: LESSON, ASSIGNMENT or EXAM. */
    public record Event(LocalDate date, String time, String kind, String title, String course, String link, String color) {
        public String getKindLabel() {
            return switch (kind) { case "LESSON" -> "Lesson"; case "EXAM" -> "Exam"; default -> "Due"; };
        }
    }

    public record Day(LocalDate date, boolean inMonth, boolean today, List<Event> events) {
        public int getNumber() { return date.getDayOfMonth(); }
    }

    public record Month(YearMonth month, String title, List<String> weekdays, List<List<Day>> weeks, List<Event> events,
                        String prev, String next, String current) {}

    /** Turns an event target into a link for the side the calendar is shown on. */
    public record Links(Function<Lesson, String> lesson, Function<ContentItem, String> item) {}

    public static final String LESSON_COLOR = "blue", ASSIGNMENT_COLOR = "orange", EXAM_COLOR = "purple";

    private final LessonRepository lessons;
    private final ContentItemRepository items;

    public CalendarService(LessonRepository lessons, ContentItemRepository items) {
        this.lessons = lessons;
        this.items = items;
    }

    public static YearMonth parseMonth(String s) {
        try { return s == null || s.isBlank() ? YearMonth.now() : YearMonth.parse(s); }
        catch (RuntimeException e) { return YearMonth.now(); }
    }

    /** Events between two dates (inclusive) for the given courses; null means every course. */
    public List<Event> events(Collection<Long> courseIds, LocalDate from, LocalDate to, Links links) {
        List<Event> out = new ArrayList<>();
        if (courseIds != null && courseIds.isEmpty()) return out;
        List<Lesson> ls = courseIds == null ? lessons.findByDateBetweenOrderByDateAscStartTimeAsc(from, to)
                : lessons.findByCourseIdInAndDateBetweenOrderByDateAscStartTimeAsc(courseIds, from, to);
        for (Lesson l : ls)
            out.add(new Event(l.getDate(), l.getTimeLabel(), "LESSON", l.getTitle(), l.getCourse().getTitle(),
                    links.lesson().apply(l), LESSON_COLOR));
        List<ContentItem> as = courseIds == null ? items.findByType(ContentType.ASSIGNMENT)
                : items.findByTypeAndSectionCourseIdIn(ContentType.ASSIGNMENT, courseIds);
        for (ContentItem it : as) {
            LocalDate d = it.getDueDate();
            if (d == null || d.isBefore(from) || d.isAfter(to)) continue;
            out.add(new Event(d, "", it.isExam() ? "EXAM" : "ASSIGNMENT", it.getTitle(), it.getSection().getCourse().getTitle(),
                    links.item().apply(it), it.isExam() ? EXAM_COLOR : ASSIGNMENT_COLOR));
        }
        // Deadlines first on a day, then lessons by time.
        out.sort(Comparator.comparing(Event::date)
                .thenComparing(e -> e.kind().equals("LESSON") ? 1 : 0)
                .thenComparing(e -> e.time() == null ? "" : e.time()));
        return out;
    }

    public Month month(YearMonth ym, Collection<Long> courseIds, Links links) {
        LocalDate first = ym.atDay(1);
        LocalDate start = first.minusDays(first.getDayOfWeek().getValue() - 1L);
        LocalDate last = ym.atEndOfMonth();
        LocalDate end = last.plusDays(7L - last.getDayOfWeek().getValue());
        List<Event> all = events(courseIds, start, end, links);
        Map<LocalDate, List<Event>> byDay = new HashMap<>();
        for (Event e : all) byDay.computeIfAbsent(e.date(), k -> new ArrayList<>()).add(e);
        LocalDate today = LocalDate.now();
        List<List<Day>> weeks = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusWeeks(1)) {
            List<Day> week = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                LocalDate x = d.plusDays(i);
                week.add(new Day(x, YearMonth.from(x).equals(ym), x.equals(today), byDay.getOrDefault(x, List.of())));
            }
            weeks.add(week);
        }
        List<String> weekdays = new ArrayList<>();
        for (DayOfWeek w : DayOfWeek.values()) weekdays.add(w.getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
        String title = ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear();
        List<Event> inMonth = all.stream().filter(e -> YearMonth.from(e.date()).equals(ym)).toList();
        return new Month(ym, title, weekdays, weeks, inMonth, ym.minusMonths(1).toString(), ym.plusMonths(1).toString(),
                YearMonth.now().toString());
    }
}
