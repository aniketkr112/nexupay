package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.enums.PaymentWebhookStatus;
import com.nexupay.payment.payment.repository.PaymentWebhookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PaymentWebhookClaimServiceTest {

    private PaymentWebhookRepository paymentWebhookRepository;
    private PaymentWebhookClaimService paymentWebhookClaimService;

    @BeforeEach
    void setUp() {
        paymentWebhookRepository = mock(PaymentWebhookRepository.class);

        paymentWebhookClaimService =
                new PaymentWebhookClaimService(paymentWebhookRepository);
    }

    @Test
    void shouldReturnTrueWhenOneWebhookIsClaimed() {

        Long webhookId = 101L;

        LocalDateTime expiryTime =
                LocalDateTime.of(2026, 12, 5, 14, 0);

        when(paymentWebhookRepository.claimWebhook(
                webhookId,
                PaymentWebhookStatus.PENDING,
                expiryTime
        )).thenReturn(1);

        boolean result =
                paymentWebhookClaimService.claimWebhook(webhookId, expiryTime);

        assertTrue(result);

        verify(paymentWebhookRepository).claimWebhook(
                webhookId,
                PaymentWebhookStatus.PENDING,
                expiryTime
        );
    }

    @Test
    void shouldReturnFalseWhenNoWebhookIsClaimed() {

        Long webhookId = 101L;

        LocalDateTime expiryTime =
                LocalDateTime.of(2026, 12, 5, 14, 0);

        when(paymentWebhookRepository.claimWebhook(
                webhookId,
                PaymentWebhookStatus.PENDING,
                expiryTime
        )).thenReturn(0);

        boolean result =
                paymentWebhookClaimService.claimWebhook(webhookId, expiryTime);

        assertFalse(result);

        verify(paymentWebhookRepository).claimWebhook(
                webhookId,
                PaymentWebhookStatus.PENDING,
                expiryTime
        );
    }
}