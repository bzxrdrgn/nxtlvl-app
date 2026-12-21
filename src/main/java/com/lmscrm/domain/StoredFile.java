package com.lmscrm.domain;

/** Anything whose bytes live in file storage: course materials and assignment submissions. */
public interface StoredFile {
    String getStoredFileName();
    String getOriginalFileName();
    String getContentType();

    /** PDFs are shown in the page with pdf.js; other files are downloads. */
    default boolean isPdf() {
        return "application/pdf".equalsIgnoreCase(getContentType())
                || (getOriginalFileName() != null && getOriginalFileName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"));
    }
}
