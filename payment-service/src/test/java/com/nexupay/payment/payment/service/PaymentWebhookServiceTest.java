
package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.enums.PaymentWebhookStatus;
import com.nexupay.payment.common.exception.PaymentNotFoundException;
import com.nexupay.payment.common.validation.WebhookUrlValidator;
import com.nexupay.payment.payment.dto.webhook.PaymentWebhookPayload;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.entity.PaymentWebhook;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.payment.repository.PaymentWebhookRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PaymentWebhookServiceTest {

    private static final String PAYMENT_ID = "PAY_TEST_123";

    private static final String WEBHOOK_URL =
            "https://merchant.example.com/webhook";

    private RestClient restClient;
    private RestClient.RequestBodyUriSpec requestBodyUriSpec;
    private RestClient.RequestBodySpec requestBodySpec;
    private RestClient.ResponseSpec responseSpec;

    private PaymentRepository paymentRepository;
    private PaymentWebhookRepository paymentWebhookRepository;
    private WebhookUrlValidator webhookUrlValidator;

    private PaymentWebhookService paymentWebhookService;

    @BeforeEach
    void setUp() {

        restClient = mock(RestClient.class);

        requestBodyUriSpec =
                mock(RestClient.RequestBodyUriSpec.class);

        requestBodySpec =
                mock(RestClient.RequestBodySpec.class);

        responseSpec =
                mock(RestClient.ResponseSpec.class);

        paymentRepository = mock(PaymentRepository.class);

        paymentWebhookRepository =
                mock(PaymentWebhookRepository.class);

        webhookUrlValidator = mock(WebhookUrlValidator.class);

        paymentWebhookService = new PaymentWebhookService(
                restClient,
                paymentRepository,
                paymentWebhookRepository,
                webhookUrlValidator
        );
    }

    private Payment createPayment() {

        Payment payment = mock(Payment.class);

        when(payment.getPaymentId()).thenReturn(PAYMENT_ID);

        when(payment.getMerchantOrderId())
                .thenReturn("ORDER-123");

        when(payment.getAmount())
                .thenReturn(new BigDecimal("499.00"));

        when(payment.getCurrency())
                .thenReturn("INR");

        return payment;
    }

    private PaymentWebhook createWebhook() {

        return PaymentWebhook.create(
                PAYMENT_ID,
                WEBHOOK_URL
        );
    }

    private void givenSuccessfulHttpResponse() {

        when(restClient.post())
                .thenReturn(requestBodyUriSpec);

        when(requestBodyUriSpec.uri(WEBHOOK_URL))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.body(any(PaymentWebhookPayload.class)))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.retrieve())
                .thenReturn(responseSpec);

        when(responseSpec.toBodilessEntity())
                .thenReturn(ResponseEntity.ok().build());
    }

    @Test
    void shouldThrowPaymentNotFoundWhenPaymentDoesNotExist() {

        PaymentWebhook webhook = createWebhook();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> paymentWebhookService.sendWebhook(webhook)
        );

        verifyNoInteractions(
                restClient,
                webhookUrlValidator,
                paymentWebhookRepository
        );
    }

    @Test
    void shouldMarkWebhookSuccessfulWhenDeliverySucceeds() {

        PaymentWebhook webhook = createWebhook();

        // Create the mock before starting repository stubbing.
        Payment payment = createPayment();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        givenSuccessfulHttpResponse();

        paymentWebhookService.sendWebhook(webhook);

        assertEquals(
                PaymentWebhookStatus.SUCCESS,
                webhook.getStatus()
        );

        assertEquals(0, webhook.getAttemptCount());

        verify(webhookUrlValidator).validate(WEBHOOK_URL);

        verify(requestBodySpec)
                .body(any(PaymentWebhookPayload.class));

        verify(responseSpec).toBodilessEntity();

        verify(paymentWebhookRepository).save(webhook);
    }

    @Test
    void shouldIncrementAttemptWhenHttpResponseFails() {

        PaymentWebhook webhook = createWebhook();

        // Create the mock before starting repository stubbing.
        Payment payment = createPayment();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(restClient.post())
                .thenReturn(requestBodyUriSpec);

        when(requestBodyUriSpec.uri(WEBHOOK_URL))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.body(any(PaymentWebhookPayload.class)))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.retrieve())
                .thenReturn(responseSpec);

        when(responseSpec.toBodilessEntity())
                .thenThrow(
                        new HttpServerErrorException(
                                HttpStatus.INTERNAL_SERVER_ERROR
                        )
                );

        paymentWebhookService.sendWebhook(webhook);

        assertEquals(
                PaymentWebhookStatus.PENDING,
                webhook.getStatus()
        );

        assertEquals(1, webhook.getAttemptCount());

        verify(paymentWebhookRepository).save(webhook);
    }

    @Test
    void shouldIncrementAttemptWhenNetworkCommunicationFails() {

        PaymentWebhook webhook = createWebhook();

        // Create the mock before starting repository stubbing.
        Payment payment = createPayment();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(restClient.post())
                .thenReturn(requestBodyUriSpec);

        when(requestBodyUriSpec.uri(WEBHOOK_URL))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.body(any(PaymentWebhookPayload.class)))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.retrieve())
                .thenReturn(responseSpec);

        when(responseSpec.toBodilessEntity())
                .thenThrow(
                        new RestClientException("Connection timeout")
                );

        paymentWebhookService.sendWebhook(webhook);

        assertEquals(
                PaymentWebhookStatus.PENDING,
                webhook.getStatus()
        );

        assertEquals(1, webhook.getAttemptCount());

        verify(paymentWebhookRepository).save(webhook);
    }

    @Test
    void shouldMarkWebhookFailedAfterThirdDeliveryAttempt() {

        PaymentWebhook webhook = createWebhook();

        // Simulate two previous delivery failures.
        webhook.incrementAttempt();
        webhook.incrementAttempt();

        // Create the mock before starting repository stubbing.
        Payment payment = createPayment();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(restClient.post())
                .thenReturn(requestBodyUriSpec);

        when(requestBodyUriSpec.uri(WEBHOOK_URL))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.body(any(PaymentWebhookPayload.class)))
                .thenReturn(requestBodySpec);

        when(requestBodySpec.retrieve())
                .thenReturn(responseSpec);

        when(responseSpec.toBodilessEntity())
                .thenThrow(
                        new RestClientException("Connection timeout")
                );

        paymentWebhookService.sendWebhook(webhook);

        assertEquals(3, webhook.getAttemptCount());

        assertEquals(
                PaymentWebhookStatus.FAILED,
                webhook.getStatus()
        );

        verify(paymentWebhookRepository).save(webhook);
    }

    @Test
    void shouldPropagateExceptionWhenWebhookUrlValidationFails() {

        PaymentWebhook webhook = createWebhook();

        // Create the mock before starting repository stubbing.
        Payment payment = createPayment();

        when(paymentRepository.findByPaymentId(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        doThrow(new IllegalArgumentException("Invalid webhook URL"))
                .when(webhookUrlValidator)
                .validate(WEBHOOK_URL);

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentWebhookService.sendWebhook(webhook)
        );

        verifyNoInteractions(restClient, paymentWebhookRepository);
    }
}
