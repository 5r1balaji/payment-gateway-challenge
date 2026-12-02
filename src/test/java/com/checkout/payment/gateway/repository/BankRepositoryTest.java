package com.checkout.payment.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.exception.BankAuthorizationException;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class BankRepositoryTest {

  private static final String BANK_URL = "http://bank.example";

  private MockRestServiceServer server;
  private BankRepository bankRepository;

  @BeforeEach
  void setUp() {
    RestTemplate restTemplate = new RestTemplateBuilder().rootUri(BANK_URL).build();
    server = MockRestServiceServer.bindTo(restTemplate).build();
    bankRepository = new BankRepository(restTemplate);
  }

  @AfterEach
  void tearDown() {
    server.verify();
  }

  private PostPaymentRequest validRequest() {
    return new PostPaymentRequest(
        "2222405343248877", 4, LocalDate.now().getYear() + 2, "GBP", 100, "123");
  }

  @Test
  void forwardsTheExpectedPaymentShapeToTheBank() {
    server.expect(requestTo(BANK_URL + "/payments"))
        .andExpect(method(POST))
        .andExpect(content().json("""
            {
              "card_number": "2222405343248877",
              "expiry_date": "04/%d",
              "currency": "GBP",
              "amount": 100,
              "cvv": "123"
            }
            """.formatted(LocalDate.now().getYear() + 2)))
        .andRespond(withSuccess("""
            {"authorized": true, "authorization_code": "auth-code"}
            """, MediaType.APPLICATION_JSON));

    BankPaymentResponse response = bankRepository.authorisePayment(validRequest());

    assertThat(response.authorized()).isTrue();
    assertThat(response.authorizationCode()).isEqualTo("auth-code");
  }

  @Test
  void bankHttpFailuresAreWrapped() {
    server.expect(requestTo(BANK_URL + "/payments"))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

    assertThatThrownBy(() -> bankRepository.authorisePayment(validRequest()))
        .isInstanceOf(BankAuthorizationException.class)
        .hasMessage("Bank authorization failed");
  }

  @Test
  void anEmptyBankResponseIsRejected() {
    server.expect(requestTo(BANK_URL + "/payments"))
        .andRespond(withStatus(HttpStatus.OK));

    assertThatThrownBy(() -> bankRepository.authorisePayment(validRequest()))
        .isInstanceOf(BankAuthorizationException.class)
        .hasMessage("Bank returned an empty authorization response");
  }
}
