package com.lmscrm.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

@Entity
public class Grade {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private AppUser student;

    @ManyToOne(optional = false)
    private Course course;

    /** Optional: the section (module) the assessment belongs to. */
    @ManyToOne
    private CourseSection section;

    /** Set when the grade comes from an assignment students handed in online. */
    @ManyToOne
    private ContentItem item;

    /** e.g. "Quiz 1", "Midterm", "Final project". */
    @NotBlank
    private String assessment;

    @PositiveOrZero
    private double score;

    @Positive
    private double maxScore = 100;

    private LocalDate gradedOn = LocalDate.now();

    @Column(length = 2000)
    private String feedback;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public CourseSection getSection() { return section; }
    public void setSection(CourseSection section) { this.section = section; }
    public ContentItem getItem() { return item; }
    public void setItem(ContentItem item) { this.item = item; }
    public String getAssessment() { return assessment; }
    public void setAssessment(String assessment) { this.assessment = assessment; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public double getMaxScore() { return maxScore; }
    public void setMaxScore(double maxScore) { this.maxScore = maxScore; }
    public LocalDate getGradedOn() { return gradedOn; }
    public void setGradedOn(LocalDate gradedOn) { this.gradedOn = gradedOn; }
    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }

    public double getPercent() { return maxScore <= 0 ? 0 : Math.round(score / maxScore * 1000) / 10.0; }

    public GradeBand getBand() { return GradeBand.of(getPercent()); }

    public String getColor() { return getBand().getColor(); }

    public String getLetter() {
        double p = getPercent();
        if (p >= 90) return "A";
        if (p >= 80) return "B";
        if (p >= 70) return "C";
        if (p >= 60) return "D";
        return "F";
    }
}
