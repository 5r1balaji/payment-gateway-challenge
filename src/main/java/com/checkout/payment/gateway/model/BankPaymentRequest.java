package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BankPaymentRequest(
    @JsonProperty(value = "card_number")
    String cardNumber,
    @JsonProperty(value = "expiry_date")
    String expiryDate,
    String currency,
    Integer amount,
    String cvv
) {

}
