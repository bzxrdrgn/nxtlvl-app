package com.lmscrm.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One student's mark for one lesson. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"lesson_id", "student_id"}))
public class Attendance {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Lesson lesson;

    @ManyToOne(optional = false)
    private AppUser student;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttendanceStatus status;

    private String note;

    private LocalDateTime markedAt = LocalDateTime.now();

    public Attendance() {}
    public Attendance(Lesson lesson, AppUser student) { this.lesson = lesson; this.student = student; }

    public Long getId() { return id; }
    public Lesson getLesson() { return lesson; }
    public AppUser getStudent() { return student; }
    public AttendanceStatus getStatus() { return status; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDateTime getMarkedAt() { return markedAt; }
    public void setMarkedAt(LocalDateTime markedAt) { this.markedAt = markedAt; }
}
