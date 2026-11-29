package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record PaymentResponse (
    @JsonProperty(value = "payment_reference_id")
    UUID paymentReferenceId
){

}
