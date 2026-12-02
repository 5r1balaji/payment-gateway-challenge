package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PostPaymentRequest(

    @NotNull(message = "card number must not be null")
    @Pattern(regexp = "\\d{14,19}", message = "Card number must be 14-19 digits")
    @JsonProperty("card_number")
    String cardNumber,

    @NotNull(message = "expiry month must not be null")
    @Min(value = 1, message = "expiry month must be between 1 and 12") @Max(value = 12, message = "expiry month must be between 1 and 12")
    @JsonProperty("expiry_month")
    Integer expiryMonth,

    @NotNull(message = "expiry year must not be null")
    @JsonProperty("expiry_year")
    Integer expiryYear,

    @NotNull(message = "currency must not be null")
    @Pattern(regexp = "USD|GBP|EUR", message = "Unsupported currency")
    String currency,

    @NotNull(message = "amount must not be null")
    @Min(value = 1, message = "Amount must be greater than 0")
    Integer amount,

    @NotNull(message = "cvv must not be null")
    @Pattern(regexp = "\\d{3,4}", message = "CVV must be 3-4 digits")
    String cvv
) {
}
