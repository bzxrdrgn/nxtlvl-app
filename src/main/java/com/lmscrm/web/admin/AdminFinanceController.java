package com.lmscrm.web.admin;

import com.lmscrm.service.AccountsService;
import com.lmscrm.service.Charts.Money;
import com.lmscrm.service.Charts.Tab;
import com.lmscrm.service.Period;
import com.lmscrm.service.Period.Granularity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

/** CRM: one Finances section, laid out like IFRS statements (income, expenses, assets, liabilities, equity). */
@Controller
public class AdminFinanceController {

    private final AccountsService accounts;

    public AdminFinanceController(AccountsService accounts) { this.accounts = accounts; }

    @GetMapping("/admin/finances")
    public String finances(@RequestParam(required = false) String by, @RequestParam(required = false) LocalDate date, Model model) {
        Period p = Period.containing(Granularity.parse(by, Granularity.MONTH), date == null ? LocalDate.now() : date);
        AccountsService.Statements s = accounts.statements(p);
        model.addAttribute("p", p);
        model.addAttribute("granularities", Granularity.values());
        model.addAttribute("s", s);
        model.addAttribute("tabs", List.of(
                new Tab("income", "Income", Money.format(s.netRevenue()), "green"),
                new Tab("expenses", "Expenses", Money.format(s.totalExpenses()), "red"),
                new Tab("assets", "Assets", Money.format(s.totalAssets()), "blue"),
                new Tab("liabilities", "Liabilities", Money.format(s.totalLiabilities()), s.totalLiabilities().signum() > 0 ? "orange" : "green"),
                new Tab("equity", "Equity", Money.format(s.equity()), s.equityColor())));
        return "admin/finances";
    }
}
