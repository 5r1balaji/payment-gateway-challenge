package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.checkout.payment.gateway.exception.PaymentValidationException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentRequestValidatorTest {

  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC);
  private static final int FUTURE_YEAR = YearMonth.now(CLOCK).getYear() + 2;

  private ValidatorFactory validatorFactory;
  private PaymentRequestValidator paymentRequestValidator;

  @BeforeEach
  void setUp() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
    paymentRequestValidator = new PaymentRequestValidator(validatorFactory.getValidator(), CLOCK);
  }

  @AfterEach
  void tearDown() {
    validatorFactory.close();
  }

  private void assertRejected(PostPaymentRequest request, String expectedMessage) {
    assertThatThrownBy(() -> paymentRequestValidator.validate(request))
        .isInstanceOf(PaymentValidationException.class)
        .hasMessage(expectedMessage);
  }

  @Nested
  @DisplayName("validate")
  class Validate {

    @Test
    void whenRequestIsNullThenItIsRejected() {
      assertRejected(null,
          "Request body is missing or malformed");
    }

    @Test
    void whenCardNumberIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          null, 12, FUTURE_YEAR, "GBP", 100, "123"),
          "card number must not be null");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1234567890123",
        "12345678901234567890",
        "1234abcd56789012",
        "1234 5678 9012 3456",
        "1",
        "12",
        "123",
        ""
    })
    void whenCardNumberIsInvalidThenItIsRejected(String cardNumber) {
      assertRejected(new PostPaymentRequest(
          cardNumber, 12, FUTURE_YEAR, "GBP", 100, "123"),
          "Card number must be 14-19 digits");
    }

    @Test
    void whenExpiryMonthIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", null, FUTURE_YEAR, "GBP", 100, "123"),
          "expiry month must not be null");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13, 15, -1})
    void whenExpiryMonthIsOutsideTheRangeThenItIsRejected(int expiryMonth) {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", expiryMonth, FUTURE_YEAR, "GBP", 100, "123"),
          "expiry month must be between 1 and 12");
    }

    @Test
    void whenExpiryYearIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, null, "GBP", 100, "123"),
          "expiry year must not be null");
    }

    @Test
    void whenExpiryIsInThePastThenItIsRejected() {
      YearMonth lastMonth = YearMonth.now(CLOCK).minusMonths(1);

      assertRejected(new PostPaymentRequest(
          "2222405343248877",
          lastMonth.getMonthValue(),
          lastMonth.getYear(),
          "GBP",
          100,
          "123"),
          "Card expiry must be in the future");
    }

    @Test
    void whenExpiryIsInTheCurrentMonthThenItIsAccepted() {
      YearMonth currentMonth = YearMonth.now(CLOCK);
      PostPaymentRequest request = new PostPaymentRequest(
          "2222405343248877",
          currentMonth.getMonthValue(),
          currentMonth.getYear(),
          "GBP",
          100,
          "123");

      assertThatCode(() -> paymentRequestValidator.validate(request))
          .doesNotThrowAnyException();
    }

    @Test
    void whenExpiryYearCannotBeRepresentedThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, Integer.MAX_VALUE, "GBP", 100, "123"),
          "expiry year must be valid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"INR", "gbp", "GB", "GBPP", ""})
    void whenCurrencyIsInvalidThenItIsRejected(String currency) {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, currency, 100, "123"),
          "Unsupported currency");
    }

    @Test
    void whenCurrencyIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, null, 100, "123"),
          "currency must not be null");
    }

    @Test
    void whenAmountIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, "GBP", null, "123"),
          "amount must not be null");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -100})
    void whenAmountIsNotPositiveThenItIsRejected(int amount) {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, "GBP", amount, "123"),
          "Amount must be greater than 0");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12", "12345", "12a", ""})
    void whenCvvIsInvalidThenItIsRejected(String cvv) {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, "GBP", 100, cvv),
          "CVV must be 3-4 digits");
    }

    @Test
    void whenCvvIsMissingThenItIsRejected() {
      assertRejected(new PostPaymentRequest(
          "2222405343248877", 12, FUTURE_YEAR, "GBP", 100, null),
          "cvv must not be null");
    }

    @Test
    void whenSeveralFieldsAreInvalidThenTheSelectedMessageIsDeterministic() {
      assertRejected(new PostPaymentRequest(
          "123", 12, FUTURE_YEAR, "GBP", 0, "123"),
          "Amount must be greater than 0");
    }
  }
}
