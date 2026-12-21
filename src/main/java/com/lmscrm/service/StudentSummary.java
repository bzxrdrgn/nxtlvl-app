package com.lmscrm.service;

import com.lmscrm.domain.AppUser;

import java.math.BigDecimal;

/** One row of the performance table: how a student is doing academically and financially. */
public record StudentSummary(
        AppUser student,
        int courses,
        int gradedItems,
        Double averagePercent,
        BigDecimal paid,
        BigDecimal outstanding,
        int overduePayments) {

    public boolean atRisk() {
        return (averagePercent != null && averagePercent < 60) || overduePayments > 0;
    }

    public String averageColor() { return com.lmscrm.domain.GradeBand.colorOf(averagePercent); }

    public String averageLabel() {
        return averagePercent == null ? "–" : String.format("%.1f%%", averagePercent);
    }
}
