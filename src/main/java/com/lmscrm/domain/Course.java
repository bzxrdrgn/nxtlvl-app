package com.lmscrm.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
public class Course {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String title;

    @Column(length = 4000)
    private String description;

    @PositiveOrZero
    private BigDecimal price = BigDecimal.ZERO;

    /** Price in Kyrgyz som for buying the course online with Finik QR; empty = not sold online. */
    private BigDecimal onlinePrice;

    private boolean published = true;

    /** Who teaches it (optional). */
    @ManyToOne
    private Teacher teacher;

    /**
     * Course key: a password a teacher enters to get edit access to this course. Only its hash is stored
     * (see CourseKeys); null when the course has no key.
     */
    private String accessKeyHash;

    /** Teachers who unlocked the course with its key; they can edit it like its own teacher. */
    @ManyToMany
    @JoinTable(name = "course_editor", joinColumns = @JoinColumn(name = "course_id"),
            inverseJoinColumns = @JoinColumn(name = "teacher_id"))
    private Set<Teacher> editors = new LinkedHashSet<>();

    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public BigDecimal getOnlinePrice() { return onlinePrice; }
    public void setOnlinePrice(BigDecimal onlinePrice) { this.onlinePrice = onlinePrice; }
    /** Students can buy access online when the course is visible and has an online price. */
    public boolean isForSale() { return published && onlinePrice != null && onlinePrice.signum() > 0; }
    public Teacher getTeacher() { return teacher; }
    public void setTeacher(Teacher teacher) { this.teacher = teacher; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public String getAccessKeyHash() { return accessKeyHash; }
    public void setAccessKeyHash(String accessKeyHash) { this.accessKeyHash = accessKeyHash; }
    public boolean isLocked() { return accessKeyHash != null; }
    public Set<Teacher> getEditors() { return editors; }

    /** True when this teacher teaches the course or unlocked it with its key. */
    public boolean canEdit(Teacher t) {
        if (t == null) return false;
        if (teacher != null && teacher.getId().equals(t.getId())) return true;
        return editors.stream().anyMatch(e -> e.getId().equals(t.getId()));
    }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
