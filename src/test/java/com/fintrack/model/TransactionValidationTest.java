package com.fintrack.model;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Validation testing: invalid amounts and missing fields on the {@link Transaction} entity.
 * Uses the plain Bean Validation API, so no Spring context is needed.
 */
@DisplayName("Transaction validation")
class TransactionValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    private static Transaction validTransaction() {
        return new Transaction(TransactionType.EXPENSE, new BigDecimal("25.50"), "Food",
                "Lunch", LocalDate.of(2026, 6, 1));
    }

    private static Set<ConstraintViolation<Transaction>> violationsOf(Transaction t, String property) {
        return validator.validateProperty(t, property);
    }

    @Test
    @DisplayName("should accept a transaction when all fields are valid")
    void shouldAcceptTransaction_whenAllFieldsAreValid() {
        assertThat(validator.validate(validTransaction())).isEmpty();
    }

    @ParameterizedTest(name = "amount {0} is rejected")
    @ValueSource(strings = {"0", "0.00", "-0.01", "-100"})
    @DisplayName("should reject an amount that is zero or negative")
    void shouldRejectAmount_whenNotPositive(String amount) {
        var t = validTransaction();
        t.setAmount(new BigDecimal(amount));

        assertThat(violationsOf(t, "amount"))
                .extracting(ConstraintViolation::getMessage)
                .contains("Amount must be greater than zero");
    }

    @ParameterizedTest(name = "amount {0} is rejected")
    @ValueSource(strings = {"1.234", "0.001", "10.999"})
    @DisplayName("should reject an amount with more than two decimals")
    void shouldRejectAmount_whenMoreThanTwoDecimals(String amount) {
        var t = validTransaction();
        t.setAmount(new BigDecimal(amount));

        assertThat(violationsOf(t, "amount")).isNotEmpty();
    }

    @Test
    @DisplayName("should reject an amount with more than ten integer digits")
    void shouldRejectAmount_whenMoreThanTenIntegerDigits() {
        var t = validTransaction();
        t.setAmount(new BigDecimal("12345678901.00"));

        assertThat(violationsOf(t, "amount")).hasSize(1);
    }

    @ParameterizedTest(name = "amount {0} is accepted")
    @ValueSource(strings = {"0.01", "1", "9999999999.99"})
    @DisplayName("should accept amounts at the lower and upper boundary")
    void shouldAcceptAmount_atBoundaries(String amount) {
        var t = validTransaction();
        t.setAmount(new BigDecimal(amount));

        assertThat(violationsOf(t, "amount")).isEmpty();
    }

    @Test
    @DisplayName("should reject a transaction without a type")
    void shouldRejectTransaction_whenTypeIsMissing() {
        var t = validTransaction();
        t.setType(null);

        assertThat(violationsOf(t, "type"))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Transaction type is required");
    }

    @Test
    @DisplayName("should reject a transaction without an amount")
    void shouldRejectTransaction_whenAmountIsMissing() {
        var t = validTransaction();
        t.setAmount(null);

        assertThat(violationsOf(t, "amount"))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Amount is required");
    }

    @Test
    @DisplayName("should reject a transaction without a date")
    void shouldRejectTransaction_whenDateIsMissing() {
        var t = validTransaction();
        t.setDate(null);

        assertThat(violationsOf(t, "date"))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Date is required");
    }

    @ParameterizedTest(name = "category \"{0}\" is rejected")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("should reject a category that is null, empty or blank")
    void shouldRejectCategory_whenNullEmptyOrBlank(String category) {
        var t = validTransaction();
        t.setCategory(category);

        assertThat(violationsOf(t, "category"))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Category is required");
    }

    @Test
    @DisplayName("should reject a category longer than 50 characters")
    void shouldRejectCategory_whenLongerThan50Characters() {
        var t = validTransaction();
        t.setCategory("x".repeat(51));

        assertThat(violationsOf(t, "category")).hasSize(1);
    }

    @Test
    @DisplayName("should accept a category of exactly 50 characters")
    void shouldAcceptCategory_whenExactly50Characters() {
        var t = validTransaction();
        t.setCategory("x".repeat(50));

        assertThat(violationsOf(t, "category")).isEmpty();
    }

    @Test
    @DisplayName("should reject a description longer than 200 characters")
    void shouldRejectDescription_whenLongerThan200Characters() {
        var t = validTransaction();
        t.setDescription("x".repeat(201));

        assertThat(violationsOf(t, "description")).hasSize(1);
    }

    @ParameterizedTest(name = "description \"{0}\" is accepted")
    @NullAndEmptySource
    @DisplayName("should accept a missing description because it is optional")
    void shouldAcceptEmptyDescription(String description) {
        var t = validTransaction();
        t.setDescription(description);

        assertThat(violationsOf(t, "description")).isEmpty();
    }

    @Test
    @DisplayName("should report one violation per required field when everything is missing")
    void shouldReportAllViolations_whenEverythingIsMissing() {
        var violations = validator.validate(new Transaction());

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("type", "amount", "category", "date");
    }
}
