
package com.nexupay.payment.paymentattempt.service;

import com.nexupay.payment.bank.dto.BankRequest;
import com.nexupay.payment.bank.dto.BankResponse;
import com.nexupay.payment.bank.service.BankService;

import com.nexupay.payment.common.enums.PaymentAttemptStatus;
import com.nexupay.payment.common.enums.PaymentMethod;
import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.common.exception.CheckoutAccessDeniedException;

import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.service.CheckoutAuthorizationService;

import com.nexupay.payment.paymentattempt.dto.UpiPaymentAttemptRequest;
import com.nexupay.payment.paymentattempt.dto.UpiPaymentAttemptResponse;
import com.nexupay.payment.paymentattempt.entity.PaymentAttempt;
import com.nexupay.payment.paymentattempt.service.transaction.PaymentAttemptTransactionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentAttemptServiceImplTest {

    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String ATTEMPT_ID = "ATT_TEST_123";
    private static final String UPI_ID = "customer@upi";
    private static final String AUTH_HEADER = "Bearer checkout-token";

    private BankService bankService;
    private PaymentAttemptTransactionService paymentAttemptTransactionService;
    private CheckoutAuthorizationService checkoutAuthorizationService;

    private PaymentAttemptServiceImpl paymentAttemptService;

    @BeforeEach
    void setUp() {

        bankService = mock(BankService.class);

        paymentAttemptTransactionService =
                mock(PaymentAttemptTransactionService.class);

        checkoutAuthorizationService =
                mock(CheckoutAuthorizationService.class);

        paymentAttemptService = new PaymentAttemptServiceImpl(
                bankService,
                paymentAttemptTransactionService,
                checkoutAuthorizationService
        );
    }

    private UpiPaymentAttemptRequest createRequest() {

        UpiPaymentAttemptRequest request =
                mock(UpiPaymentAttemptRequest.class);

        when(request.getPaymentId()).thenReturn(PAYMENT_ID);
        when(request.getUpiId()).thenReturn(UPI_ID);

        return request;
    }

    private PaymentAttempt createAttempt(PaymentStatus paymentStatus) {

        Payment payment = mock(Payment.class);

        when(payment.getPaymentId()).thenReturn(PAYMENT_ID);
        when(payment.getAmount()).thenReturn(new BigDecimal("499.00"));
        when(payment.getStatus()).thenReturn(paymentStatus);

        return new PaymentAttempt(
                ATTEMPT_ID,
                payment,
                1,
                PaymentMethod.UPI
        );
    }

    private void mockPaymentProcessing(
            UpiPaymentAttemptRequest request,
            PaymentAttempt attempt,
            BankResponse bankResponse
    ) {

        when(paymentAttemptTransactionService.preparePaymentAttempt(request))
                .thenReturn(attempt);

        when(bankService.processPayment(any(BankRequest.class)))
                .thenReturn(bankResponse);

        when(paymentAttemptTransactionService.finalizePaymentAttempt(
                ATTEMPT_ID,
                bankResponse
        )).thenReturn(attempt);
    }

    @Test
    void shouldReturnSuccessfulResponseWhenBankPaymentSucceeds() {

        UpiPaymentAttemptRequest request = createRequest();

        PaymentAttempt attempt = createAttempt(PaymentStatus.SUCCESS);

        BankResponse bankResponse =
                BankResponse.success("BANK_REF_123");

        mockPaymentProcessing(request, attempt, bankResponse);

        UpiPaymentAttemptResponse response =
                paymentAttemptService.createUpiPaymentAttempt(
                        request,
                        AUTH_HEADER
                );

        assertNotNull(response);

        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals(ATTEMPT_ID, response.getAttemptId());
        assertEquals(PaymentStatus.SUCCESS, response.getStatus());

        assertEquals(
                "Payment completed successfully.",
                response.getMessage()
        );

        verify(checkoutAuthorizationService)
                .authorize(PAYMENT_ID, AUTH_HEADER);

        verify(paymentAttemptTransactionService)
                .preparePaymentAttempt(request);

        verify(bankService)
                .processPayment(any(BankRequest.class));

        verify(paymentAttemptTransactionService)
                .finalizePaymentAttempt(ATTEMPT_ID, bankResponse);
    }

    @Test
    void shouldReturnInsufficientBalanceMessageWhenBankPaymentFails() {

        UpiPaymentAttemptRequest request = createRequest();

        PaymentAttempt attempt = createAttempt(PaymentStatus.CREATED);

        BankResponse bankResponse = BankResponse.failed();

        mockPaymentProcessing(request, attempt, bankResponse);

        UpiPaymentAttemptResponse response =
                paymentAttemptService.createUpiPaymentAttempt(
                        request,
                        AUTH_HEADER
                );

        assertEquals(PaymentStatus.CREATED, response.getStatus());

        assertEquals(
                "Insufficient balance.",
                response.getMessage()
        );
    }

    @Test
    void shouldReturnPaymentFailedMessageWhenBankTransactionIsNotFound() {

        UpiPaymentAttemptRequest request = createRequest();

        PaymentAttempt attempt = createAttempt(PaymentStatus.CREATED);

        BankResponse bankResponse = BankResponse.notFound();

        mockPaymentProcessing(request, attempt, bankResponse);

        UpiPaymentAttemptResponse response =
                paymentAttemptService.createUpiPaymentAttempt(
                        request,
                        AUTH_HEADER
                );

        assertEquals(PaymentStatus.CREATED, response.getStatus());

        assertEquals(
                "Payment failed.",
                response.getMessage()
        );
    }

    @Test
    void shouldReturnPendingVerificationMessageWhenBankResponseIsUnknown() {

        UpiPaymentAttemptRequest request = createRequest();

        PaymentAttempt attempt = createAttempt(PaymentStatus.CREATED);

        BankResponse bankResponse = BankResponse.unknown();

        mockPaymentProcessing(request, attempt, bankResponse);

        UpiPaymentAttemptResponse response =
                paymentAttemptService.createUpiPaymentAttempt(
                        request,
                        AUTH_HEADER
                );

        assertEquals(PaymentStatus.CREATED, response.getStatus());

        assertEquals(
                "Payment status is pending verification.",
                response.getMessage()
        );
    }

    @Test
    void shouldStopProcessingWhenCheckoutAuthorizationFails() {

        UpiPaymentAttemptRequest request = createRequest();

        when(checkoutAuthorizationService.authorize(
                PAYMENT_ID,
                AUTH_HEADER
        )).thenThrow(new CheckoutAccessDeniedException());

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> paymentAttemptService.createUpiPaymentAttempt(
                        request,
                        AUTH_HEADER
                )
        );

        verify(checkoutAuthorizationService)
                .authorize(PAYMENT_ID, AUTH_HEADER);

        verifyNoInteractions(paymentAttemptTransactionService, bankService);
    }
}
