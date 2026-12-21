package com.lmscrm.domain;

public enum ExpenseCategory {
    TEACHER("Teacher pay"),
    SALARIES("Staff salaries"),
    RENT("Rent & utilities"),
    MARKETING("Marketing"),
    SOFTWARE("Software & tools"),
    OTHER("Other");

    private final String label;

    ExpenseCategory(String label) { this.label = label; }

    public String getLabel() { return label; }
}
