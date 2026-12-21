package com.lmscrm.domain;

/** Lifecycle of an enrolled student. Colors: active green, paused yellow, finished blue, cancelled red. */
public enum StudentStatus {
    ACTIVE("Active", "green"),
    PAUSED("Paused", "yellow"),
    FINISHED("Finished", "blue"),
    CANCELLED("Cancelled", "red");

    private final String label;
    private final String color;

    StudentStatus(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }
}
