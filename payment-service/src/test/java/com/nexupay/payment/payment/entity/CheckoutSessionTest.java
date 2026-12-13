
package com.nexupay.payment.payment.entity;

import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.CheckoutSession;
import com.nexupay.payment.payment.entity.Payment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class CheckoutSessionTest {

    private static final String VALID_TOKEN_HASH = "a".repeat(64);

    private Payment createPayment(LocalDateTime paymentExpiresAt) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                100L,
                "PAY_TEST_123",
                request,
                paymentExpiresAt
        );
    }

    @Test
    void shouldCreateCheckoutSessionWithValidDetails() {

        LocalDateTime now = LocalDateTime.now();

        Payment payment = createPayment(now.plusHours(1));

        LocalDateTime sessionExpiry = now.plusMinutes(15);

        CheckoutSession session = CheckoutSession.create(
                payment,
                VALID_TOKEN_HASH,
                sessionExpiry
        );

        assertNotNull(session);
        assertEquals(payment, session.getPayment());
        assertEquals(VALID_TOKEN_HASH, session.getTokenHash());
        assertEquals(sessionExpiry, session.getExpiresAt());
        assertFalse(session.isRevoked());
    }

    @Test
    void shouldRevokeCheckoutSession() {

        LocalDateTime now = LocalDateTime.now();

        Payment payment = createPayment(now.plusHours(1));

        CheckoutSession session = CheckoutSession.create(
                payment,
                VALID_TOKEN_HASH,
                now.plusMinutes(15)
        );

        session.revoke();

        assertTrue(session.isRevoked());
    }

    @Test
    void shouldThrowExceptionWhenPaymentIsNull() {

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        null,
                        VALID_TOKEN_HASH,
                        LocalDateTime.now().plusMinutes(15)
                )
        );
    }

    @Test
    void shouldThrowExceptionWhenTokenHashIsNull() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        payment,
                        null,
                        LocalDateTime.now().plusMinutes(15)
                )
        );
    }

    @Test
    void shouldThrowExceptionWhenTokenHashIsInvalid() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        payment,
                        "invalid-hash",
                        LocalDateTime.now().plusMinutes(15)
                )
        );
    }

    @Test
    void shouldThrowExceptionWhenExpiryTimeIsNull() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        payment,
                        VALID_TOKEN_HASH,
                        null
                )
        );
    }

    @Test
    void shouldThrowExceptionWhenSessionExpiryIsInPast() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        payment,
                        VALID_TOKEN_HASH,
                        LocalDateTime.now().minusMinutes(5)
                )
        );
    }

    @Test
    void shouldRejectSessionThatOutlivesPayment() {

        LocalDateTime now = LocalDateTime.now();

        Payment payment = createPayment(now.plusMinutes(15));

        assertThrows(
                IllegalArgumentException.class,
                () -> CheckoutSession.create(
                        payment,
                        VALID_TOKEN_HASH,
                        now.plusMinutes(30)
                )
        );
    }

    @Test
    void shouldAllowSessionExpiryEqualToPaymentExpiry() {

        LocalDateTime now = LocalDateTime.now();

        LocalDateTime expiry = now.plusMinutes(15);

        Payment payment = createPayment(expiry);

        CheckoutSession session = CheckoutSession.create(
                payment,
                VALID_TOKEN_HASH,
                expiry
        );

        assertNotNull(session);
        assertEquals(expiry, session.getExpiresAt());
    }
}
