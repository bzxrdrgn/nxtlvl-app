package com.lmscrm.domain;

/** An online (Finik QR) course purchase. Started gray, paid green, failed red. */
public enum OnlinePaymentStatus {
    STARTED("Waiting for payment", "gray"),
    PAID("Paid", "green"),
    FAILED("Couldn't start", "red");

    private final String label;
    private final String color;

    OnlinePaymentStatus(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }
}
