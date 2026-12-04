package com.fintrack.repository;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Database testing: JPA repository against a real H2 database (configured in application-test.properties).
 * Every test runs in a transaction that is rolled back, so tests do not influence each other.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@DisplayName("TransactionRepository (H2 + JPA)")
class TransactionRepositoryTest {

    @Autowired
    private TransactionRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static Transaction tx(TransactionType type, String amount, String description, LocalDate date) {
        return new Transaction(type, new BigDecimal(amount), "Other", description, date);
    }

    private void saveAndFlush(Transaction... transactions) {
        repository.saveAll(List.of(transactions));
        repository.flush();
    }

    @Nested
    @DisplayName("save")
    class Save {

        @Test
        @DisplayName("should assign a generated id when saved")
        void shouldAssignId_whenSaved() {
            var saved = repository.save(tx(TransactionType.INCOME, "100.00", "a", LocalDate.of(2026, 6, 1)));

            assertThat(saved.getId()).isNotNull();
            assertThat(repository.findById(saved.getId())).isPresent();
        }

        @Test
        @DisplayName("should store the amount with two decimals")
        void shouldStoreAmountWithTwoDecimals() {
            var saved = entityManager.persistAndFlush(tx(TransactionType.EXPENSE, "10.5", "a", LocalDate.of(2026, 6, 1)));
            entityManager.clear();

            var reloaded = repository.findById(saved.getId()).orElseThrow();

            assertThat(reloaded.getAmount()).isEqualByComparingTo("10.50");
            assertThat(reloaded.getAmount().scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("should store the transaction type as text, not as an ordinal")
        void shouldStoreTypeAsText() {
            var saved = entityManager.persistAndFlush(tx(TransactionType.INCOME, "1.00", "a", LocalDate.of(2026, 6, 1)));

            var raw = jdbcTemplate.queryForObject("SELECT type FROM transactions WHERE id = ?", String.class, saved.getId());

            assertThat(raw).isEqualTo("INCOME");
        }
    }

    @Nested
    @DisplayName("findTop10ByOrderByDateDescIdDesc")
    class RecentTransactions {

        @Test
        @DisplayName("should return at most ten transactions, newest date first")
        void shouldReturnAtMostTenTransactions_newestFirst() {
            var base = LocalDate.of(2026, 6, 30);
            for (int i = 0; i < 12; i++) {
                repository.save(tx(TransactionType.EXPENSE, "1.00", "t" + i, base.minusDays(i)));
            }
            repository.flush();

            var result = repository.findTop10ByOrderByDateDescIdDesc();

            assertThat(result).hasSize(10);
            assertThat(result.get(0).getDate()).isEqualTo(base);
            assertThat(result.get(9).getDate()).isEqualTo(base.minusDays(9));
        }

        @Test
        @DisplayName("should put the higher id first when two transactions have the same date")
        void shouldOrderByIdDescending_whenDatesAreEqual() {
            var date = LocalDate.of(2026, 6, 1);
            saveAndFlush(
                    tx(TransactionType.EXPENSE, "1.00", "first", date),
                    tx(TransactionType.EXPENSE, "2.00", "second", date));

            assertThat(repository.findTop10ByOrderByDateDescIdDesc())
                    .extracting(Transaction::getDescription)
                    .containsExactly("second", "first");
        }
    }

    @Nested
    @DisplayName("sumAmountByType")
    class SumAmountByType {

        @Test
        @DisplayName("should sum only the amounts of the requested type")
        void shouldSumAmountsOfRequestedTypeOnly() {
            var date = LocalDate.of(2026, 6, 1);
            saveAndFlush(
                    tx(TransactionType.INCOME, "1000.00", "i1", date),
                    tx(TransactionType.INCOME, "250.25", "i2", date),
                    tx(TransactionType.EXPENSE, "300.00", "e1", date));

            assertThat(repository.sumAmountByType(TransactionType.INCOME)).isEqualByComparingTo("1250.25");
            assertThat(repository.sumAmountByType(TransactionType.EXPENSE)).isEqualByComparingTo("300.00");
        }

        @Test
        @DisplayName("should return null when there are no rows of that type")
        void shouldReturnNull_whenNoRowsOfThatType() {
            saveAndFlush(tx(TransactionType.INCOME, "10.00", "i", LocalDate.of(2026, 6, 1)));

            assertThat(repository.sumAmountByType(TransactionType.EXPENSE)).isNull();
        }
    }

    @Nested
    @DisplayName("finder queries")
    class FinderQueries {

        @Test
        @DisplayName("findByType should return only transactions of that type")
        void shouldFindOnlyRequestedType() {
            var date = LocalDate.of(2026, 6, 1);
            saveAndFlush(
                    tx(TransactionType.INCOME, "10.00", "income", date),
                    tx(TransactionType.EXPENSE, "5.00", "expense", date));

            assertThat(repository.findByType(TransactionType.EXPENSE))
                    .extracting(Transaction::getDescription)
                    .containsExactly("expense");
        }

        @Test
        @DisplayName("findByDateBetween should include both boundary dates and exclude outside dates")
        void shouldIncludeBoundaryDates() {
            saveAndFlush(
                    tx(TransactionType.EXPENSE, "1.00", "before", LocalDate.of(2026, 5, 31)),
                    tx(TransactionType.EXPENSE, "1.00", "first-day", LocalDate.of(2026, 6, 1)),
                    tx(TransactionType.EXPENSE, "1.00", "last-day", LocalDate.of(2026, 6, 30)),
                    tx(TransactionType.EXPENSE, "1.00", "after", LocalDate.of(2026, 7, 1)));

            var result = repository.findByDateBetween(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30));

            assertThat(result).extracting(Transaction::getDescription)
                    .containsExactlyInAnyOrder("first-day", "last-day");
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("should remove an existing transaction")
        void shouldDeleteExistingTransaction() {
            var saved = repository.save(tx(TransactionType.EXPENSE, "5.00", "x", LocalDate.of(2026, 6, 1)));
            repository.flush();

            repository.deleteById(saved.getId());
            repository.flush();

            assertThat(repository.findById(saved.getId())).isEmpty();
            assertThat(repository.count()).isZero();
        }

        @Test
        @DisplayName("should not throw when the id does not exist")
        void shouldNotThrow_whenDeletingMissingId() {
            assertThatCode(() -> repository.deleteById(123_456L)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("constraints (Bean Validation on persist)")
    class Constraints {

        @Test
        @DisplayName("should reject a transaction without a category")
        void shouldRejectNullCategory() {
            var t = tx(TransactionType.EXPENSE, "5.00", "x", LocalDate.of(2026, 6, 1));
            t.setCategory(null);

            assertThatThrownBy(() -> entityManager.persistAndFlush(t))
                    .isInstanceOf(ConstraintViolationException.class);
        }

        @Test
        @DisplayName("should reject a transaction with a zero amount")
        void shouldRejectZeroAmount() {
            var t = tx(TransactionType.EXPENSE, "0.00", "x", LocalDate.of(2026, 6, 1));

            assertThatThrownBy(() -> entityManager.persistAndFlush(t))
                    .isInstanceOf(ConstraintViolationException.class);
        }

        @Test
        @DisplayName("should reject a transaction without a date")
        void shouldRejectNullDate() {
            var t = tx(TransactionType.EXPENSE, "5.00", "x", null);

            assertThatThrownBy(() -> entityManager.persistAndFlush(t))
                    .isInstanceOf(ConstraintViolationException.class);
        }
    }
}
