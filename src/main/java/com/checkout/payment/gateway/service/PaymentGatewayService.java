package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankAuthorizationException;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.exception.PaymentValidationException;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.model.PostPaymentResponse;
import com.checkout.payment.gateway.repository.BankClient;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@AllArgsConstructor
public class PaymentGatewayService {
  private final PaymentsRepository paymentsRepository;
  private final BankClient bankClient;
  private final PaymentRequestValidator paymentRequestValidator;

  public PostPaymentResponse getPaymentById(UUID id) {
    log.debug("Requesting access to to payment with ID {}", id);
    return paymentsRepository.get(id).orElseThrow(() -> new EventProcessingException("Invalid ID"));
  }

  public PostPaymentResponse processPayment(PostPaymentRequest request) {
    try {
      paymentRequestValidator.validate(request);
    } catch (PaymentValidationException e) {
      log.info("Payment request has an incorrect data {}", e.getMessage());
      return getPaymentResponse(
          request,
          PaymentStatus.REJECTED,
          null
      );
    }

    String lastFour = getLastFourDigits(request.cardNumber());
    BankPaymentResponse bankResponse = bankClient.authorisePayment(request);
    if (bankResponse == null) {
      throw new BankAuthorizationException("Bank returned an empty authorization response");
    }

    PaymentStatus status = bankResponse.authorized()
        ? PaymentStatus.AUTHORIZED
        : PaymentStatus.DECLINED;

    PostPaymentResponse payment = getPaymentResponse(request, status, lastFour);
    log.debug("Payment for the card ending {} was authorized as {} and authorization code was {} reference {}",
        lastFour,
        bankResponse.authorized(),
        bankResponse.authorizationCode(),
        payment.id()
    );
    paymentsRepository.add(payment);
    return payment;
  }

  private static String getLastFourDigits(String cardNumber) {
    return cardNumber.substring(cardNumber.length() - 4);
  }

  private static PostPaymentResponse getPaymentResponse(
      PostPaymentRequest request,
      PaymentStatus status,
      String lastFour
  ) {
    return  new PostPaymentResponse(
        PaymentStatus.REJECTED.equals(status) ? null: UUID.randomUUID(),
        status,
        lastFour,
        request == null ? null : request.expiryMonth(),
        request == null ? null : request.expiryYear(),
        request == null ? null : request.currency(),
        request == null ? null : request.amount()
    );
  }
}
