
package com.nexupay.payment.payment.entity;

import com.nexupay.payment.common.enums.PaymentWebhookStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PaymentWebhookTest {

    @Test
    void shouldCreateWebhookWithInitialValues() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        assertEquals("PAY_TEST_123", webhook.getPaymentId());

        assertEquals(
                "https://merchant.example.com/webhook",
                webhook.getWebhookUrl()
        );

        assertEquals(PaymentWebhookStatus.PENDING, webhook.getStatus());

        assertEquals(0, webhook.getAttemptCount());

        assertNull(webhook.getProcessingStartedAt());
    }

    @Test
    void shouldMarkWebhookAsSuccessful() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.markSuccess();

        assertEquals(PaymentWebhookStatus.SUCCESS, webhook.getStatus());
    }

    @Test
    void shouldMarkWebhookAsFailed() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.markFailed();

        assertEquals(PaymentWebhookStatus.FAILED, webhook.getStatus());
    }

    @Test
    void shouldIncrementAttemptCount() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.incrementAttempt();
        webhook.incrementAttempt();

        assertEquals(2, webhook.getAttemptCount());
    }

    @Test
    void shouldMarkProcessingAsStarted() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.markProcessingStarted();

        assertNotNull(webhook.getProcessingStartedAt());
    }

    @Test
    void shouldClearProcessingStartedTime() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.markProcessingStarted();

        webhook.clearProcessingStarted();

        assertNull(webhook.getProcessingStartedAt());
    }

    @Test
    void shouldInitializeTimestampsBeforePersistence() {

        PaymentWebhook webhook = PaymentWebhook.create(
                "PAY_TEST_123",
                "https://merchant.example.com/webhook"
        );

        webhook.prePersist();

        assertNotNull(webhook.getCreatedAt());
        assertNotNull(webhook.getUpdatedAt());
    }
}
