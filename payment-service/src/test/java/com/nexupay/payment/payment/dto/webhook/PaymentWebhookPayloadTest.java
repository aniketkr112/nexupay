
package com.nexupay.payment.payment.dto.webhook;

import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PaymentWebhookPayloadTest {

    private Payment createPayment() {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setCustomerName("Test Customer");
        request.setCustomerEmail("test@example.com");
        request.setCustomerPhone("9876543210");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                100L,
                "PAY_TEST_123",
                request,
                LocalDateTime.of(2026, 12, 10, 14, 0)
        );
    }

    @Test
    void shouldCreateWebhookPayloadWithCorrectPaymentDetails() {

        Payment payment = createPayment();

        PaymentWebhookPayload payload =
                PaymentWebhookPayload.from(payment);

        assertNotNull(payload);

        assertEquals("PAY_TEST_123", payload.getPaymentId());
        assertEquals("ORDER-123", payload.getMerchantOrderId());
        assertEquals(PaymentStatus.CREATED, payload.getStatus());
        assertEquals(new BigDecimal("499.00"), payload.getAmount());
        assertEquals("INR", payload.getCurrency());
    }

    @Test
    void shouldIncludeSuccessfulPaymentStatusInPayload() {

        Payment payment = createPayment();

        payment.markSuccessful();

        PaymentWebhookPayload payload =
                PaymentWebhookPayload.from(payment);

        assertEquals(PaymentStatus.SUCCESS, payload.getStatus());
    }

    @Test
    void shouldIncludeFailedPaymentStatusInPayload() {

        Payment payment = createPayment();

        payment.markFailed();

        PaymentWebhookPayload payload =
                PaymentWebhookPayload.from(payment);

        assertEquals(PaymentStatus.FAILED, payload.getStatus());
    }
}
