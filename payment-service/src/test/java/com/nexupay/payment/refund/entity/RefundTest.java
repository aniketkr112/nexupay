
package com.nexupay.payment.refund.entity;

import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.refund.dto.request.CreateRefundRequest;
import com.nexupay.payment.refund.enums.RefundStatus;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefundTest {

    private Payment createPayment() {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                100L,
                "PAY_TEST_123",
                request,
                java.time.LocalDateTime.now().plusHours(1)
        );
    }

    private Refund createRefund() {

        CreateRefundRequest request = mock(CreateRefundRequest.class);

        when(request.getAmount())
                .thenReturn(new BigDecimal("199.00"));

        return Refund.create(
                "REFU_TEST_123",
                "MERCHANT_REF_123",
                createPayment(),
                request
        );
    }

    @Test
    void shouldCreateRefundWithCorrectDetails() {

        Refund refund = createRefund();

        assertEquals("REFU_TEST_123", refund.getRefundId());
        assertEquals("MERCHANT_REF_123", refund.getMerchantRefundId());
        assertEquals("PAY_TEST_123", refund.getPaymentId());

        assertEquals(new BigDecimal("199.00"), refund.getAmount());
        assertEquals("INR", refund.getCurrency());

        assertEquals(RefundStatus.PENDING, refund.getStatus());

        assertFalse(refund.isBankSubmissionAttempted());

        assertNull(refund.getBankReferenceId());
        assertNull(refund.getProcessingStartedAt());
    }

    @Test
    void shouldMarkRefundAsSuccessful() {

        Refund refund = createRefund();

        refund.markSuccessful("BANK_REF_123");

        assertEquals(RefundStatus.SUCCESS, refund.getStatus());
        assertEquals("BANK_REF_123", refund.getBankReferenceId());
    }

    @Test
    void shouldMarkRefundAsFailed() {

        Refund refund = createRefund();

        refund.markFailed();

        assertEquals(RefundStatus.FAILED, refund.getStatus());
    }

    @Test
    void shouldMarkBankSubmissionAsAttempted() {

        Refund refund = createRefund();

        refund.markBankSubmissionAttempted();

        assertTrue(refund.isBankSubmissionAttempted());
    }

    @Test
    void shouldSetProcessingStartedAt() {

        Refund refund = createRefund();

        refund.startProcessing();

        assertNotNull(refund.getProcessingStartedAt());
    }

    @Test
    void shouldClearProcessingStartedAt() {

        Refund refund = createRefund();

        refund.startProcessing();

        refund.clearProcessing();

        assertNull(refund.getProcessingStartedAt());
    }

    @Test
    void shouldInitializeTimestampsBeforePersistence() {

        Refund refund = createRefund();

        refund.prePersist();

        assertNotNull(refund.getCreatedAt());
        assertNotNull(refund.getUpdatedAt());
    }

    @Test
    void shouldInitializeUpdatedAtBeforeUpdate() {

        Refund refund = createRefund();

        refund.prePersist();

        var originalCreatedAt = refund.getCreatedAt();

        refund.preUpdate();

        assertNotNull(refund.getUpdatedAt());
        assertEquals(originalCreatedAt, refund.getCreatedAt());
    }
}
