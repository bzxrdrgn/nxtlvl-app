package com.lmscrm.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A week (Monday to Sunday), month, quarter or year. end is exclusive. */
public record Period(Granularity granularity, LocalDate start, LocalDate end) {

    public enum Granularity {
        WEEK("Week"), MONTH("Month"), QUARTER("Quarter"), YEAR("Year");

        private final String label;
        Granularity(String label) { this.label = label; }
        public String getLabel() { return label; }

        /** How many periods the trend charts show. */
        public int trendLength() {
            return switch (this) { case WEEK -> 12; case MONTH -> 12; case QUARTER -> 8; case YEAR -> 5; };
        }

        public static Granularity parse(String s, Granularity fallback) {
            if (s == null) return fallback;
            for (Granularity g : values()) if (g.name().equalsIgnoreCase(s)) return g;
            return fallback;
        }
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);

    public static Period containing(Granularity g, LocalDate d) {
        return switch (g) {
            case WEEK -> {
                LocalDate s = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new Period(g, s, s.plusWeeks(1));
            }
            case MONTH -> {
                LocalDate s = d.withDayOfMonth(1);
                yield new Period(g, s, s.plusMonths(1));
            }
            case QUARTER -> {
                LocalDate s = LocalDate.of(d.getYear(), (d.get(IsoFields.QUARTER_OF_YEAR) - 1) * 3 + 1, 1);
                yield new Period(g, s, s.plusMonths(3));
            }
            case YEAR -> {
                LocalDate s = LocalDate.of(d.getYear(), 1, 1);
                yield new Period(g, s, s.plusYears(1));
            }
        };
    }

    public Period shift(int n) {
        LocalDate s = switch (granularity) {
            case WEEK -> start.plusWeeks(n);
            case MONTH -> start.plusMonths(n);
            case QUARTER -> start.plusMonths(3L * n);
            case YEAR -> start.plusYears(n);
        };
        return containing(granularity, s);
    }

    public Period previous() { return shift(-1); }
    public Period next() { return shift(1); }

    public boolean contains(LocalDate d) { return d != null && !d.isBefore(start) && d.isBefore(end); }

    public boolean isCurrent() { return contains(LocalDate.now()); }

    public boolean isFuture() { return start.isAfter(LocalDate.now()); }

    /** The last {@code n} periods, oldest first, ending with this one. */
    public List<Period> trailing(int n) {
        List<Period> list = new ArrayList<>();
        for (int i = n - 1; i >= 0; i--) list.add(shift(-i));
        return list;
    }

    /** Value for the "date" request parameter that opens this period. */
    public String getIso() { return start.toString(); }

    public String getLabel() {
        return switch (granularity) {
            case WEEK -> "Week of " + start.format(DAY);
            case MONTH -> start.format(MONTH);
            case QUARTER -> "Q" + start.get(IsoFields.QUARTER_OF_YEAR) + " " + start.getYear();
            case YEAR -> String.valueOf(start.getYear());
        };
    }

    public String getShortLabel() {
        return switch (granularity) {
            case WEEK -> start.format(SHORT_DAY);
            case MONTH -> start.format(SHORT_MONTH);
            case QUARTER -> "Q" + start.get(IsoFields.QUARTER_OF_YEAR) + " " + String.valueOf(start.getYear()).substring(2);
            case YEAR -> String.valueOf(start.getYear());
        };
    }

    public String getRangeLabel() {
        return start.format(DAY) + " – " + end.minusDays(1).format(DAY);
    }
}
