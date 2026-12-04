package com.fintrack.service;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import com.fintrack.repository.TransactionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TransactionService}.
 * The repository is mocked, so no Spring context or database is involved.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TransactionService (unit)")
class TransactionServiceTest {

    @Mock
    private TransactionRepository repository;

    @InjectMocks
    private TransactionService service;

    private static Transaction tx(TransactionType type, String amount, String category, LocalDate date) {
        return new Transaction(type, new BigDecimal(amount), category, null, date);
    }

    @Nested
    @DisplayName("addTransaction")
    class AddTransaction {

        @Test
        @DisplayName("should save and return the transaction when it is valid")
        void shouldSaveAndReturnTransaction_whenValid() {
            var input = tx(TransactionType.INCOME, "5000.00", "Salary", LocalDate.of(2026, 6, 1));
            when(repository.save(input)).thenReturn(input);

            var result = service.addTransaction(input);

            assertThat(result).isSameAs(input);
            verify(repository).save(input);
        }

        @Test
        @DisplayName("should reset the id so that a new row is always inserted")
        void shouldResetId_beforeSaving() {
            var input = tx(TransactionType.EXPENSE, "10.00", "Food", LocalDate.of(2026, 6, 1));
            input.setId(99L);
            when(repository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

            service.addTransaction(input);

            var captor = ArgumentCaptor.forClass(Transaction.class);
            verify(repository).save(captor.capture());
            assertThat(captor.getValue().getId()).isNull();
        }

        @Test
        @DisplayName("should throw when the transaction is null")
        void shouldThrowException_whenTransactionIsNull() {
            assertThatThrownBy(() -> service.addTransaction(null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must not be null");

            verifyNoInteractions(repository);
        }
    }

    @Nested
    @DisplayName("deleteTransaction")
    class DeleteTransaction {

        @Test
        @DisplayName("should delegate to the repository when an id is given")
        void shouldDeleteById_whenIdIsGiven() {
            service.deleteTransaction(7L);

            verify(repository).deleteById(7L);
        }

        @Test
        @DisplayName("should throw when the id is null")
        void shouldThrowException_whenIdIsNull() {
            assertThatThrownBy(() -> service.deleteTransaction(null))
                    .isInstanceOf(IllegalArgumentException.class);

            verify(repository, never()).deleteById(any());
        }
    }

    @Nested
    @DisplayName("getRecentTransactions")
    class GetRecentTransactions {

        @Test
        @DisplayName("should return what the repository returns")
        void shouldReturnRepositoryResult() {
            var list = List.of(
                    tx(TransactionType.INCOME, "100.00", "Salary", LocalDate.of(2026, 6, 2)),
                    tx(TransactionType.EXPENSE, "20.00", "Food", LocalDate.of(2026, 6, 1)));
            when(repository.findTop10ByOrderByDateDescIdDesc()).thenReturn(list);

            assertThat(service.getRecentTransactions()).containsExactlyElementsOf(list);
        }
    }

    @Nested
    @DisplayName("totals and balance")
    class TotalsAndBalance {

        @Test
        @DisplayName("should return total income when income rows exist")
        void shouldReturnTotalIncome_whenIncomeExists() {
            when(repository.sumAmountByType(TransactionType.INCOME)).thenReturn(new BigDecimal("5000.00"));

            assertThat(service.getTotalIncome()).isEqualByComparingTo("5000.00");
        }

        @Test
        @DisplayName("should return zero income when there are no income rows (repository returns null)")
        void shouldReturnZeroIncome_whenNoIncomeRows() {
            when(repository.sumAmountByType(TransactionType.INCOME)).thenReturn(null);

            assertThat(service.getTotalIncome()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        @DisplayName("should return total expenses when expense rows exist")
        void shouldReturnTotalExpenses_whenExpensesExist() {
            when(repository.sumAmountByType(TransactionType.EXPENSE)).thenReturn(new BigDecimal("1200.50"));

            assertThat(service.getTotalExpenses()).isEqualByComparingTo("1200.50");
        }

        @Test
        @DisplayName("should return zero expenses when there are no expense rows (repository returns null)")
        void shouldReturnZeroExpenses_whenNoExpenseRows() {
            when(repository.sumAmountByType(TransactionType.EXPENSE)).thenReturn(null);

            assertThat(service.getTotalExpenses()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @ParameterizedTest(name = "income {0} - expenses {1} = balance {2}")
        @CsvSource({
                "5000.00,  1200.50, 3799.50",
                "0,        0,       0",
                "100,      250,     -150",
                "999.99,   999.99,  0.00"
        })
        @DisplayName("should calculate balance as income minus expenses")
        void shouldCalculateBalance(BigDecimal income, BigDecimal expenses, BigDecimal expected) {
            when(repository.sumAmountByType(TransactionType.INCOME)).thenReturn(income);
            when(repository.sumAmountByType(TransactionType.EXPENSE)).thenReturn(expenses);

            assertThat(service.getBalance()).isEqualByComparingTo(expected);
        }

        @Test
        @DisplayName("should treat missing totals as zero when calculating the balance")
        void shouldTreatMissingTotalsAsZero_whenCalculatingBalance() {
            when(repository.sumAmountByType(TransactionType.INCOME)).thenReturn(null);
            when(repository.sumAmountByType(TransactionType.EXPENSE)).thenReturn(new BigDecimal("50.00"));

            assertThat(service.getBalance()).isEqualByComparingTo("-50.00");
        }
    }

    @Nested
    @DisplayName("getMonthlySummaries")
    class MonthlySummaries {

        @Test
        @DisplayName("should group income and expenses by month")
        void shouldGroupTransactionsByMonth() {
            when(repository.findByDateBetween(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30)))
                    .thenReturn(List.of(
                            tx(TransactionType.INCOME, "1000.00", "Salary", LocalDate.of(2026, 5, 10)),
                            tx(TransactionType.EXPENSE, "200.00", "Food", LocalDate.of(2026, 5, 20)),
                            tx(TransactionType.EXPENSE, "50.00", "Transport", LocalDate.of(2026, 6, 1))));

            var result = service.getMonthlySummaries(3, YearMonth.of(2026, 6));

            assertThat(result).extracting(MonthlySummary::month)
                    .containsExactly(YearMonth.of(2026, 4), YearMonth.of(2026, 5), YearMonth.of(2026, 6));
            assertThat(result.get(1).income()).isEqualByComparingTo("1000.00");
            assertThat(result.get(1).expenses()).isEqualByComparingTo("200.00");
            assertThat(result.get(2).income()).isEqualByComparingTo("0");
            assertThat(result.get(2).expenses()).isEqualByComparingTo("50.00");
        }

        @Test
        @DisplayName("should return zero totals for months without transactions")
        void shouldReturnZeroTotals_forMonthsWithoutTransactions() {
            when(repository.findByDateBetween(any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of());

            var result = service.getMonthlySummaries(4, YearMonth.of(2026, 6));

            assertThat(result).hasSize(4);
            assertThat(result).allSatisfy(m -> {
                assertThat(m.income()).isEqualByComparingTo("0");
                assertThat(m.expenses()).isEqualByComparingTo("0");
            });
        }

        @Test
        @DisplayName("should ignore transactions that fall outside the requested months")
        void shouldIgnoreTransactionsOutsideRange() {
            when(repository.findByDateBetween(any(LocalDate.class), any(LocalDate.class)))
                    .thenReturn(List.of(tx(TransactionType.INCOME, "999.00", "Salary", LocalDate.of(2025, 1, 1))));

            var result = service.getMonthlySummaries(2, YearMonth.of(2026, 6));

            assertThat(result).allSatisfy(m -> assertThat(m.income()).isEqualByComparingTo("0"));
        }

        @Test
        @DisplayName("should throw when fewer than one month is requested")
        void shouldThrowException_whenMonthsIsLessThanOne() {
            assertThatThrownBy(() -> service.getMonthlySummaries(0, YearMonth.of(2026, 6)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least 1");

            verifyNoInteractions(repository);
        }

        @Test
        @DisplayName("should end with the current month when no last month is given")
        void shouldDefaultToCurrentMonth_whenLastMonthIsNotGiven() {
            when(repository.findByDateBetween(any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of());

            var result = service.getMonthlySummaries(3);

            assertThat(result).hasSize(3);
            assertThat(result.get(2).month()).isEqualTo(YearMonth.now());
        }

        @Test
        @DisplayName("should label a month with its short English name")
        void shouldFormatMonthLabel_asShortEnglishName() {
            var summary = new MonthlySummary(YearMonth.of(2026, 4), BigDecimal.ZERO, BigDecimal.ZERO);

            assertThat(summary.label()).isEqualTo("Apr");
        }
    }

    @Nested
    @DisplayName("getExpensesByCategory")
    class ExpensesByCategory {

        @Test
        @DisplayName("should sum per category and sort the largest first")
        void shouldSumPerCategory_andSortLargestFirst() {
            var date = LocalDate.of(2026, 6, 1);
            when(repository.findByType(TransactionType.EXPENSE)).thenReturn(List.of(
                    tx(TransactionType.EXPENSE, "30.00", "Food", date),
                    tx(TransactionType.EXPENSE, "80.00", "Transport", date),
                    tx(TransactionType.EXPENSE, "20.00", "Food", date),
                    tx(TransactionType.EXPENSE, "10.00", "Bills", date)));

            Map<String, BigDecimal> result = service.getExpensesByCategory();

            assertThat(result.keySet()).containsExactly("Transport", "Food", "Bills");
            assertThat(result.get("Food")).isEqualByComparingTo("50.00");
        }

        @Test
        @DisplayName("should return an empty map when there are no expenses")
        void shouldReturnEmptyMap_whenNoExpenses() {
            when(repository.findByType(TransactionType.EXPENSE)).thenReturn(List.of());

            assertThat(service.getExpensesByCategory()).isEmpty();
        }
    }

    @Nested
    @DisplayName("percentChange")
    class PercentChange {

        @ParameterizedTest(name = "from {1} to {0} is {2}%")
        @CsvSource({
                "150, 100,  50",
                "50,  100,  -50",
                "100, 100,  0",
                "105, 100,  5",
                "1,   3,    -67",
                "100, 3,    3233"
        })
        @DisplayName("should calculate the change in whole percent")
        void shouldCalculatePercentChange(BigDecimal current, BigDecimal previous, BigDecimal expected) {
            assertThat(service.percentChange(current, previous)).isEqualByComparingTo(expected);
        }

        @Test
        @DisplayName("should return null when the previous value is zero")
        void shouldReturnNull_whenPreviousIsZero() {
            assertThat(service.percentChange(new BigDecimal("10"), BigDecimal.ZERO)).isNull();
        }

        @Test
        @DisplayName("should return null when an argument is null")
        void shouldReturnNull_whenAnArgumentIsNull() {
            assertThat(service.percentChange(null, BigDecimal.ONE)).isNull();
            assertThat(service.percentChange(BigDecimal.ONE, null)).isNull();
        }
    }
}
