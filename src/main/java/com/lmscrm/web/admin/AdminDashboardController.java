package com.lmscrm.web.admin;

import com.lmscrm.service.AnalyticsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
public class AdminDashboardController {

    private final AnalyticsService analytics;

    public AdminDashboardController(AnalyticsService analytics) { this.analytics = analytics; }

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("d", analytics.dashboard());
        return "admin/dashboard";
    }

    @GetMapping("/performance")
    public String performance(Model model) {
        model.addAttribute("rows", analytics.allStudentSummaries());
        return "admin/performance";
    }

    @PostMapping("/payments/flag-overdue")
    public String flagOverdue(RedirectAttributes ra) {
        int n = analytics.markOverduePayments();
        ra.addFlashAttribute("success", n + " payment(s) marked overdue.");
        return "redirect:/admin/payments";
    }
}
