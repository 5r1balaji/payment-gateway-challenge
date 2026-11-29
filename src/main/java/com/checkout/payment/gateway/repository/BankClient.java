package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;

public interface BankClient {

  BankPaymentResponse authorisePayment(PostPaymentRequest paymentRequest);
}
