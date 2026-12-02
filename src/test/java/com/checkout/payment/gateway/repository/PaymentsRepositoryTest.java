package com.checkout.payment.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.PostPaymentResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PaymentsRepositoryTest {

  @Test
  void retrievesAPaymentById() {
    PaymentsRepository repository = new PaymentsRepository();
    PostPaymentResponse payment = payment();

    repository.add(payment);

    assertThat(repository.get(payment.id())).contains(payment);
  }

  private PostPaymentResponse payment() {
    return new PostPaymentResponse(
        UUID.randomUUID(), PaymentStatus.AUTHORIZED, "8877", 12, 2028, "GBP", 100);
  }
}
