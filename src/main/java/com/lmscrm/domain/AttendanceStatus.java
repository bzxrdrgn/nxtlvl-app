package com.lmscrm.domain;

/** Attendance marks, with Apple system colors: present green, late yellow, absent red, excused blue. */
public enum AttendanceStatus {
    PRESENT("Present", "green"),
    LATE("Late", "yellow"),
    ABSENT("Absent", "red"),
    EXCUSED("Excused", "blue");

    private final String label;
    private final String color;

    AttendanceStatus(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }
    /** Counts as attended for the attendance rate. */
    public boolean isAttended() { return this == PRESENT || this == LATE; }
}
