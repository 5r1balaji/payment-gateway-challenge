package com.checkout.payment.gateway.controller;


import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.PostPaymentResponse;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.client.RestTemplate;


@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  @Autowired
  private MockMvc mvc;
  @Autowired
  PaymentsRepository paymentsRepository;
  private static final String POST_PAYMENT_PATH = "/api/v1/payments";
  private static final String GET_PAYMENT_PATH = "/api/v1/payment/";
  private static final int FUTURE_YEAR = LocalDate.now().getYear() + 2;
  private static final String SERVICE_UNAVAILABLE_CARD = "2222405343248870";
  private static final String AUTHORIZED_CARD = "2222405343248877";
  private static final String DECLINED_CARD = "2222405343248876";
  private static final String BANK_FAILURE_MESSAGE =
      "Payment could not be processed due to an issue with the acquiring bank.";
  private static final String EXPIRY_MESSAGE = "Card expiry must be in the future";
  private static final String CURRENCY_MESSAGE = "Unsupported currency";
  private static final String CVV_MESSAGE = "CVV must be 3-4 digits";
  private static final String CARD_NUMBER_REQUIRED_MESSAGE = "card number must not be null";
  private static final String EXPIRY_MONTH_REQUIRED_MESSAGE = "expiry month must not be null";
  private static final String EXPIRY_MONTH_RANGE_MESSAGE = "expiry month must be between 1 and 12";

  private Map<String, Object> validPayment() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("card_number", AUTHORIZED_CARD);
    body.put("expiry_month", 12);
    body.put("expiry_year", FUTURE_YEAR);
    body.put("currency", "GBP");
    body.put("amount", 100);
    body.put("cvv", "123");
    return body;
  }

  private ResultActions postPayment(Map<String, Object> body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post(POST_PAYMENT_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .content(new ObjectMapper().writeValueAsString(body)));
  }

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    PostPaymentResponse payment = new PostPaymentResponse(
        UUID.randomUUID(),
        PaymentStatus.AUTHORIZED,
        "4321",
        12,
        2024,
        "USD",
        10
    );

    paymentsRepository.add(payment);

    mvc.perform(MockMvcRequestBuilders.get(GET_PAYMENT_PATH + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(payment.status().getName()))
        .andExpect(jsonPath("$.card_number_last_four").value(payment.cardNumberLastFour()))
        .andExpect(jsonPath("$.expiry_month").value(payment.expiryMonth()))
        .andExpect(jsonPath("$.expiry_year").value(payment.expiryYear()))
        .andExpect(jsonPath("$.currency").value(payment.currency()))
        .andExpect(jsonPath("$.amount").value(payment.amount()));
  }

  @Test
  void whenPaymentWithIdDoesNotExistThen404IsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get(GET_PAYMENT_PATH + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Page not found"));
  }


  @Nested
  @DisplayName("POST /payment")
  class PaymentProcess {
    @Nested
    @DisplayName("When the requests were sent to Acquiring banks")
    class AcquiringBanksResponses {

      public static final String ACQUIRING_BANK_URL = "http://localhost:8080";
      @Autowired
      @Qualifier("bankRestTemplate")
      RestTemplate bankRestTemplate;

      MockRestServiceServer server;

      @BeforeEach
      void setUp() {
        server = MockRestServiceServer.bindTo(bankRestTemplate).build();
      }

      @AfterEach
      void tearDown() {
        server.verify();
      }

      private String bankPaymentsUrl() {
        return ACQUIRING_BANK_URL + "/payments";
      }

      @Test
      void whenAcquiringBankIssuesASuccessfulResponse() throws Exception {

        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withSuccess("""
                     {
                      "authorized": true,
                       "authorization_code": "0bb07405-6d44-4b50-a14f-7ae0beff13ad"
                     }
                """, MediaType.APPLICATION_JSON));

        postPayment(validPayment())
            .andExpect(status().is2xxSuccessful())
            .andExpect(jsonPath("$.status").value("Authorized"))
            .andExpect(jsonPath("$.card_number_last_four").value("8877"))
            .andExpect(jsonPath("$.expiry_month").value(12))
            .andExpect(jsonPath("$.expiry_year").value(FUTURE_YEAR))
            .andExpect(jsonPath("$.currency").value("GBP"))
            .andExpect(jsonPath("$.amount").value(100))
            .andExpect(jsonPath("$.id").isNotEmpty());
      }


      @Test
      void whenAcquiringBankIssuesADeclinedResponse() throws Exception {

        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withSuccess("""
                     {
                       "authorized": false,
                       "authorization_code": ""
                     }
                """, MediaType.APPLICATION_JSON));
        Map<String, Object> paymentRequest = validPayment();
        paymentRequest.put("card_number", DECLINED_CARD);

        postPayment(paymentRequest)
            .andExpect(status().is2xxSuccessful())
            .andExpect(jsonPath("$.status").value("Declined"))
            .andExpect(jsonPath("$.card_number_last_four").value("8876"))
            .andExpect(jsonPath("$.expiry_month").value(12))
            .andExpect(jsonPath("$.expiry_year").value(FUTURE_YEAR))
            .andExpect(jsonPath("$.currency").value("GBP"))
            .andExpect(jsonPath("$.amount").value(100))
            .andExpect(jsonPath("$.id").isNotEmpty());
      }

      @Test
      void whenAcquiringBankIssuesA503ResponseShouldReturn500() throws Exception {
        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        Map<String, Object> paymentRequest = validPayment();
        paymentRequest.put("card_number", SERVICE_UNAVAILABLE_CARD);

        postPayment(paymentRequest)
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.message").value(
                "Payment could not be processed due to an issue with the acquiring bank."));
      }

      @Test
      void whenPaymentIsProcessedThenItCanBeRetrievedById() throws Exception {
        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withSuccess("""
                {
                  "authorized": true,
                  "authorization_code": "0bb07405-6d44-4b50-a14f-7ae0beff13ad"
                }
                """, MediaType.APPLICATION_JSON));

        String responseBody = postPayment(validPayment())
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(responseBody, "$.id");

        mvc.perform(MockMvcRequestBuilders.get(GET_PAYMENT_PATH + id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.status").value("Authorized"))
            .andExpect(jsonPath("$.card_number_last_four").value("8877"));
      }

      @Test
      void whenCardExpiresThisMonthThenPaymentIsAccepted() throws Exception {
        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withSuccess("""
                {
                  "authorized": true,
                  "authorization_code": "0bb07405-6d44-4b50-a14f-7ae0beff13ad"
                }
                """, MediaType.APPLICATION_JSON));

        YearMonth now = YearMonth.now();
        Map<String, Object> body = validPayment();
        body.put("expiry_month", now.getMonthValue());
        body.put("expiry_year", now.getYear());

        postPayment(body).andExpect(status().isOk());
      }

      @Test
      void whenBankCannotBeReachedThenGatewayReturns503() throws Exception {
        server.expect(requestTo(bankPaymentsUrl()))
            .andRespond(withException(new IOException("Connection refused")));

        postPayment(validPayment())
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.message").value(BANK_FAILURE_MESSAGE));
      }
    }


    @Nested
    @DisplayName("When the request is invalid it is rejected and the bank is never called")
    class RejectedRequests {

      @Test
      void whenCardNumberIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("card_number");

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(CARD_NUMBER_REQUIRED_MESSAGE));
      }

      @ParameterizedTest
      @ValueSource(strings = {
          "1234567890123",         // 13 digits, too short
          "12345678901234567890",  // 20 digits, too long
          "1234abcd56789012",      // contains letters
          "1234 5678 9012 3456",   // contains spaces
          ""                       // empty
      })
      void whenCardNumberIsInvalid(String cardNumber) throws Exception {
        Map<String, Object> body = validPayment();
        body.put("card_number", cardNumber);

        postPayment(body).andExpect(status().isBadRequest());
      }

      @Test
      void whenExpiryMonthIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("expiry_month");

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(EXPIRY_MONTH_REQUIRED_MESSAGE));
      }

      @ParameterizedTest
      @ValueSource(ints = {0, 13, 15, -1})
      void whenExpiryMonthIsOutsideTheRange(int month) throws Exception {
        Map<String, Object> body = validPayment();
        body.put("expiry_month", month);

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(EXPIRY_MONTH_RANGE_MESSAGE));
      }

      @Test
      void whenExpiryYearIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("expiry_year");

        postPayment(body).andExpect(status().isBadRequest());
      }

      @Test
      void whenExpiryYearIsInThePast() throws Exception {
        Map<String, Object> body = validPayment();
        body.put("expiry_year", LocalDate.now().getYear() - 1);

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(EXPIRY_MESSAGE));
      }

      @Test
      void whenCardExpiredLastMonth() throws Exception {
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        Map<String, Object> body = validPayment();
        body.put("expiry_month", lastMonth.getMonthValue());
        body.put("expiry_year", lastMonth.getYear());

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(EXPIRY_MESSAGE));
      }


      @ParameterizedTest
      @ValueSource(strings = {"INR", "gbp", "GB", "GBPP", ""})
      void whenCurrencyIsInvalid(String currency) throws Exception {
        Map<String, Object> body = validPayment();
        body.put("currency", currency);

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(CURRENCY_MESSAGE));
      }

      @Test
      void whenCurrencyIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("currency");

        postPayment(body).andExpect(status().isBadRequest());
      }


      @Test
      void whenAmountIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("amount");

        postPayment(body).andExpect(status().isBadRequest());
      }

      @ParameterizedTest
      @ValueSource(ints = {0, -100})
      void whenAmountIsNotPositive(int amount) throws Exception {
        Map<String, Object> body = validPayment();
        body.put("amount", amount);

        postPayment(body).andExpect(status().isBadRequest());
      }

      @Test
      void whenAmountIsNotANumber() throws Exception {
        Map<String, Object> body = validPayment();
        body.put("amount", "abc");

        postPayment(body).andExpect(status().isBadRequest());
      }

      @ParameterizedTest
      @ValueSource(strings = {"abc", "12", "12345", "12a", ""})
      void whenCvvIsInvalid(String cvv) throws Exception {
        Map<String, Object> body = validPayment();
        body.put("cvv", cvv);

        postPayment(body)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(CVV_MESSAGE));
      }

      @Test
      void whenCvvIsMissing() throws Exception {
        Map<String, Object> body = validPayment();
        body.remove("cvv");

        postPayment(body).andExpect(status().isBadRequest());
      }
    }
  }
}
