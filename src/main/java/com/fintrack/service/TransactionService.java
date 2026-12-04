package com.fintrack.service;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import com.fintrack.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@Transactional
public class TransactionService {

    private final TransactionRepository repository;

    public TransactionService(TransactionRepository repository) {
        this.repository = repository;
    }

    public Transaction addTransaction(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must not be null");
        }
        transaction.setId(null); // always insert a new row
        return repository.save(transaction);
    }

    public void deleteTransaction(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Transaction id must not be null");
        }
        repository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<Transaction> getRecentTransactions() {
        return repository.findTop10ByOrderByDateDescIdDesc();
    }

    @Transactional(readOnly = true)
    public BigDecimal getTotalIncome() {
        return nullToZero(repository.sumAmountByType(TransactionType.INCOME));
    }

    @Transactional(readOnly = true)
    public BigDecimal getTotalExpenses() {
        return nullToZero(repository.sumAmountByType(TransactionType.EXPENSE));
    }

    @Transactional(readOnly = true)
    public BigDecimal getBalance() {
        return getTotalIncome().subtract(getTotalExpenses());
    }

    /** Income/expense totals for the last {@code months} months, oldest first, ending with the current month. */
    @Transactional(readOnly = true)
    public List<MonthlySummary> getMonthlySummaries(int months) {
        return getMonthlySummaries(months, YearMonth.now());
    }

    /** Same as {@link #getMonthlySummaries(int)} but with an explicit last month (handy for testing). */
    @Transactional(readOnly = true)
    public List<MonthlySummary> getMonthlySummaries(int months, YearMonth lastMonth) {
        if (months < 1) {
            throw new IllegalArgumentException("months must be at least 1");
        }
        YearMonth first = lastMonth.minusMonths(months - 1L);

        Map<YearMonth, BigDecimal[]> totals = new TreeMap<>();
        for (int i = 0; i < months; i++) {
            totals.put(first.plusMonths(i), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }

        for (Transaction t : repository.findByDateBetween(first.atDay(1), lastMonth.atEndOfMonth())) {
            BigDecimal[] slot = totals.get(YearMonth.from(t.getDate()));
            if (slot == null) {
                continue;
            }
            int index = t.getType() == TransactionType.INCOME ? 0 : 1;
            slot[index] = slot[index].add(t.getAmount());
        }

        List<MonthlySummary> result = new ArrayList<>();
        totals.forEach((month, sums) -> result.add(new MonthlySummary(month, sums[0], sums[1])));
        return result;
    }

    /** Total expenses per category, largest first. */
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> getExpensesByCategory() {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        repository.findByType(TransactionType.EXPENSE)
                .forEach(t -> sums.merge(t.getCategory(), t.getAmount(), BigDecimal::add));

        Map<String, BigDecimal> sorted = new LinkedHashMap<>();
        sums.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /**
     * Percentage change from {@code previous} to {@code current}, rounded to a whole number.
     * Returns null when the previous value is zero (a percentage is undefined then).
     */
    public BigDecimal percentChange(BigDecimal current, BigDecimal previous) {
        if (current == null || previous == null || previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous.abs(), 0, RoundingMode.HALF_UP);
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
