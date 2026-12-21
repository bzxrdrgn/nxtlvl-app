package com.lmscrm.domain;

/** Sales pipeline. Colors: to contact gray, reached yellow, signed green, dismissed red. */
public enum LeadStage {
    TO_CONTACT("Need to message", "gray"),
    REACHED("Client reached", "yellow"),
    SIGNED("Signed contract", "green"),
    DISMISSED("Dismissed", "red");

    private final String label;
    private final String color;

    LeadStage(String label, String color) { this.label = label; this.color = color; }

    public String getLabel() { return label; }
    public String getColor() { return color; }
}
