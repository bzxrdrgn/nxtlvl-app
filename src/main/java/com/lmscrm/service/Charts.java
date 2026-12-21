package com.lmscrm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Small view models for the CSS charts in templates/fragments/charts.html. */
public final class Charts {
    private Charts() {}

    /** One colored part of a stacked bar, with its legend entry. */
    public record Segment(String label, double value, String color, String display) {
        public static Segment of(String label, long count, String color) {
            return new Segment(label, count, color, String.valueOf(count));
        }
        public static Segment money(String label, BigDecimal amount, String color) {
            return new Segment(label, amount.doubleValue(), color, Money.format(amount));
        }
    }

    /** A stacked bar: the parts sized by their share of the total. */
    public record Breakdown(List<Segment> segments) {
        public double total() { return segments.stream().mapToDouble(Segment::value).sum(); }
        public boolean isEmpty() { return total() <= 0; }
        public double share(Segment s) { return isEmpty() ? 0 : Math.round(s.value() / total() * 1000) / 10.0; }
    }

    /** One group of a vertical bar chart (for example one month): several colored bars side by side. */
    public record Group(String label, List<Segment> bars, String note, String noteColor) {}

    public record Columns(List<Group> groups) {
        public double max() {
            return groups.stream().flatMap(g -> g.bars().stream()).mapToDouble(s -> Math.abs(s.value())).max().orElse(0);
        }
        public double height(Segment s) {
            double m = max();
            return m <= 0 ? 0 : Math.round(Math.abs(s.value()) / m * 1000) / 10.0;
        }
    }

    /** One key figure in a list: grouped (for the filter), colored, optionally linking to the details. */
    public record Figure(String group, String label, String value, String color, String link, String note) {
        public static Figure of(String group, String label, String value, String color, String link) {
            return new Figure(group, label, value, color, link, null);
        }
        public Figure withNote(String n) { return new Figure(group, label, value, color, link, n); }
    }

    /** A ribbon tab: the section it opens, its name and a headline value. */
    public record Tab(String key, String label, String value, String color) {}

    /** The distinct groups of a list of figures, in order of first appearance. */
    public static List<String> groupsOf(List<Figure> figures) {
        return figures.stream().map(Figure::group).distinct().toList();
    }

    public static final class Money {
        private Money() {}
        public static String format(BigDecimal v) {
            if (v == null) return "0";
            return String.format(java.util.Locale.US, "%,.2f", v.setScale(2, RoundingMode.HALF_UP));
        }
    }
}
