package com.lmscrm.domain;

import jakarta.persistence.*;

/** A chapter or module of a course. Holds videos, files, readings and assignments. */
@Entity
@Table(name = "course_section")
public class CourseSection {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Course course;

    @Column(nullable = false)
    private String title;

    @Column(length = 2000)
    private String description;

    private Integer position = 0;

    public Long getId() { return id; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getPosition() { return position == null ? 0 : position; }
    public void setPosition(int position) { this.position = position; }
}
