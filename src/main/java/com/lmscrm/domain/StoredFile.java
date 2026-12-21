package com.lmscrm.domain;

/** Anything whose bytes live in file storage: course materials and assignment submissions. */
public interface StoredFile {
    String getStoredFileName();
    String getOriginalFileName();
    String getContentType();
}
