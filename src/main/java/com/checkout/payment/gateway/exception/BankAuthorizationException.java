package com.checkout.payment.gateway.exception;

public class BankAuthorizationException extends RuntimeException {
  public BankAuthorizationException(String message) {
    super(message);
  }
}