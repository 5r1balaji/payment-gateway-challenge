package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankAuthorizationException;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.exception.PaymentValidationException;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.model.PostPaymentResponse;
import com.checkout.payment.gateway.repository.BankClient;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayServiceTest {

  private static final int FUTURE_YEAR = LocalDate.now().getYear() + 2;

  private static final BankPaymentResponse BANK_AUTHORIZED =
      new BankPaymentResponse(true, "0bb07405-6d44-4b50-a14f-7ae0beff13ad");
  private static final BankPaymentResponse BANK_DECLINED =
      new BankPaymentResponse(false, "");

  @Mock
  private PaymentsRepository paymentsRepository;
  @Mock
  private BankClient bankClient;
  @Mock
  private PaymentRequestValidator paymentRequestValidator;

  private PaymentGatewayService service;

  @BeforeEach
  void setUp() {
    service = new PaymentGatewayService(paymentsRepository, bankClient, paymentRequestValidator);
  }

  private PostPaymentRequest requestWithCard(String cardNumber) {
    return new PostPaymentRequest(cardNumber, 12, FUTURE_YEAR, "GBP", 100, "123");
  }

  private PostPaymentRequest validRequest() {
    return requestWithCard("2222405343248877");
  }

  @Nested
  @DisplayName("processPayment")
  class ProcessPayment {

    @Nested
    @DisplayName("When bank authorizes the payment")
    class BankAuthorizedPayment {

      @BeforeEach
      void init() {
        when(bankClient.authorisePayment(any())).thenReturn(BANK_AUTHORIZED);
      }

      @Test
      void whenBankAuthorizesThenPaymentIsAuthorized() {
        PostPaymentResponse result = service.processPayment(validRequest());

        assertThat(result.status()).isEqualTo(PaymentStatus.AUTHORIZED);
      }

      @Test
      void responseCarriesTheRequestDetailsAndAGeneratedId() {
        PostPaymentRequest request =
            new PostPaymentRequest(
                "2222405343248877",
                4,
                FUTURE_YEAR,
                "USD",
                1050,
                "123"
            );

        PostPaymentResponse result = service.processPayment(request);

        assertThat(result.id()).isNotNull();
        assertThat(result.cardNumberLastFour()).isEqualTo("8877");
        assertThat(result.expiryMonth()).isEqualTo(4);
        assertThat(result.expiryYear()).isEqualTo(FUTURE_YEAR);
        assertThat(result.currency()).isEqualTo("USD");
        assertThat(result.amount()).isEqualTo(1050);
      }

      @Test
      void thePaymentIsSavedExactlyAsItIsReturned() {
        PostPaymentResponse result = service.processPayment(validRequest());

        ArgumentCaptor<PostPaymentResponse> saved =
            ArgumentCaptor.forClass(PostPaymentResponse.class);
        verify(paymentsRepository).add(saved.capture());
        assertThat(saved.getValue()).isEqualTo(result);
      }

      @Test
      void theBankIsCalledOnceWithTheOriginalRequest() {
        when(bankClient.authorisePayment(any())).thenReturn(BANK_AUTHORIZED);
        PostPaymentRequest request = validRequest();

        service.processPayment(request);

        InOrder calls = inOrder(paymentRequestValidator, bankClient);
        calls.verify(paymentRequestValidator).validate(request);
        calls.verify(bankClient).authorisePayment(request);
      }

      @Test
      void eachPaymentGetsItsOwnId() {
        when(bankClient.authorisePayment(any())).thenReturn(BANK_AUTHORIZED);

        PostPaymentResponse first = service.processPayment(validRequest());
        PostPaymentResponse second = service.processPayment(validRequest());

        assertThat(first.id()).isNotEqualTo(second.id());
      }


      @Nested
      @DisplayName("When bank authorized true without an authorization code")
      class BankAuthWithoutAuthCode {
        @Test
        void whenBankAuthorizesWithoutACodeThenPaymentIsStillAuthorized() {
          when(bankClient.authorisePayment(any()))
              .thenReturn(new BankPaymentResponse(true, null));

          assertThat(service.processPayment(validRequest()).status())
              .isEqualTo(PaymentStatus.AUTHORIZED);
        }
      }
    }

    @Nested
    @DisplayName("When the request is invalid")
    class RejectedPayment {


      @Test
      void paymentRequestIsNullOrEmpty() {
        doThrow(new PaymentValidationException("Unsupported currency"))
            .when(paymentRequestValidator).validate(null);
        PostPaymentResponse result = service.processPayment(null);

        assertThat(result.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(result.cardNumberLastFour()).isNull();
        assertThat(result.expiryMonth()).isNull();
        assertThat(result.expiryYear()).isNull();
        assertThat(result.currency()).isNull();
        assertThat(result.amount()).isNull();
        verifyNoInteractions(bankClient);
      }

      @Test
      void paymentIsRejectedAndTheBankIsNeverCalled() {
        PostPaymentRequest invalidRequest = new PostPaymentRequest(
            "2222405343248877", 12, FUTURE_YEAR, "INR", 100, "123");
        doThrow(new PaymentValidationException("Unsupported currency"))
            .when(paymentRequestValidator).validate(invalidRequest);

        PostPaymentResponse result = service.processPayment(invalidRequest);

        assertThat(result.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(result.cardNumberLastFour()).isNull();
        verifyNoInteractions(bankClient);
      }

      @Test
      void rejectedPaymentWithMissingExpiryValuesCanBeReturnedAndSaved() {
        PostPaymentRequest invalidRequest = new PostPaymentRequest(
            null, null, null, null, null, null);
        doThrow(new PaymentValidationException("card number must not be null"))
            .when(paymentRequestValidator).validate(invalidRequest);

        PostPaymentResponse result = service.processPayment(invalidRequest);

        assertThat(result.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(result.expiryMonth()).isNull();
        assertThat(result.expiryYear()).isNull();
        verifyNoInteractions(bankClient);
      }
    }

    @Nested
    @DisplayName("When bank declines the payment")
    class BankDeclinedPayment {

      @BeforeEach
      void init() {
        when(bankClient.authorisePayment(any())).thenReturn(BANK_DECLINED);
      }

      @Test
      void paymentIsDeclined() {

        PostPaymentResponse result = service.processPayment(validRequest());

        assertThat(result.status()).isEqualTo(PaymentStatus.DECLINED);
      }

      @Test
      void declinedPaymentsAreSaved() {
        PostPaymentResponse result = service.processPayment(validRequest());

        verify(paymentsRepository).add(result);
      }
    }


    @Nested
    @DisplayName("When call to bank fails")
    class BankCallFailed {

      @Test
      void emptyBankResponseIsReportedAsAnAuthorizationFailure() {
        when(bankClient.authorisePayment(any())).thenReturn(null);

        assertThatThrownBy(() -> service.processPayment(validRequest()))
            .isInstanceOf(BankAuthorizationException.class)
            .hasMessage("Bank returned an empty authorization response");

        verify(paymentsRepository, never()).add(any());
      }

      @Test
      void nothingIsSavedAndTheErrorPropagates() {
        when(bankClient.authorisePayment(any()))
            .thenThrow(new RuntimeException("Acquiring bank unavailable"));
        PostPaymentRequest request = validRequest();

        assertThatThrownBy(() -> service.processPayment(request))
            .isInstanceOf(RuntimeException.class)
            .hasMessage("Acquiring bank unavailable");

        verify(paymentsRepository, never()).add(any());
        verifyNoInteractions(paymentsRepository);
      }
    }
  }

  @Nested
  @DisplayName("getPaymentById")
  class GetPaymentById {

    @Test
    void whenThePaymentExistsThenItIsReturned() {
      PostPaymentResponse payment = new PostPaymentResponse(
          UUID.randomUUID(), PaymentStatus.AUTHORIZED, "4321", 12, FUTURE_YEAR, "USD", 10);
      when(paymentsRepository.get(payment.id())).thenReturn(Optional.of(payment));

      assertThat(service.getPaymentById(payment.id())).isEqualTo(payment);
    }

    @Test
    void whenThePaymentDoesNotExistThenAnExceptionIsThrown() {
      UUID id = UUID.randomUUID();
      when(paymentsRepository.get(id)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.getPaymentById(id))
          .isInstanceOf(EventProcessingException.class)
          .hasMessage("Invalid ID");
    }

    @Test
    void theBankIsNeverCalledWhenRetrievingAPayment() {
      UUID id = UUID.randomUUID();
      when(paymentsRepository.get(id)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.getPaymentById(id))
          .isInstanceOf(EventProcessingException.class);

      verifyNoInteractions(bankClient);
    }
  }
}
