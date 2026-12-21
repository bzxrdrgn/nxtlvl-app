package com.lmscrm.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A student's hand-in for an assignment: an answer, a file, or both. Handing in again replaces it. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"item_id", "student_id"}))
public class Submission implements StoredFile {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private ContentItem item;

    @ManyToOne(optional = false)
    private AppUser student;

    @Column(length = 8000)
    private String answer;

    private String storedFileName;
    private String originalFileName;
    private String contentType;
    private Long sizeBytes;

    private LocalDateTime submittedAt = LocalDateTime.now();

    /** Set once a teacher grades it. */
    @ManyToOne
    private Grade grade;

    public boolean hasFile() { return storedFileName != null; }

    public boolean isLate() {
        return item.getDueDate() != null && submittedAt.toLocalDate().isAfter(item.getDueDate());
    }

    public Long getId() { return id; }
    public ContentItem getItem() { return item; }
    public void setItem(ContentItem item) { this.item = item; }
    public AppUser getStudent() { return student; }
    public void setStudent(AppUser student) { this.student = student; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    @Override public String getStoredFileName() { return storedFileName; }
    public void setStoredFileName(String storedFileName) { this.storedFileName = storedFileName; }
    @Override public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }
    @Override public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
    public Grade getGrade() { return grade; }
    public void setGrade(Grade grade) { this.grade = grade; }
}
