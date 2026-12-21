package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.AttendanceRepository;
import com.lmscrm.repository.EnrollmentRepository;
import com.lmscrm.repository.LessonRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/** Lesson scheduling and attendance registers. */
@Service
public class LessonService {

    public static final int MAX_WEEKS = 52;

    private final LessonRepository lessons;
    private final AttendanceRepository attendance;
    private final EnrollmentRepository enrollments;

    public LessonService(LessonRepository lessons, AttendanceRepository attendance, EnrollmentRepository enrollments) {
        this.lessons = lessons;
        this.attendance = attendance;
        this.enrollments = enrollments;
    }

    public Lesson get(Long id) { return lessons.findById(id).orElseThrow(() -> new NotFoundException("Lesson")); }

    /** Schedules one lesson, or the same lesson every week for the given number of weeks. */
    @Transactional
    public List<Lesson> schedule(Course c, String title, LocalDate date, LocalTime start, LocalTime end,
                                 String location, String notes, int weeks) {
        if (date == null) throw new IllegalArgumentException("Pick the date of the lesson.");
        check(start, end);
        int n = Math.max(1, Math.min(MAX_WEEKS, weeks));
        String name = title == null || title.isBlank() ? "Lesson" : title.trim();
        List<Lesson> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Lesson l = new Lesson();
            l.setCourse(c);
            l.setTitle(n > 1 ? name + " (" + (i + 1) + "/" + n + ")" : name);
            l.setDate(date.plusWeeks(i));
            l.setStartTime(start);
            l.setEndTime(end);
            l.setLocation(blankToNull(location));
            l.setNotes(blankToNull(notes));
            out.add(lessons.save(l));
        }
        return out;
    }

    @Transactional
    public void update(Lesson l, String title, LocalDate date, LocalTime start, LocalTime end, String location, String notes) {
        if (date == null) throw new IllegalArgumentException("Pick the date of the lesson.");
        check(start, end);
        if (title != null && !title.isBlank()) l.setTitle(title.trim());
        l.setDate(date);
        l.setStartTime(start);
        l.setEndTime(end);
        l.setLocation(blankToNull(location));
        l.setNotes(blankToNull(notes));
        lessons.save(l);
    }

    @Transactional
    public void delete(Lesson l) {
        attendance.deleteByLessonId(l.getId());
        lessons.delete(l);
    }

    private static void check(LocalTime start, LocalTime end) {
        if (end != null && start == null) throw new IllegalArgumentException("Add a start time, or leave both times empty.");
        if (start != null && end != null && !end.isAfter(start)) throw new IllegalArgumentException("The lesson must end after it starts.");
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    // ------------------------------------------------------------ attendance

    /** One line of the register: an enrolled student and their mark (null when not marked yet). */
    public record RegisterRow(AppUser student, Attendance mark) {
        public String getStatus() { return mark == null ? null : mark.getStatus().name(); }
    }

    /** Everyone enrolled in the course, plus anyone who was marked before they left it. */
    public List<RegisterRow> register(Lesson l) {
        Map<Long, Attendance> marks = new HashMap<>();
        for (Attendance a : attendance.findByLessonId(l.getId())) marks.put(a.getStudent().getId(), a);
        Map<Long, RegisterRow> rows = new LinkedHashMap<>();
        for (Enrollment e : enrollments.findByCourseIdOrderByStudentFullNameAsc(l.getCourse().getId()))
            rows.put(e.getStudent().getId(), new RegisterRow(e.getStudent(), marks.get(e.getStudent().getId())));
        for (Attendance a : marks.values()) rows.putIfAbsent(a.getStudent().getId(), new RegisterRow(a.getStudent(), a));
        return new ArrayList<>(rows.values());
    }

    /**
     * Saves the register. statuses maps student id to PRESENT/LATE/ABSENT/EXCUSED, or "" to clear a mark.
     * Only students on the register can be marked.
     */
    @Transactional
    public int saveRegister(Lesson l, Map<Long, String> statuses, Map<Long, String> notes) {
        int saved = 0;
        for (RegisterRow r : register(l)) {
            Long id = r.student().getId();
            if (!statuses.containsKey(id)) continue;
            String v = statuses.get(id);
            if (v == null || v.isBlank()) {
                if (r.mark() != null) attendance.delete(r.mark());
                continue;
            }
            AttendanceStatus st = AttendanceStatus.valueOf(v);
            Attendance a = r.mark() != null ? r.mark() : new Attendance(l, r.student());
            boolean changed = a.getStatus() != st;
            a.setStatus(st);
            String note = notes.get(id);
            a.setNote(note == null || note.isBlank() ? null : note.trim());
            if (changed) a.setMarkedAt(java.time.LocalDateTime.now());
            attendance.save(a);
            saved++;
        }
        return saved;
    }

    /** Marks everyone on the register who isn't marked yet as present. */
    @Transactional
    public int markRestPresent(Lesson l) {
        int n = 0;
        for (RegisterRow r : register(l)) {
            if (r.mark() != null) continue;
            Attendance a = new Attendance(l, r.student());
            a.setStatus(AttendanceStatus.PRESENT);
            attendance.save(a);
            n++;
        }
        return n;
    }

    /** Totals of a set of marks; the rate counts present and late as attended, and leaves excused out. */
    public record Summary(int present, int late, int absent, int excused) {
        public int getMarked() { return present + late + absent + excused; }
        public Integer getRate() {
            int counted = present + late + absent;
            return counted == 0 ? null : (int) Math.round(100.0 * (present + late) / counted);
        }
        public String getColor() {
            Integer r = getRate();
            return r == null ? "gray" : r >= 90 ? "green" : r >= 75 ? "yellow" : "red";
        }
        public String getRateLabel() { return getRate() == null ? "–" : getRate() + "%"; }
    }

    public static Summary summarize(Collection<Attendance> marks) {
        int p = 0, lt = 0, ab = 0, ex = 0;
        for (Attendance a : marks) {
            switch (a.getStatus()) {
                case PRESENT -> p++;
                case LATE -> lt++;
                case ABSENT -> ab++;
                case EXCUSED -> ex++;
            }
        }
        return new Summary(p, lt, ab, ex);
    }

    public record StudentAttendance(AppUser student, Summary summary) {}

    /** Attendance per enrolled student in a course. */
    public List<StudentAttendance> courseAttendance(Course c) {
        Map<Long, List<Attendance>> by = new HashMap<>();
        for (Attendance a : attendance.findByLessonCourseId(c.getId()))
            by.computeIfAbsent(a.getStudent().getId(), k -> new ArrayList<>()).add(a);
        List<StudentAttendance> out = new ArrayList<>();
        for (Enrollment e : enrollments.findByCourseIdOrderByStudentFullNameAsc(c.getId()))
            out.add(new StudentAttendance(e.getStudent(), summarize(by.getOrDefault(e.getStudent().getId(), List.of()))));
        return out;
    }

    /** Summary per lesson of a course (lesson id -> totals). */
    public Map<Long, Summary> lessonSummaries(Course c) {
        Map<Long, List<Attendance>> by = new HashMap<>();
        for (Attendance a : attendance.findByLessonCourseId(c.getId()))
            by.computeIfAbsent(a.getLesson().getId(), k -> new ArrayList<>()).add(a);
        Map<Long, Summary> out = new HashMap<>();
        by.forEach((k, v) -> out.put(k, summarize(v)));
        return out;
    }

    public List<Attendance> marksOf(AppUser student, Course c) {
        return attendance.findByStudentIdAndLessonCourseId(student.getId(), c.getId()).stream()
                .sorted(Comparator.comparing((Attendance a) -> a.getLesson().getDate()).reversed()).toList();
    }

    public List<Lesson> lessonsOf(Course c) { return lessons.findByCourseIdOrderByDateAscStartTimeAsc(c.getId()); }
}
