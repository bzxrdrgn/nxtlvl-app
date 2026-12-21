package com.lmscrm.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;

/** A short message from the school to the students of a course (or everyone when course is null). */
@Entity
public class Announcement {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Course course;

    @NotBlank
    private String title;

    @Column(length = 4000)
    private String body;

    private LocalDateTime postedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public LocalDateTime getPostedAt() { return postedAt; }

    /** The message split into text and embedded YouTube videos. */
    public java.util.List<RichText.Part> getBodyParts() { return RichText.parts(getBody()); }
}
