package com.lmscrm.domain;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One piece of a section: a YouTube video, a file, a reading or an assignment students hand in. */
@Entity
@Table(name = "content_item")
public class ContentItem {

    private static final Pattern YOUTUBE = Pattern.compile(
            "(?:youtu\\.be/|youtube(?:-nocookie)?\\.com/(?:watch\\?(?:.*&)?v=|embed/|shorts/|live/|v/))([A-Za-z0-9_-]{11})");
    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private CourseSection section;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContentType type;

    @Column(nullable = false)
    private String title;

    /** Instructions, reading text or a video description. */
    @Column(length = 8000)
    private String body;

    private String youtubeId;

    /** The file (for FILE items) or the homework sheet (for assignments). */
    @ManyToOne
    private Material material;

    /** Assignments only. */
    private LocalDate dueDate;
    private Double maxScore;

    /** Assignments only: marks an exam (shown as "Exam" and on the calendar as an exam deadline). */
    private Boolean exam;

    private Integer position = 0;
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Accepts any common YouTube link (watch, youtu.be, shorts, embed, live) or a bare video id. */
    public static String parseYoutubeId(String urlOrId) {
        if (urlOrId == null) return null;
        String s = urlOrId.trim();
        if (YOUTUBE_ID.matcher(s).matches()) return s;
        Matcher m = YOUTUBE.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    public String getEmbedUrl() {
        return youtubeId == null ? null : "https://www.youtube-nocookie.com/embed/" + youtubeId + "?rel=0";
    }

    public String getWatchUrl() {
        return youtubeId == null ? null : "https://www.youtube.com/watch?v=" + youtubeId;
    }

    public boolean isAssignment() { return type == ContentType.ASSIGNMENT; }

    public boolean isExam() { return isAssignment() && Boolean.TRUE.equals(exam); }
    public void setExam(boolean exam) { this.exam = exam; }

    /** "Exam" for exams, otherwise the content type ("Assignment", "Video", ...). */
    public String getKindLabel() { return isExam() ? "Exam" : type.getLabel(); }

    /** The text split into text and embedded YouTube videos (links pasted into the text). */
    public java.util.List<RichText.Part> getBodyParts() { return RichText.parts(body); }

    public boolean isPastDue() { return dueDate != null && dueDate.isBefore(LocalDate.now()); }

    public double getMaxScoreOrDefault() { return maxScore == null || maxScore <= 0 ? 100 : maxScore; }

    public Long getId() { return id; }
    public CourseSection getSection() { return section; }
    public void setSection(CourseSection section) { this.section = section; }
    public ContentType getType() { return type; }
    public void setType(ContentType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getYoutubeId() { return youtubeId; }
    public void setYoutubeId(String youtubeId) { this.youtubeId = youtubeId; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public Double getMaxScore() { return maxScore; }
    public void setMaxScore(Double maxScore) { this.maxScore = maxScore; }
    public int getPosition() { return position == null ? 0 : position; }
    public void setPosition(int position) { this.position = position; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
