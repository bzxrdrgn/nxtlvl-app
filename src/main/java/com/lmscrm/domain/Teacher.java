package com.lmscrm.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;

/** Someone who teaches courses and gets paid for it. Teachers don't sign in; they are a CRM record. */
@Entity
public class Teacher {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String fullName;

    private String email;
    private String phone;

    /** What they teach, e.g. "Java, Spring". */
    private String subjects;

    @Column(length = 2000)
    private String notes;

    /** Boxed so the column can be added to an existing table; null counts as active. */
    private Boolean active = Boolean.TRUE;

    private LocalDateTime createdAt = LocalDateTime.now();

    /** The sign-in account for the teacher side of the LMS; empty until an admin creates one. */
    @OneToOne
    private AppUser account;

    public Teacher() {}
    public Teacher(String fullName) { this.fullName = fullName; }

    public boolean isActive() { return active == null || active; }
    public String getStatusLabel() { return isActive() ? "Active" : "Inactive"; }
    public String getColor() { return isActive() ? "green" : "gray"; }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName == null ? null : fullName.trim(); }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email == null || email.isBlank() ? null : email.trim().toLowerCase(); }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getSubjects() { return subjects; }
    public void setSubjects(String subjects) { this.subjects = subjects; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public AppUser getAccount() { return account; }
    public void setAccount(AppUser account) { this.account = account; }
}
