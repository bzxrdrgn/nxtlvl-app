package com.lmscrm.service;

import com.lmscrm.domain.*;
import com.lmscrm.repository.*;
import com.lmscrm.service.Charts.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Calculations behind the dashboard, finance analytics and student performance analytics. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private final AppUserRepository users;
    private final EnrollmentRepository enrollments;
    private final GradeRepository grades;
    private final PaymentRepository payments;
    private final CourseRepository courses;
    private final ExpenseRepository expenses;
    private final LeadRepository leads;
    private final SubmissionRepository submissions;
    private final CourseSectionRepository sections;

    public AnalyticsService(AppUserRepository users, EnrollmentRepository enrollments, GradeRepository grades,
                            PaymentRepository payments, CourseRepository courses, ExpenseRepository expenses,
                            LeadRepository leads, SubmissionRepository submissions, CourseSectionRepository sections) {
        this.users = users;
        this.enrollments = enrollments;
        this.grades = grades;
        this.payments = payments;
        this.courses = courses;
        this.expenses = expenses;
        this.leads = leads;
        this.submissions = submissions;
        this.sections = sections;
    }

    // ---------------------------------------------------------------- students

    public StudentSummary summarize(AppUser s) {
        List<Grade> g = grades.findByStudentIdOrderByGradedOnDesc(s.getId());
        List<Payment> p = payments.findByStudentIdOrderByDueDateDesc(s.getId());
        Double avg = g.isEmpty() ? null : round1(g.stream().mapToDouble(Grade::getPercent).average().orElse(0));
        BigDecimal paid = sum(p.stream().map(Payment::getReceived));
        BigDecimal outstanding = sum(p.stream().map(Payment::getBalanceDue));
        int overdue = (int) p.stream().filter(Payment::isEffectivelyOverdue).count();
        int courseCount = enrollments.findByStudentIdOrderByEnrolledAtDesc(s.getId()).size();
        return new StudentSummary(s, courseCount, g.size(), avg, paid, outstanding, overdue);
    }

    public List<StudentSummary> allStudentSummaries() {
        return users.findByRoleOrderByFullNameAsc(Role.STUDENT).stream().map(this::summarize).toList();
    }

    // ---------------------------------------------------------------- dashboard

    public record Dashboard(long students, long activeStudents, long openLeads, long courses, long toGrade,
                            Double averageGrade, BigDecimal revenueThisMonth, BigDecimal profitThisMonth,
                            BigDecimal studentsOwe, BigDecimal teachersDue,
                            Breakdown studentStatus, Breakdown leadPipeline, Breakdown paymentStatus, Breakdown gradeBands,
                            Columns revenueTrend, List<StudentSummary> atRisk, List<Figure> figures) {
        public List<String> groups() { return Charts.groupsOf(figures); }
        public List<Figure> in(String group) { return figures.stream().filter(x -> x.group().equals(group)).toList(); }
        public String averageGradeLabel() { return averageGrade == null ? "–" : String.format("%.1f%%", averageGrade); }
        public String averageGradeColor() { return GradeBand.colorOf(averageGrade); }
    }

    public Dashboard dashboard() {
        List<AppUser> studentList = users.findByRoleOrderByFullNameAsc(Role.STUDENT);
        List<Payment> allPayments = payments.findAll();
        List<Grade> allGrades = grades.findAll();
        List<Lead> allLeads = leads.findAll();
        List<Expense> allExpenses = expenses.findAll();

        Breakdown studentStatus = new Breakdown(Arrays.stream(StudentStatus.values())
                .map(st -> Segment.of(st.getLabel(), studentList.stream().filter(u -> u.getStatus() == st).count(), st.getColor()))
                .toList());
        Breakdown pipeline = new Breakdown(Arrays.stream(LeadStage.values())
                .map(st -> Segment.of(st.getLabel(), allLeads.stream().filter(l -> l.getStage() == st).count(), st.getColor()))
                .toList());
        Breakdown paymentStatus = new Breakdown(List.of(
                Segment.money("Received", sum(allPayments.stream().map(Payment::getReceived)), "green"),
                Segment.money("Partial / in process", sum(allPayments.stream()
                        .filter(p -> p.getStatus() == PaymentStatus.PARTIAL).map(Payment::getBalanceDue)), "yellow"),
                Segment.money("Due", sum(allPayments.stream()
                        .filter(p -> p.getStatus() != PaymentStatus.PARTIAL).map(Payment::getBalanceDue)), "red")));
        Breakdown bands = gradeBands(allGrades);

        Period month = Period.containing(Period.Granularity.MONTH, LocalDate.now());
        Finance f = finance(month, allPayments, allExpenses);
        Columns trend = new Columns(month.trailing(6).stream().map(p -> {
            BigDecimal rev = revenue(p, allPayments);
            return new Group(p.getShortLabel(), List.of(Segment.money("Revenue", rev, "green")), null, null);
        }).toList());

        Double avg = allGrades.isEmpty() ? null : round1(allGrades.stream().mapToDouble(Grade::getPercent).average().orElse(0));
        List<StudentSummary> atRisk = studentList.stream().map(this::summarize).filter(StudentSummary::atRisk).toList();
        long openLeads = allLeads.stream().filter(l -> l.getStage() == LeadStage.TO_CONTACT || l.getStage() == LeadStage.REACHED).count();

        long toGrade = submissions.countByGradeIsNull();
        List<Figure> figs = new ArrayList<>();
        // Groups match the ribbon tabs of the CRM and LMS dashboards.
        String S = "Students", L = "Sales leads", P = "Payments", X = "Expenses", F = "Finance";
        String C = "Courses", T = "To grade", G = "Grades";
        figs.add(Figure.of(S, "All students", String.valueOf(studentList.size()), "gray", "/admin/students"));
        for (StudentStatus st : StudentStatus.values())
            figs.add(Figure.of(S, st.getLabel() + " students", String.valueOf(studentList.stream().filter(u -> u.getStatus() == st).count()),
                    st.getColor(), "/admin/students?status=" + st.name()));
        figs.add(Figure.of(S, "Students who need attention", String.valueOf(atRisk.size()), atRisk.isEmpty() ? "green" : "red", "#attention")
                .withNote("Average below 60% or an overdue payment"));
        for (LeadStage st : LeadStage.values())
            figs.add(Figure.of(L, st.getLabel(), String.valueOf(allLeads.stream().filter(l -> l.getStage() == st).count()), st.getColor(), "/admin/leads"));
        figs.add(Figure.of(P, "Students owe", Money.format(f.studentsOwe()), f.studentsOwe().signum() > 0 ? "red" : "green", "/admin/payments"));
        figs.add(Figure.of(P, "Overdue student payments", Money.format(f.studentsOverdue()), f.studentsOverdue().signum() > 0 ? "red" : "green", "/admin/payments?status=OVERDUE"));
        figs.add(Figure.of(P, "Partial payments still open", Money.format(sum(allPayments.stream()
                .filter(p -> p.getStatus() == PaymentStatus.PARTIAL).map(Payment::getBalanceDue))), "yellow", "/admin/payments?status=PARTIAL"));
        figs.add(Figure.of(P, "Refunds due to students", Money.format(f.refundsDue()), "purple", "/admin/payments?status=REFUND_DUE"));
        figs.add(Figure.of(X, "Expenses paid this month", Money.format(f.expensesPaid()), "red", "/admin/expenses?show=paid"));
        figs.add(Figure.of(X, "Due to teachers", Money.format(f.teachersDue()), f.teachersDue().signum() > 0 ? "red" : "green", "/admin/expenses?category=TEACHER&show=due"));
        figs.add(Figure.of(F, "Revenue this month", Money.format(f.revenue()), "green", "/admin/analytics/finance"));
        figs.add(Figure.of(F, "Expenses paid this month", Money.format(f.expensesPaid()), "red", "/admin/analytics/finance"));
        figs.add(Figure.of(F, "Profit this month", Money.format(f.profit()), f.profitColor(), "/admin/analytics/finance"));
        List<Course> courseList = courses.findAll();
        figs.add(Figure.of(C, "Courses", String.valueOf(courseList.size()), "gray", "/admin/courses"));
        figs.add(Figure.of(C, "Published", String.valueOf(courseList.stream().filter(Course::isPublished).count()), "green", "/admin/courses"));
        figs.add(Figure.of(C, "Drafts (hidden from students)", String.valueOf(courseList.stream().filter(c -> !c.isPublished()).count()), "yellow", "/admin/courses"));
        figs.add(Figure.of(C, "Enrollments", String.valueOf(enrollments.count()), "blue", "/admin/courses"));
        figs.add(Figure.of(T, "Hand-ins to grade", String.valueOf(toGrade), toGrade > 0 ? "blue" : "green", "/admin/submissions"));
        figs.add(Figure.of(G, "Average grade", avg == null ? "–" : String.format("%.1f%%", avg), GradeBand.colorOf(avg), "/admin/analytics/performance"));
        for (GradeBand b : GradeBand.values())
            figs.add(Figure.of(G, b.getLabel() + " grades", String.valueOf(allGrades.stream().filter(g -> g.getBand() == b).count()), b.getColor(), "/admin/analytics/performance?by=all"));

        return new Dashboard(studentList.size(),
                studentList.stream().filter(u -> u.getStatus() == StudentStatus.ACTIVE).count(),
                openLeads, courses.count(), toGrade, avg,
                f.revenue(), f.profit(), f.studentsOwe(), f.teachersDue(),
                studentStatus, pipeline, paymentStatus, bands, trend, atRisk, figs);
    }

    private static Breakdown gradeBands(List<Grade> list) {
        return new Breakdown(Arrays.stream(GradeBand.values())
                .map(b -> Segment.of(b.getLabel(), list.stream().filter(g -> g.getBand() == b).count(), b.getColor()))
                .toList());
    }

    // ---------------------------------------------------------------- finances

    /**
     * Money for one period, counted when it actually moved (cash basis): revenue on the day a payment came in,
     * refunds on the day they went out, expenses on the day they were paid. The "due" figures are as of today.
     */
    public record Finance(Period period, BigDecimal revenue, BigDecimal refundsPaid, BigDecimal expensesPaid,
                          BigDecimal teacherPayPaid, Map<ExpenseCategory, BigDecimal> expensesByCategory,
                          BigDecimal studentsOwe, BigDecimal studentsOverdue, BigDecimal teachersDue,
                          BigDecimal otherBillsDue, BigDecimal refundsDue) {
        public BigDecimal profit() { return revenue.subtract(refundsPaid).subtract(expensesPaid); }

        /** The period's numbers and what is owed now, as one list. */
        public List<Figure> figures() {
            String P = "This period", O = "Owed right now";
            List<Figure> l = new ArrayList<>();
            l.add(Figure.of(P, "Revenue (payments received)", Money.format(revenue), "green", null));
            l.add(Figure.of(P, "Expenses paid", Money.format(expensesPaid), "red", "/admin/expenses?show=paid"));
            for (var e : expensesByCategory.entrySet())
                if (e.getValue().signum() > 0)
                    l.add(Figure.of(P, "Expenses: " + e.getKey().getLabel(), Money.format(e.getValue()), "orange", "/admin/expenses?category=" + e.getKey().name()));
            l.add(Figure.of(P, "Refunds paid out", Money.format(refundsPaid), "purple", "/admin/payments?status=REFUNDED"));
            l.add(Figure.of(P, "Profit", Money.format(profit()), profitColor(), null).withNote("Revenue minus expenses and refunds"));
            l.add(Figure.of(O, "Payments due by students", Money.format(studentsOwe), studentsOwe.signum() > 0 ? "red" : "green", "#students-owe"));
            l.add(Figure.of(O, "of which overdue", Money.format(studentsOverdue), studentsOverdue.signum() > 0 ? "red" : "green", "/admin/payments?status=OVERDUE"));
            l.add(Figure.of(O, "Payments due to teachers", Money.format(teachersDue), teachersDue.signum() > 0 ? "red" : "green", "#teachers"));
            l.add(Figure.of(O, "Other bills due", Money.format(otherBillsDue), otherBillsDue.signum() > 0 ? "orange" : "green", "/admin/expenses?show=due"));
            l.add(Figure.of(O, "Refunds due to students", Money.format(refundsDue), "purple", "#refunds"));
            return l;
        }

        public List<String> groups() { return Charts.groupsOf(figures()); }
        public String profitColor() { return profit().signum() < 0 ? "red" : "green"; }
    }

    public Finance finance(Period p) { return finance(p, payments.findAll(), expenses.findAll()); }

    private Finance finance(Period p, List<Payment> allPayments, List<Expense> allExpenses) {
        BigDecimal refundsPaid = sum(allPayments.stream()
                .filter(x -> x.getStatus() == PaymentStatus.REFUNDED && p.contains(x.getRefundedOn())).map(Payment::getRefundTotal));
        List<Expense> paidInPeriod = allExpenses.stream().filter(e -> p.contains(e.getPaidOn())).toList();
        Map<ExpenseCategory, BigDecimal> byCat = new EnumMap<>(ExpenseCategory.class);
        for (ExpenseCategory c : ExpenseCategory.values())
            byCat.put(c, sum(paidInPeriod.stream().filter(e -> e.getCategory() == c).map(Expense::getAmount)));
        List<Expense> unpaid = allExpenses.stream().filter(e -> !e.isPaid()).toList();
        return new Finance(p, revenue(p, allPayments), refundsPaid,
                sum(paidInPeriod.stream().map(Expense::getAmount)),
                byCat.get(ExpenseCategory.TEACHER), byCat,
                sum(allPayments.stream().map(Payment::getBalanceDue)),
                sum(allPayments.stream().filter(Payment::isEffectivelyOverdue).map(Payment::getBalanceDue)),
                sum(unpaid.stream().filter(e -> e.getCategory() == ExpenseCategory.TEACHER).map(Expense::getAmount)),
                sum(unpaid.stream().filter(e -> e.getCategory() != ExpenseCategory.TEACHER).map(Expense::getAmount)),
                sum(allPayments.stream().filter(x -> x.getStatus() == PaymentStatus.REFUND_DUE).map(Payment::getRefundTotal)));
    }

    private static BigDecimal revenue(Period p, List<Payment> all) {
        return sum(all.stream().filter(x -> p.contains(x.getPaidOn())).map(Payment::getReceived));
    }

    /** Revenue, expenses (including refunds paid) and profit for the periods leading up to {@code p}. */
    public Columns financeTrend(Period p) {
        List<Payment> allPayments = payments.findAll();
        List<Expense> allExpenses = expenses.findAll();
        return new Columns(p.trailing(p.granularity().trendLength()).stream().map(x -> {
            Finance f = finance(x, allPayments, allExpenses);
            BigDecimal out = f.expensesPaid().add(f.refundsPaid());
            return new Group(x.getShortLabel(), List.of(
                    Segment.money("Revenue", f.revenue(), "green"),
                    Segment.money("Expenses & refunds", out, "red")),
                    Money.format(f.profit()), f.profitColor());
        }).toList());
    }

    public record Owed(String who, String what, LocalDate due, BigDecimal amount, String color, String link) {}

    public List<Owed> studentDebts() {
        return payments.findAllByOrderByDueDateDesc().stream().filter(p -> p.getBalanceDue().signum() > 0)
                .sorted(Comparator.comparing(Payment::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(p -> new Owed(p.getStudent().getFullName(), p.getCourse() == null ? "General" : p.getCourse().getTitle(),
                        p.getDueDate(), p.getBalanceDue(), p.getDisplayStatus().getColor(), "/admin/students/" + p.getStudent().getId()))
                .toList();
    }

    public List<Owed> refundDebts() {
        return payments.findAll().stream().filter(p -> p.getStatus() == PaymentStatus.REFUND_DUE)
                .map(p -> new Owed(p.getStudent().getFullName(), p.getCourse() == null ? "General" : p.getCourse().getTitle(),
                        p.getDueDate(), p.getRefundTotal(), "purple", "/admin/payments/" + p.getId() + "/edit"))
                .toList();
    }

    public List<Owed> teacherDebts() {
        return expenses.findAll().stream().filter(e -> !e.isPaid() && e.getCategory() == ExpenseCategory.TEACHER)
                .sorted(Comparator.comparing(Expense::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(e -> new Owed(e.getPayee() == null ? "Teacher" : e.getPayee(),
                        e.getDescription() == null ? (e.getCourse() == null ? "" : e.getCourse().getTitle()) : e.getDescription(),
                        e.getDueDate(), e.getAmount(), "red", "/admin/expenses/" + e.getId() + "/edit"))
                .toList();
    }

    // ---------------------------------------------------------------- student performance

    /** Average and median of a set of grade percentages. */
    public record Stats(String label, long count, Double average, Double median, Double min, Double max, String link) {
        public String getColor() { return GradeBand.colorOf(average); }
        public String getMedianColor() { return GradeBand.colorOf(median); }
        public String averageLabel() { return average == null ? "–" : String.format("%.1f%%", average); }
        public String medianLabel() { return median == null ? "–" : String.format("%.1f%%", median); }
    }

    public record Performance(Period period, Long courseId, Long sectionId, int gradeCount,
                              Stats overall, Double groupMedian, Breakdown bands,
                              List<Stats> students, List<Stats> byCourse, List<Stats> bySection, List<Stats> byTest,
                              Columns trend) {
        public List<Figure> figures() {
            String G = "Overall";
            List<Figure> l = new ArrayList<>();
            l.add(Figure.of(G, "Grades", String.valueOf(gradeCount), "gray", null));
            l.add(Figure.of(G, "Average grade", overall.averageLabel(), overall.getColor(), null));
            l.add(Figure.of(G, "Group median", groupMedianLabel(), groupMedianColor(), null).withNote("Median of the students' averages"));
            l.add(Figure.of(G, "Median of all grades", overall.medianLabel(), overall.getMedianColor(), null));
            for (Segment s : bands.segments())
                l.add(Figure.of("Distribution", s.label() + " grades", s.display(), s.color(), null));
            return l;
        }

        public List<String> groups() { return Charts.groupsOf(figures()); }

        public String groupMedianLabel() { return groupMedian == null ? "–" : String.format("%.1f%%", groupMedian); }
        public String groupMedianColor() { return GradeBand.colorOf(groupMedian); }
    }

    /** period may be null for all time; courseId and sectionId narrow it down. */
    public Performance performance(Period period, Long courseId, Long sectionId) {
        Predicate<Grade> scope = g -> (courseId == null || g.getCourse().getId().equals(courseId))
                && (sectionId == null || (g.getSection() != null && g.getSection().getId().equals(sectionId)));
        List<Grade> scoped = grades.findAll().stream().filter(scope).toList();
        List<Grade> list = scoped.stream().filter(g -> period == null || period.contains(g.getGradedOn())).toList();

        List<Stats> perStudent = group(list, g -> g.getStudent().getId(), g -> g.getStudent().getFullName(),
                g -> "/admin/students/" + g.getStudent().getId());
        perStudent = perStudent.stream().sorted(Comparator.comparing(Stats::average, Comparator.reverseOrder())).toList();
        Double groupMedian = median(perStudent.stream().map(Stats::average).toList());

        List<Stats> byCourse = group(list, g -> g.getCourse().getId(), g -> g.getCourse().getTitle(),
                g -> "?course=" + g.getCourse().getId());
        List<Stats> bySection = group(list, g -> g.getSection() == null ? -1L : g.getSection().getId(),
                g -> g.getSection() == null ? "Not in a section" : g.getCourse().getTitle() + " · " + g.getSection().getTitle(),
                g -> g.getSection() == null ? null : "?course=" + g.getCourse().getId() + "&section=" + g.getSection().getId());
        List<Stats> byTest = group(list, g -> g.getCourse().getId() + "|" + g.getAssessment().trim().toLowerCase(),
                g -> g.getAssessment() + " · " + g.getCourse().getTitle(), g -> null);

        Columns trend = null;
        if (period != null) {
            trend = new Columns(period.trailing(period.granularity().trendLength()).stream().map(p -> {
                List<Double> ps = scoped.stream().filter(g -> p.contains(g.getGradedOn())).map(Grade::getPercent).toList();
                Double avg = ps.isEmpty() ? null : round1(ps.stream().mapToDouble(d -> d).average().orElse(0));
                return new Group(p.getShortLabel(),
                        List.of(new Segment("Average", avg == null ? 0 : avg, GradeBand.colorOf(avg), avg == null ? "–" : avg + "%")),
                        null, null);
            }).toList());
        }

        return new Performance(period, courseId, sectionId, list.size(),
                stats("All grades", list, null), groupMedian, gradeBands(list),
                perStudent, byCourse, bySection, byTest, trend);
    }

    private static <K> List<Stats> group(List<Grade> list, Function<Grade, K> key, Function<Grade, String> label,
                                         Function<Grade, String> link) {
        Map<K, List<Grade>> groups = list.stream().collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.toList()));
        return groups.values().stream()
                .map(gs -> stats(label.apply(gs.getFirst()), gs, link.apply(gs.getFirst())))
                .sorted(Comparator.comparing(Stats::label, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static Stats stats(String label, List<Grade> gs, String link) {
        List<Double> ps = gs.stream().map(Grade::getPercent).toList();
        if (ps.isEmpty()) return new Stats(label, 0, null, null, null, null, link);
        return new Stats(label, ps.size(), round1(ps.stream().mapToDouble(d -> d).average().orElse(0)), median(ps),
                ps.stream().min(Double::compare).orElse(null), ps.stream().max(Double::compare).orElse(null), link);
    }

    static Double median(List<Double> values) {
        List<Double> v = values.stream().filter(Objects::nonNull).sorted().toList();
        if (v.isEmpty()) return null;
        int n = v.size();
        double m = n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2;
        return round1(m);
    }

    public List<CourseSection> sectionsOf(Long courseId) {
        return courseId == null ? List.of() : sections.findByCourseIdOrderByPositionAscIdAsc(courseId);
    }

    // ---------------------------------------------------------------- helpers

    private static BigDecimal sum(Stream<BigDecimal> s) {
        return s.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static double round1(double v) { return Math.round(v * 10) / 10.0; }

    /** Payments that are due and past their due date get flagged as overdue. Returns how many changed. */
    @Transactional
    public int markOverduePayments() {
        int n = 0;
        for (Payment p : payments.findAll()) {
            if (p.getStatus() == PaymentStatus.PENDING && p.getDueDate() != null && p.getDueDate().isBefore(LocalDate.now())) {
                p.setStatus(PaymentStatus.OVERDUE);
                n++;
            }
        }
        return n;
    }
}
