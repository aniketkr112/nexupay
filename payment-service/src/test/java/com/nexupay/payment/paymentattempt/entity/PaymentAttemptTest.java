
package com.nexupay.payment.paymentattempt.entity;

import com.nexupay.payment.bank.enums.BankFailureReason;
import com.nexupay.payment.common.enums.PaymentAttemptStatus;
import com.nexupay.payment.common.enums.PaymentMethod;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PaymentAttemptTest {

    private Payment createPayment() {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                100L,
                "PAY_TEST_123",
                request,
                LocalDateTime.now().plusHours(1)
        );
    }

    @Test
    void shouldCreatePaymentAttemptWithInitialValues() {

        Payment payment = createPayment();

        PaymentAttempt attempt = new PaymentAttempt(
                "ATT_TEST_123",
                payment,
                1,
                PaymentMethod.UPI
        );

        assertEquals("ATT_TEST_123", attempt.getAttemptId());
        assertSame(payment, attempt.getPayment());
        assertEquals(1, attempt.getAttemptNumber());
        assertEquals(PaymentMethod.UPI, attempt.getPaymentMethod());

        assertEquals(PaymentAttemptStatus.CREATED, attempt.getStatus());

        assertNull(attempt.getFailureReason());
        assertNull(attempt.getBankReferenceId());

        assertNotNull(attempt.getCreatedAt());
        assertNotNull(attempt.getUpdatedAt());
    }

    @Test
    void shouldMarkAttemptAsSuccessful() {

        PaymentAttempt attempt = new PaymentAttempt(
                "ATT_TEST_123",
                createPayment(),
                1,
                PaymentMethod.UPI
        );

        attempt.markFailed(BankFailureReason.INSUFFICIENT_BALANCE);

        attempt.markSuccess("BANK_REF_123");

        assertEquals(PaymentAttemptStatus.SUCCESS, attempt.getStatus());
        assertEquals("BANK_REF_123", attempt.getBankReferenceId());
        assertNull(attempt.getFailureReason());
    }

    @Test
    void shouldMarkAttemptAsFailed() {

        PaymentAttempt attempt = new PaymentAttempt(
                "ATT_TEST_123",
                createPayment(),
                1,
                PaymentMethod.UPI
        );

        attempt.markSuccess("BANK_REF_123");

        attempt.markFailed(BankFailureReason.INSUFFICIENT_BALANCE);

        assertEquals(PaymentAttemptStatus.FAILED, attempt.getStatus());
        assertEquals(
                BankFailureReason.INSUFFICIENT_BALANCE,
                attempt.getFailureReason()
        );
        assertNull(attempt.getBankReferenceId());
    }

    @Test
    void shouldMarkAttemptAsUnknown() {

        PaymentAttempt attempt = new PaymentAttempt(
                "ATT_TEST_123",
                createPayment(),
                1,
                PaymentMethod.UPI
        );

        attempt.markSuccess("BANK_REF_123");

        attempt.markUnknown(BankFailureReason.NETWORK_ERROR);

        assertEquals(PaymentAttemptStatus.CREATED, attempt.getStatus());
        assertEquals(
                BankFailureReason.NETWORK_ERROR,
                attempt.getFailureReason()
        );
        assertNull(attempt.getBankReferenceId());
    }
}
