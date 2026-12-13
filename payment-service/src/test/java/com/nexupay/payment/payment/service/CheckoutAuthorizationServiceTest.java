
package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.exception.CheckoutAccessDeniedException;
import com.nexupay.payment.payment.entity.CheckoutSession;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.CheckoutSessionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CheckoutAuthorizationServiceTest {

    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String RAW_TOKEN = "checkout-token-123";
    private static final String TOKEN_HASH = "a".repeat(64);

    private CheckoutSessionRepository checkoutSessionRepository;
    private CheckoutTokenService checkoutTokenService;

    private CheckoutAuthorizationService checkoutAuthorizationService;

    @BeforeEach
    void setUp() {

        checkoutSessionRepository = mock(CheckoutSessionRepository.class);
        checkoutTokenService = mock(CheckoutTokenService.class);

        checkoutAuthorizationService =
                new CheckoutAuthorizationService(
                        checkoutSessionRepository,
                        checkoutTokenService
                );

        when(checkoutTokenService.hashToken(RAW_TOKEN))
                .thenReturn(TOKEN_HASH);
    }

    private Payment givenActiveSession(
            String sessionPaymentId,
            LocalDateTime sessionExpiry,
            LocalDateTime paymentExpiry
    ) {

        Payment payment = mock(Payment.class);

        when(payment.getPaymentId()).thenReturn(sessionPaymentId);
        when(payment.getExpiresAt()).thenReturn(paymentExpiry);

        CheckoutSession session = mock(CheckoutSession.class);

        when(session.getPayment()).thenReturn(payment);
        when(session.getExpiresAt()).thenReturn(sessionExpiry);

        when(checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(TOKEN_HASH))
                .thenReturn(Optional.of(session));

        return payment;
    }

    @Test
    void shouldRejectNullPaymentId() {

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        null,
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectBlankPaymentId() {

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        "   ",
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectMissingAuthorizationHeader() {

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        null
                )
        );
    }

    @Test
    void shouldRejectIncorrectAuthorizationScheme() {

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Basic " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectBlankBearerToken() {

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer    "
                )
        );
    }

    @Test
    void shouldRejectWhenActiveSessionDoesNotExist() {

        when(checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(TOKEN_HASH))
                .thenReturn(Optional.empty());

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                )
        );

        verify(checkoutSessionRepository)
                .findActiveSessionWithPaymentByTokenHash(TOKEN_HASH);
    }

    @Test
    void shouldRejectWhenTokenBelongsToAnotherPayment() {

        LocalDateTime now = LocalDateTime.now();

        givenActiveSession(
                "PAY_OTHER_123",
                now.plusMinutes(10),
                now.plusMinutes(20)
        );

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectExpiredCheckoutSession() {

        LocalDateTime now = LocalDateTime.now();

        givenActiveSession(
                PAYMENT_ID,
                now.minusMinutes(5),
                now.plusMinutes(20)
        );

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectWhenPaymentExpiryIsNull() {

        LocalDateTime now = LocalDateTime.now();

        givenActiveSession(
                PAYMENT_ID,
                now.plusMinutes(10),
                null
        );

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldRejectExpiredPayment() {

        LocalDateTime now = LocalDateTime.now();

        givenActiveSession(
                PAYMENT_ID,
                now.plusMinutes(20),
                now.minusMinutes(5)
        );

        assertThrows(
                CheckoutAccessDeniedException.class,
                () -> checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                )
        );
    }

    @Test
    void shouldReturnPaymentWhenAuthorizationIsValid() {

        LocalDateTime now = LocalDateTime.now();

        Payment expectedPayment = givenActiveSession(
                PAYMENT_ID,
                now.plusMinutes(10),
                now.plusMinutes(20)
        );

        Payment actualPayment =
                checkoutAuthorizationService.authorize(
                        PAYMENT_ID,
                        "Bearer " + RAW_TOKEN
                );

        assertNotNull(actualPayment);
        assertSame(expectedPayment, actualPayment);

        verify(checkoutTokenService).hashToken(RAW_TOKEN);

        verify(checkoutSessionRepository)
                .findActiveSessionWithPaymentByTokenHash(TOKEN_HASH);
    }
}
