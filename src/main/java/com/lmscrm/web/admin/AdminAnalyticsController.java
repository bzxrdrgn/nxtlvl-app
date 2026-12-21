package com.lmscrm.web.admin;

import com.lmscrm.repository.CourseRepository;
import com.lmscrm.service.AnalyticsService;
import com.lmscrm.service.Period;
import com.lmscrm.service.Period.Granularity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/** Finance and student performance analytics by week, month, quarter or year. */
@Controller
@RequestMapping("/admin/analytics")
public class AdminAnalyticsController {

    private final AnalyticsService analytics;
    private final CourseRepository courses;

    public AdminAnalyticsController(AnalyticsService analytics, CourseRepository courses) {
        this.analytics = analytics;
        this.courses = courses;
    }

    private static Period period(String by, LocalDate date, Granularity fallback) {
        return Period.containing(Granularity.parse(by, fallback), date == null ? LocalDate.now() : date);
    }

    @GetMapping("/finance")
    public String finance(@RequestParam(required = false) String by, @RequestParam(required = false) LocalDate date, Model model) {
        Period p = period(by, date, Granularity.MONTH);
        model.addAttribute("p", p);
        model.addAttribute("granularities", Granularity.values());
        model.addAttribute("f", analytics.finance(p));
        model.addAttribute("trend", analytics.financeTrend(p));
        model.addAttribute("studentDebts", analytics.studentDebts());
        model.addAttribute("teacherDebts", analytics.teacherDebts());
        model.addAttribute("refundDebts", analytics.refundDebts());
        return "admin/analytics-finance";
    }

    @GetMapping("/performance")
    public String performance(@RequestParam(required = false) String by, @RequestParam(required = false) LocalDate date,
                              @RequestParam(required = false) Long course, @RequestParam(required = false) Long section,
                              Model model) {
        Period p = "all".equals(by) || by == null ? null : period(by, date, Granularity.MONTH);
        Long sectionId = course == null ? null : section;
        model.addAttribute("p", p);
        model.addAttribute("by", p == null ? "all" : p.granularity().name());
        model.addAttribute("granularities", Granularity.values());
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        model.addAttribute("sections", analytics.sectionsOf(course));
        model.addAttribute("courseId", course);
        model.addAttribute("sectionId", sectionId);
        model.addAttribute("perf", analytics.performance(p, course, sectionId));
        return "admin/analytics-performance";
    }
}
