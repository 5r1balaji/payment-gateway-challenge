package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.exception.BankAuthorizationException;
import com.checkout.payment.gateway.model.BankPaymentRequest;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@AllArgsConstructor
@Repository
@Slf4j
public class BankRepository implements BankClient{

  private final RestTemplate bankRestTemplate;

  @Override
  public BankPaymentResponse authorisePayment(PostPaymentRequest request) {

    BankPaymentRequest bankRequest = new BankPaymentRequest(
        request.cardNumber(),
        String.format("%02d/%d", request.expiryMonth(), request.expiryYear()),
        request.currency(),
        request.amount(),
        request.cvv()
    );

    try {
      return bankRestTemplate.postForObject("/payments", bankRequest, BankPaymentResponse.class);
    } catch (RestClientException e) {
      log.error("Bank payment authorisation failed", e);
      throw new BankAuthorizationException("Bank authorization failed");
    }
  }
}
