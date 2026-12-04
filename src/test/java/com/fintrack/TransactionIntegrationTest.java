package com.fintrack;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import com.fintrack.repository.TransactionRepository;
import com.fintrack.service.TransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Integration and functional tests: the whole application (controller, service, JPA, H2, Thymeleaf)
 * is started with the "test" profile and driven through HTTP requests with MockMvc.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("FinTrack integration tests")
class TransactionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository repository;

    @Autowired
    private TransactionService service;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    private void submitForm(String type, String amount, String category, LocalDate date) throws Exception {
        mockMvc.perform(post("/transactions")
                        .param("type", type)
                        .param("amount", amount)
                        .param("category", category)
                        .param("date", date.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    private Transaction addDirectly(TransactionType type, String amount, String category, LocalDate date) {
        return service.addTransaction(new Transaction(type, new BigDecimal(amount), category, null, date));
    }

    @Test
    @DisplayName("should render the dashboard on an empty database")
    void shouldLoadDashboard_onEmptyDatabase() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(containsString("No transactions yet.")))
                .andExpect(content().string(containsString("$0.00")));
    }

    @Nested
    @DisplayName("functional flows")
    class FunctionalFlows {

        @Test
        @DisplayName("should add income and expense and then show correct totals and balance")
        void shouldAddIncomeAndExpense_thenShowTotalsAndBalance() throws Exception {
            var today = LocalDate.now();
            submitForm("INCOME", "5000.00", "Salary", today);
            submitForm("EXPENSE", "1200.50", "Shopping", today);

            mockMvc.perform(get("/"))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("totalIncome", comparesEqualTo(new BigDecimal("5000.00"))))
                    .andExpect(model().attribute("totalExpenses", comparesEqualTo(new BigDecimal("1200.50"))))
                    .andExpect(model().attribute("balance", comparesEqualTo(new BigDecimal("3799.50"))))
                    .andExpect(model().attribute("transactions", hasSize(2)))
                    .andExpect(content().string(containsString("$5,000.00")))
                    .andExpect(content().string(containsString("$1,200.50")))
                    .andExpect(content().string(containsString("$3,799.50")))
                    .andExpect(content().string(containsString("Today")));
        }

        @Test
        @DisplayName("should persist a submitted transaction with a generated id and the entered values")
        void shouldPersistTransaction_withGeneratedId() throws Exception {
            var date = LocalDate.of(2026, 3, 15);
            mockMvc.perform(post("/transactions")
                            .param("type", "EXPENSE")
                            .param("amount", "42.75")
                            .param("category", "Transport")
                            .param("date", date.toString())
                            .param("description", "Taxi"))
                    .andExpect(status().is3xxRedirection());

            var all = repository.findAll();
            assertThat(all).hasSize(1);
            var saved = all.get(0);
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getType()).isEqualTo(TransactionType.EXPENSE);
            assertThat(saved.getAmount()).isEqualByComparingTo("42.75");
            assertThat(saved.getCategory()).isEqualTo("Transport");
            assertThat(saved.getDate()).isEqualTo(date);
            assertThat(saved.getDescription()).isEqualTo("Taxi");
        }

        @Test
        @DisplayName("should delete a transaction and update the totals")
        void shouldDeleteTransaction_thenUpdateTotals() throws Exception {
            var today = LocalDate.now();
            addDirectly(TransactionType.INCOME, "1000.00", "Salary", today);
            var expense = addDirectly(TransactionType.EXPENSE, "400.00", "Bills", today);

            mockMvc.perform(post("/transactions/" + expense.getId() + "/delete"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/"));

            assertThat(repository.count()).isEqualTo(1);
            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("totalExpenses", comparesEqualTo(BigDecimal.ZERO)))
                    .andExpect(model().attribute("balance", comparesEqualTo(new BigDecimal("1000.00"))));
        }

        @Test
        @DisplayName("should ignore a delete request for an id that does not exist")
        void shouldIgnoreDeleteRequest_whenIdDoesNotExist() throws Exception {
            addDirectly(TransactionType.INCOME, "10.00", "Salary", LocalDate.now());

            mockMvc.perform(post("/transactions/999999/delete"))
                    .andExpect(status().is3xxRedirection());

            assertThat(repository.count()).isEqualTo(1);
        }

        @Test
        @DisplayName("should show a negative balance when expenses exceed income")
        void shouldShowNegativeBalance_whenExpensesExceedIncome() throws Exception {
            addDirectly(TransactionType.INCOME, "100.00", "Earnings", LocalDate.now());
            addDirectly(TransactionType.EXPENSE, "400.00", "Shopping", LocalDate.now());

            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("balance", comparesEqualTo(new BigDecimal("-300.00"))))
                    .andExpect(content().string(containsString("-$300.00")))
                    .andExpect(content().string(containsString("negative")));
        }

        @Test
        @DisplayName("should list only the ten newest transactions")
        void shouldListOnlyTenNewestTransactions() throws Exception {
            var today = LocalDate.now();
            for (int i = 0; i < 12; i++) {
                addDirectly(TransactionType.EXPENSE, String.valueOf(i + 1), "Other", today.minusDays(i));
            }

            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("transactions", hasSize(10)));

            var recent = service.getRecentTransactions();
            assertThat(recent.get(0).getDate()).isEqualTo(today);
            assertThat(recent.get(9).getDate()).isEqualTo(today.minusDays(9));
        }
    }

    @Nested
    @DisplayName("validation through the full stack")
    class ValidationFlows {

        @ParameterizedTest(name = "amount \"{0}\" is not stored")
        @ValueSource(strings = {"0", "-5", "0.001", "abc", ""})
        @DisplayName("should not persist a transaction with an invalid amount")
        void shouldNotPersist_whenAmountIsInvalid(String amount) throws Exception {
            mockMvc.perform(post("/transactions")
                            .param("type", "EXPENSE")
                            .param("amount", amount)
                            .param("category", "Food")
                            .param("date", LocalDate.now().toString()))
                    .andExpect(status().isOk())
                    .andExpect(view().name("dashboard"))
                    .andExpect(model().attributeHasFieldErrors("transaction", "amount"));

            assertThat(repository.count()).isZero();
        }

        @Test
        @DisplayName("should not persist a transaction when required fields are missing")
        void shouldNotPersist_whenRequiredFieldsAreMissing() throws Exception {
            mockMvc.perform(post("/transactions").param("amount", "10.00"))
                    .andExpect(status().isOk())
                    .andExpect(model().attributeHasFieldErrors("transaction", "type", "category", "date"));

            assertThat(repository.count()).isZero();
        }
    }

    @Nested
    @DisplayName("dashboard statistics")
    class DashboardStatistics {

        @Test
        @DisplayName("should compare this month with last month in the trend badge")
        void shouldCompareWithLastMonth() throws Exception {
            var today = LocalDate.now();
            addDirectly(TransactionType.INCOME, "1000.00", "Salary", today.minusMonths(1));
            addDirectly(TransactionType.INCOME, "1500.00", "Salary", today);

            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("incomeChange", comparesEqualTo(new BigDecimal("50"))))
                    .andExpect(content().string(containsString("50%")));
        }

        @Test
        @DisplayName("should group expenses by category, largest first")
        void shouldGroupExpensesByCategory() throws Exception {
            var today = LocalDate.now();
            addDirectly(TransactionType.EXPENSE, "30.00", "Food", today);
            addDirectly(TransactionType.EXPENSE, "20.00", "Food", today);
            addDirectly(TransactionType.EXPENSE, "80.00", "Transport", today);

            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("categoryLabels", contains("Transport", "Food")));
        }

        @Test
        @DisplayName("should calculate the share of income that is left")
        void shouldCalculateSavingsRate() throws Exception {
            addDirectly(TransactionType.INCOME, "1000.00", "Salary", LocalDate.now());
            addDirectly(TransactionType.EXPENSE, "250.00", "Food", LocalDate.now());

            mockMvc.perform(get("/"))
                    .andExpect(model().attribute("savingsRate", comparesEqualTo(new BigDecimal("75"))))
                    .andExpect(content().string(containsString("75% left")));
        }
    }
}
