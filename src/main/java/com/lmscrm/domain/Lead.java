package com.lmscrm.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A potential client in the sales pipeline. Becomes a student once they sign. */
@Entity
@Table(name = "sales_lead")
public class Lead {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    private String email;
    private String phone;

    /** Where they came from: Instagram, referral, website... */
    private String source;

    /** The course they are interested in. */
    @ManyToOne
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeadStage stage = LeadStage.TO_CONTACT;

    @Column(length = 4000)
    private String notes;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime stageChangedAt = LocalDateTime.now();

    /** The student account created from this lead, once they signed. */
    @ManyToOne
    private AppUser student;

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email == null || email.isBlank() ? null : email.trim().toLowerCase(); }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }
    public LeadStage getStage() { return stage; }
    public void setStage(LeadStage stage) {
        if (stage != this.stage) stageChangedAt = LocalDateTime.now();
        this.stage = stage;
    }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getStageChangedAt() { return stageChangedAt; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
}
