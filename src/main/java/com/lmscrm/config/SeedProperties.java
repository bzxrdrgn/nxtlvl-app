package com.lmscrm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * First-run accounts. The admin account is always created on an empty database;
 * demo data (sample students, courses, grades and payments) only when demo=true.
 */
@ConfigurationProperties(prefix = "app.seed")
public record SeedProperties(String adminEmail, String adminPassword, boolean demo) {
    public SeedProperties {
        if (adminEmail == null || adminEmail.isBlank()) adminEmail = "admin@lms.local";
        if (adminPassword == null || adminPassword.isBlank()) adminPassword = "admin123";
    }
}
