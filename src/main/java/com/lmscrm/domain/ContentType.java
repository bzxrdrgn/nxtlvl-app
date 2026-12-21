package com.lmscrm.domain;

/** What a piece of course content is. */
public enum ContentType {
    VIDEO("Video"),
    FILE("File"),
    ASSIGNMENT("Assignment"),
    TEXT("Reading");

    private final String label;

    ContentType(String label) { this.label = label; }

    public String getLabel() { return label; }
}
