package com.lmscrm.domain;

/** Good grades are green (80%+), decent yellow (60-79%), poor red (below 60%). */
public enum GradeBand {
    GOOD("Good", "green"),
    DECENT("Decent", "yellow"),
    POOR("Poor", "red");

    public static final double GOOD_FROM = 80;
    public static final double DECENT_FROM = 60;

    private final String label;
    private final String color;

    GradeBand(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }

    public static GradeBand of(double percent) {
        if (percent >= GOOD_FROM) return GOOD;
        if (percent >= DECENT_FROM) return DECENT;
        return POOR;
    }

    /** CSS color name for a percentage, or gray when there is nothing to show. */
    public static String colorOf(Double percent) {
        return percent == null ? "gray" : of(percent).color;
    }
}
