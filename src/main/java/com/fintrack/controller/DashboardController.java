package com.fintrack.controller;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import com.fintrack.service.MonthlySummary;
import com.fintrack.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Controller
public class DashboardController {

    static final List<String> CATEGORIES = List.of(
            "Salary", "Earnings", "Food", "Shopping", "Transport",
            "Bills", "Health", "Entertainment", "Other");

    private static final int CHART_MONTHS = 7;

    private final TransactionService service;

    public DashboardController(TransactionService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        if (!model.containsAttribute("transaction")) {
            Transaction form = new Transaction();
            form.setType(TransactionType.EXPENSE);
            form.setDate(LocalDate.now());
            model.addAttribute("transaction", form);
        }
        populateDashboard(model);
        return "dashboard";
    }

    @PostMapping("/transactions")
    public String addTransaction(@Valid @ModelAttribute("transaction") Transaction transaction,
                                 BindingResult bindingResult,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateDashboard(model);
            model.addAttribute("openForm", true); // re-open the modal so the errors are visible
            return "dashboard";
        }
        service.addTransaction(transaction);
        redirectAttributes.addFlashAttribute("message", "Transaction added successfully.");
        return "redirect:/";
    }

    @PostMapping("/transactions/{id}/delete")
    public String deleteTransaction(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        service.deleteTransaction(id);
        redirectAttributes.addFlashAttribute("message", "Transaction deleted.");
        return "redirect:/";
    }

    private void populateDashboard(Model model) {
        BigDecimal income = service.getTotalIncome();
        BigDecimal balance = service.getBalance();

        model.addAttribute("totalIncome", income);
        model.addAttribute("totalExpenses", service.getTotalExpenses());
        model.addAttribute("balance", balance);
        model.addAttribute("transactions", service.getRecentTransactions());
        model.addAttribute("types", TransactionType.values());
        model.addAttribute("categories", CATEGORIES);
        model.addAttribute("openForm", false);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("yesterday", LocalDate.now().minusDays(1));

        // Share of income that has not been spent (null when there is no income yet)
        BigDecimal savingsRate = income.signum() == 0 ? null
                : balance.multiply(BigDecimal.valueOf(100)).divide(income, 0, RoundingMode.HALF_UP);
        model.addAttribute("savingsRate", savingsRate);

        // Line chart: income vs expenses per month
        List<MonthlySummary> months = service.getMonthlySummaries(CHART_MONTHS);
        model.addAttribute("chartLabels", months.stream().map(MonthlySummary::label).toList());
        model.addAttribute("incomeSeries", months.stream().map(MonthlySummary::income).toList());
        model.addAttribute("expenseSeries", months.stream().map(MonthlySummary::expenses).toList());
        model.addAttribute("chartRange", months.get(0).label() + " - " + months.get(months.size() - 1).label());

        // Trend badges: this month compared with last month
        MonthlySummary current = months.get(months.size() - 1);
        MonthlySummary previous = months.get(months.size() - 2);
        model.addAttribute("incomeChange", service.percentChange(current.income(), previous.income()));
        model.addAttribute("expenseChange", service.percentChange(current.expenses(), previous.expenses()));

        // Donut chart: expenses by category
        Map<String, BigDecimal> byCategory = service.getExpensesByCategory();
        model.addAttribute("categoryLabels", new ArrayList<>(byCategory.keySet()));
        model.addAttribute("categoryValues", new ArrayList<>(byCategory.values()));
    }
}
