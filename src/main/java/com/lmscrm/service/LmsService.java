package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Course structure (sections and their content) and assignment hand-ins and grading. */
@Service
public class LmsService {

    private final CourseSectionRepository sections;
    private final ContentItemRepository items;
    private final SubmissionRepository submissions;
    private final GradeRepository grades;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final StorageService storage;

    public LmsService(CourseSectionRepository sections, ContentItemRepository items, SubmissionRepository submissions,
                      GradeRepository grades, MaterialRepository materials, EnrollmentRepository enrollments,
                      StorageService storage) {
        this.sections = sections;
        this.items = items;
        this.submissions = submissions;
        this.grades = grades;
        this.materials = materials;
        this.enrollments = enrollments;
        this.storage = storage;
    }

    /** A section with its content, in order. */
    public record SectionView(CourseSection section, List<ContentItem> items) {
        /** What the section holds, e.g. "2 videos · 1 file · 1 exam". */
        public String summary() {
            if (items.isEmpty()) return "Nothing added yet";
            long videos = items.stream().filter(i -> i.getType() == ContentType.VIDEO).count();
            long files = items.stream().filter(i -> i.getType() == ContentType.FILE).count();
            long readings = items.stream().filter(i -> i.getType() == ContentType.TEXT).count();
            long exams = items.stream().filter(ContentItem::isExam).count();
            long assignments = items.stream().filter(ContentItem::isAssignment).count() - exams;
            List<String> parts = new ArrayList<>();
            if (videos > 0) parts.add(videos + (videos == 1 ? " video" : " videos"));
            if (files > 0) parts.add(files + (files == 1 ? " file" : " files"));
            if (readings > 0) parts.add(readings + (readings == 1 ? " reading" : " readings"));
            if (assignments > 0) parts.add(assignments + (assignments == 1 ? " assignment" : " assignments"));
            if (exams > 0) parts.add(exams + (exams == 1 ? " exam" : " exams"));
            return String.join(" \u00b7 ", parts);
        }
    }

    /** One section with its neighbours, for the section page's previous/next links. */
    public record SectionPage(SectionView view, CourseSection previous, CourseSection next, int number, int total) {}

    /** The section page: the section's content plus the sections before and after it. */
    public SectionPage sectionPage(List<SectionView> outline, Long sectionId) {
        for (int i = 0; i < outline.size(); i++)
            if (outline.get(i).section().getId().equals(sectionId))
                return new SectionPage(outline.get(i), i > 0 ? outline.get(i - 1).section() : null,
                        i < outline.size() - 1 ? outline.get(i + 1).section() : null, i + 1, outline.size());
        throw new NotFoundException("Section");
    }

    public List<SectionView> outline(Long courseId) {
        Map<Long, List<ContentItem>> bySection = new HashMap<>();
        for (ContentItem i : items.findBySectionCourseIdOrderBySectionPositionAscPositionAscIdAsc(courseId))
            bySection.computeIfAbsent(i.getSection().getId(), k -> new ArrayList<>()).add(i);
        return sections.findByCourseIdOrderByPositionAscIdAsc(courseId).stream()
                .map(s -> new SectionView(s, bySection.getOrDefault(s.getId(), List.of()))).toList();
    }

    public CourseSection section(Long id) {
        return sections.findById(id).orElseThrow(() -> new NotFoundException("Section"));
    }

    public ContentItem item(Long id) {
        return items.findById(id).orElseThrow(() -> new NotFoundException("Content"));
    }

