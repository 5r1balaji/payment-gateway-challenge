package com.checkout.payment.gateway.service;


import com.checkout.payment.gateway.exception.PaymentValidationException;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.Set;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class PaymentRequestValidator {
  private final Validator validator;
  private final Clock clock;

  public void validate(PostPaymentRequest request) {
    if (request == null) {
      throw new PaymentValidationException("Request body is missing or malformed");
    }

    Set<ConstraintViolation<PostPaymentRequest>> violations = validator.validate(request);
    if (!violations.isEmpty()) {
      String message = violations.stream()
          .map(ConstraintViolation::getMessage)
          .sorted()
          .findFirst()
          .orElse("Invalid payment request");

      throw new PaymentValidationException(message);
    }

    validateExpiry(request);
  }

  private void validateExpiry(PostPaymentRequest request) {
    try {
      YearMonth expiry = YearMonth.of(request.expiryYear(), request.expiryMonth());
      if (expiry.isBefore(YearMonth.now(clock))) {
        throw new PaymentValidationException("Card expiry must be in the future");
      }
    } catch (DateTimeException exception) {
      throw new PaymentValidationException("expiry year must be valid");
    }
  }
}
