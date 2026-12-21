package com.lmscrm.domain;

/** Colors: due and overdue red, received green, partial / in process yellow, refunds purple and gray. */
public enum PaymentStatus {
    PENDING("Due", "red"),
    PARTIAL("Partial / in process", "yellow"),
    PAID("Received", "green"),
    OVERDUE("Overdue", "red"),
    REFUND_DUE("Refund due", "purple"),
    REFUNDED("Refunded", "gray");

    private final String label;
    private final String color;

    PaymentStatus(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }
}
