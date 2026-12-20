package com.lmscrm.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "course_id"}))
public class Enrollment {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private AppUser student;

    @ManyToOne(optional = false)
    private Course course;

    private LocalDateTime enrolledAt = LocalDateTime.now();

    public Enrollment() {}
    public Enrollment(AppUser student, Course course) { this.student = student; this.course = course; }

    public Long getId() { return id; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public LocalDateTime getEnrolledAt() { return enrolledAt; }
}