    @Transactional
    public CourseSection addSection(Course course, String title, String description) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Give the section a title.");
        CourseSection s = new CourseSection();
        s.setCourse(course);
        s.setTitle(title.trim());
        s.setDescription(description);
        s.setPosition(sections.findByCourseIdOrderByPositionAscIdAsc(course.getId()).size());
        return sections.save(s);
    }

    @Transactional
    public void renameSection(Long sectionId, String title, String description) {
        CourseSection s = section(sectionId);
        s.setTitle(title);
        s.setDescription(description == null || description.isBlank() ? null : description.trim());
    }

    @Transactional
    public void moveSection(Long sectionId, int delta) {
        CourseSection s = section(sectionId);
        List<CourseSection> list = new ArrayList<>(sections.findByCourseIdOrderByPositionAscIdAsc(s.getCourse().getId()));
        reorder(list, s, delta);
        for (int i = 0; i < list.size(); i++) list.get(i).setPosition(i);
    }

    @Transactional
    public void moveItem(Long itemId, int delta) {
        ContentItem it = item(itemId);
        List<ContentItem> list = new ArrayList<>(items.findBySectionIdOrderByPositionAscIdAsc(it.getSection().getId()));
        reorder(list, it, delta);
        for (int i = 0; i < list.size(); i++) list.get(i).setPosition(i);
    }

    private static <T> void reorder(List<T> list, T target, int delta) {
        int from = list.indexOf(target);
        int to = Math.max(0, Math.min(list.size() - 1, from + delta));
        if (from < 0 || from == to) return;
        list.remove(from);
        list.add(to, target);
    }

    /** An optional YouTube link on an assignment, reading or file: empty is fine, a non-YouTube link is not. */
    private static String optionalYoutube(String youtube) {
        if (youtube == null || youtube.isBlank()) return null;
        String id = ContentItem.parseYoutubeId(youtube);
        if (id == null) throw new IllegalArgumentException("That doesn't look like a YouTube link. Paste the address of the video page.");
        return id;
    }

    /** Adds a video, file, reading or assignment to a section. */
    @Transactional
    public ContentItem addItem(CourseSection section, ContentType type, String title, String body, String youtube,
                               FileUploads.Upload file, LocalDate dueDate, Double maxScore) {
        return addItem(section, type, title, body, youtube, file, dueDate, maxScore, false);
    }

    @Transactional
    public ContentItem addItem(CourseSection section, ContentType type, String title, String body, String youtube,
                               FileUploads.Upload file, LocalDate dueDate, Double maxScore, boolean exam) {
        ContentItem it = new ContentItem();
        it.setSection(section);
        it.setType(type);
        it.setBody(body == null || body.isBlank() ? null : body.trim());
        switch (type) {
            case VIDEO -> {
                String id = ContentItem.parseYoutubeId(youtube);
                if (id == null) throw new IllegalArgumentException("That doesn't look like a YouTube link. Paste the address of the video page.");
                it.setYoutubeId(id);
            }
            case FILE -> {
                if (file == null) throw new IllegalArgumentException("Choose a file to upload.");
            }
            case ASSIGNMENT -> {
                it.setYoutubeId(optionalYoutube(youtube));
                it.setExam(exam);
                it.setDueDate(dueDate);
                it.setMaxScore(maxScore == null || maxScore <= 0 ? 100.0 : maxScore);
            }
            case TEXT -> {
                it.setYoutubeId(optionalYoutube(youtube));
                if (it.getBody() == null && it.getYoutubeId() == null) throw new IllegalArgumentException("Write the reading text.");
            }
        }
        String fallback = file != null ? file.originalName() : type.getLabel();
        it.setTitle(title == null || title.isBlank() ? fallback : title.trim());
        if (file != null && (type == ContentType.FILE || type == ContentType.ASSIGNMENT)) {
            Material m = new Material();
            m.setCourse(section.getCourse());
            m.setTitle(it.getTitle());
            m.setStoredFileName(file.storedName());
            m.setOriginalFileName(file.originalName());
            m.setContentType(file.contentType());
            m.setSizeBytes(file.size());
            it.setMaterial(materials.save(m));
        }
        it.setPosition(items.findBySectionIdOrderByPositionAscIdAsc(section.getId()).size());
        return items.save(it);
    }

    @Transactional
    public void updateItem(Long itemId, String title, String body, String youtube, LocalDate dueDate, Double maxScore) {
        updateItem(itemId, title, body, youtube, dueDate, maxScore, null);
    }

    /** Saves an item; exam is only changed when given (assignments only). */
    @Transactional
    public void updateItem(Long itemId, String title, String body, String youtube, LocalDate dueDate, Double maxScore, Boolean exam) {
        ContentItem it = item(itemId);
        if (title != null && !title.isBlank()) it.setTitle(title.trim());
        it.setBody(body == null || body.isBlank() ? null : body.trim());
        if (it.getType() == ContentType.VIDEO && youtube != null && !youtube.isBlank()) {
            String id = ContentItem.parseYoutubeId(youtube);
            if (id == null) throw new IllegalArgumentException("That doesn't look like a YouTube link.");
            it.setYoutubeId(id);
        } else if (it.getType() != ContentType.VIDEO && youtube != null) {
            it.setYoutubeId(optionalYoutube(youtube)); // an empty field removes the video
        }
        if (it.isAssignment()) {
            if (exam != null) it.setExam(exam);
            it.setDueDate(dueDate);
            if (maxScore != null && maxScore > 0) it.setMaxScore(maxScore);
        }
    }

    @Transactional
    public void deleteItem(Long itemId) {
        ContentItem it = item(itemId);
        for (Submission s : submissions.findByItemIdOrderBySubmittedAtAsc(itemId)) deleteSubmission(s);
        // Scores already given stay in the gradebook; they just lose the link to the deleted assignment.
        for (Grade g : grades.findByItemId(itemId)) g.setItem(null);
        Material m = it.getMaterial();
        items.delete(it);
        items.flush();
        if (m != null) {
            storage.delete(m.getStoredFileName());
            materials.delete(m);
        }
    }

    @Transactional
    public void deleteSection(Long sectionId) {
        CourseSection s = section(sectionId);
        for (ContentItem it : items.findBySectionIdOrderByPositionAscIdAsc(sectionId)) deleteItem(it.getId());
        for (Grade g : grades.findBySectionId(sectionId)) g.setSection(null);
        sections.delete(s);
    }

    /** Removes every section, item and hand-in of a course (before the course itself is deleted). */
    @Transactional
    public void deleteCourseContent(Long courseId) {
        for (CourseSection s : sections.findByCourseIdOrderByPositionAscIdAsc(courseId)) deleteSection(s.getId());
    }

    private void deleteSubmission(Submission s) {
        if (s.hasFile()) storage.delete(s.getStoredFileName());
        submissions.delete(s);
    }

    @Transactional
    public void deleteSubmissionsOf(Long studentId) {
        for (Submission s : submissions.findByStudentId(studentId)) deleteSubmission(s);
    }

    /** A student hands in (or re-submits) an assignment. */
    @Transactional
    public Submission submit(AppUser student, ContentItem item, String answer, FileUploads.Upload file) {
        if (!item.isAssignment()) throw new IllegalArgumentException("This is not an assignment.");
        if ((answer == null || answer.isBlank()) && file == null)
            throw new IllegalArgumentException("Write an answer or attach a file.");
        Submission s = submissions.findByItemIdAndStudentId(item.getId(), student.getId()).orElseGet(Submission::new);
        if (s.getGrade() != null) throw new IllegalArgumentException("This assignment has already been graded.");
        s.setItem(item);
        s.setStudent(student);
        s.setAnswer(answer == null || answer.isBlank() ? null : answer.trim());
        if (file != null) {
            if (s.hasFile()) storage.delete(s.getStoredFileName());
            s.setStoredFileName(file.storedName());
            s.setOriginalFileName(file.originalName());
            s.setContentType(file.contentType());
            s.setSizeBytes(file.size());
        }
        s.setSubmittedAt(LocalDateTime.now());
        return submissions.save(s);
    }

    /** Grades an assignment for one student, whether or not they handed something in online. */
    @Transactional
    public Grade grade(ContentItem item, AppUser student, double score, String feedback) {
        double max = item.getMaxScoreOrDefault();
        if (score < 0 || score > max) throw new IllegalArgumentException("Score must be between 0 and " + fmt(max) + ".");
        Submission sub = submissions.findByItemIdAndStudentId(item.getId(), student.getId()).orElse(null);
        Grade g = grades.findByItemId(item.getId()).stream()
                .filter(x -> x.getStudent().getId().equals(student.getId())).findFirst().orElseGet(Grade::new);
        g.setStudent(student);
        g.setCourse(item.getSection().getCourse());
        g.setSection(item.getSection());
        g.setItem(item);
        g.setAssessment(item.getTitle());
        g.setScore(score);
        g.setMaxScore(max);
        g.setFeedback(feedback == null || feedback.isBlank() ? null : feedback.trim());
        g.setGradedOn(LocalDate.now());
        g = grades.save(g);
        if (sub != null) sub.setGrade(g);
        return g;
    }

    /** Assignments in the student's courses, with their hand-in, for the to-do list. */
    public record AssignmentRow(ContentItem item, Submission submission, Grade grade) {
        public String getStatus() {
            if (grade != null) return "Graded";
            if (submission != null) return "Handed in";
            return item.isPastDue() ? "Missing" : "To do";
        }
        public String getColor() {
            if (grade != null) return grade.getColor();
            if (submission != null) return "green";
            return item.isPastDue() ? "red" : "gray";
        }
    }

    public List<AssignmentRow> assignmentsFor(AppUser student, Collection<Long> courseIds) {
        if (courseIds.isEmpty()) return List.of();
        Map<Long, Submission> subs = new HashMap<>();
        for (Submission s : submissions.findByStudentId(student.getId())) subs.put(s.getItem().getId(), s);
        Map<Long, Grade> gradeByItem = new HashMap<>();
        for (Grade g : grades.findByStudentIdOrderByGradedOnDesc(student.getId()))
            if (g.getItem() != null) gradeByItem.put(g.getItem().getId(), g);
        return items.findByTypeAndSectionCourseIdIn(ContentType.ASSIGNMENT, courseIds).stream()
                .filter(i -> i.getSection().getCourse().isPublished())
                .sorted(Comparator.comparing(ContentItem::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(i -> new AssignmentRow(i, subs.get(i.getId()), gradeByItem.get(i.getId()))).toList();
    }

    /** Everyone enrolled in the assignment's course, with what they handed in and their grade. */
    public record RosterRow(AppUser student, Submission submission, Grade grade) {}

    public List<RosterRow> roster(ContentItem item) {
        Map<Long, Submission> subs = new HashMap<>();
        for (Submission s : submissions.findByItemIdOrderBySubmittedAtAsc(item.getId())) subs.put(s.getStudent().getId(), s);
        Map<Long, Grade> gs = new HashMap<>();
        for (Grade g : grades.findByItemId(item.getId())) gs.put(g.getStudent().getId(), g);
        return enrollments.findByCourseIdOrderByStudentFullNameAsc(item.getSection().getCourse().getId()).stream()
                .map(e -> new RosterRow(e.getStudent(), subs.get(e.getStudent().getId()), gs.get(e.getStudent().getId())))
                .toList();
    }

    private static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }
}
