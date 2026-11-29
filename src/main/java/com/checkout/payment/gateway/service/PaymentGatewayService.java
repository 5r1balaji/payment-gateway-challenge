package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.model.PostPaymentResponse;
import com.checkout.payment.gateway.repository.BankClient;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class PaymentGatewayService {
  private final PaymentsRepository paymentsRepository;
  private final BankClient bankClient;

  public PaymentGatewayService(
      PaymentsRepository paymentsRepository,
      BankClient bankClient
  ) {
    this.paymentsRepository = paymentsRepository;
    this.bankClient = bankClient;
  }

  public PostPaymentResponse getPaymentById(UUID id) {
    log.debug("Requesting access to to payment with ID {}", id);
    return paymentsRepository.get(id).orElseThrow(() -> new EventProcessingException("Invalid ID"));
  }

  public PostPaymentResponse processPayment(PostPaymentRequest request) {
    String lastFour = request.cardNumber()
        .substring(request.cardNumber().length() - 4);

    BankPaymentResponse bankResponse = bankClient.authorisePayment(request);

    log.debug("Payment for the card ending {} was authorized as {} and authorization code was {}",
        lastFour,
        bankResponse.authorized(),
        bankResponse.authorizationCode()
    );
    PaymentStatus status = bankResponse.authorized()
        ? PaymentStatus.AUTHORIZED
        : PaymentStatus.DECLINED;


    PostPaymentResponse payment = new PostPaymentResponse(
        UUID.randomUUID(),
        status,
        lastFour,
        request.expiryMonth(),
        request.expiryYear(),
        request.currency(),
        request.amount()
    );

    paymentsRepository.add(payment);
    return payment;
  }
}
