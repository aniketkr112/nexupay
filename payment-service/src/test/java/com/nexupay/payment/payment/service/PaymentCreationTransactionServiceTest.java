
package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.common.exception.PaymentRequestConflictException;
import com.nexupay.payment.common.util.IdGeneration;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.dto.response.PaymentResponse;
import com.nexupay.payment.payment.entity.CheckoutSession;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.CheckoutSessionRepository;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.security.auth.AuthenticatedMerchant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentCreationTransactionServiceTest {

    private static final Long MERCHANT_ID = 100L;
    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String RAW_TOKEN = "checkout-token-123";
    private static final String TOKEN_HASH = "a".repeat(64);

    private PaymentRepository paymentRepository;
    private IdGeneration idGeneration;
    private CheckoutTokenService checkoutTokenService;
    private CheckoutSessionRepository checkoutSessionRepository;

    private PaymentCreationTransactionService paymentCreationService;

    @BeforeEach
    void setUp() {

        paymentRepository = mock(PaymentRepository.class);
        idGeneration = mock(IdGeneration.class);
        checkoutTokenService = mock(CheckoutTokenService.class);
        checkoutSessionRepository = mock(CheckoutSessionRepository.class);

        paymentCreationService = new PaymentCreationTransactionService(
                paymentRepository,
                idGeneration,
                checkoutTokenService,
                checkoutSessionRepository
        );
    }

    private AuthenticatedMerchant createMerchant() {

        return new AuthenticatedMerchant(
                MERCHANT_ID,
                "MER_PUBLIC_100"
        );
    }

    private PaymentRequest createRequest(BigDecimal amount) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setCustomerName("Test Customer");
        request.setCustomerEmail("test@example.com");
        request.setCustomerPhone("9876543210");
        request.setAmount(amount);
        request.setCurrency("INR");

        return request;
    }

    private Payment createPayment(
            String paymentId,
            PaymentRequest request,
            LocalDateTime expiresAt
    ) {

        return Payment.create(
                MERCHANT_ID,
                paymentId,
                request,
                expiresAt
        );
    }

    private void stubCheckoutTokenGeneration() {

        when(checkoutTokenService.generateToken())
                .thenReturn(RAW_TOKEN);

        when(checkoutTokenService.hashToken(RAW_TOKEN))
                .thenReturn(TOKEN_HASH);
    }

    private void stubExistingPayment(Payment payment) {

        when(paymentRepository.findByMerchantIdAndMerchantOrderId(
                MERCHANT_ID,
                payment.getMerchantOrderId()
        )).thenReturn(Optional.of(payment));

        when(paymentRepository.findByPaymentIdForUpdate(
                payment.getPaymentId()
        )).thenReturn(Optional.of(payment));
    }

    @Test
    void shouldCreateNewPaymentAndCheckoutSession() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest request = createRequest(
                new BigDecimal("499.00")
        );

        LocalDateTime expiry = LocalDateTime.now().plusHours(1);

        Payment savedPayment = createPayment(
                PAYMENT_ID,
                request,
                expiry
        );

        when(paymentRepository.findByMerchantIdAndMerchantOrderId(
                MERCHANT_ID,
                "ORDER-123"
        )).thenReturn(Optional.empty());

        when(idGeneration.generatePaymentId())
                .thenReturn(PAYMENT_ID);

        when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenReturn(savedPayment);

        stubCheckoutTokenGeneration();

        PaymentResponse response = paymentCreationService.createPayment(
                merchant,
                request
        );

        assertNotNull(response);

        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals("ORDER-123", response.getMerchantOrderId());
        assertEquals(new BigDecimal("499.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(PaymentStatus.CREATED, response.getStatus());

        assertEquals(RAW_TOKEN, response.getCheckoutToken());
        assertEquals("Checkout session created.", response.getCheckoutMessage());

        verify(paymentRepository).saveAndFlush(any(Payment.class));

        verify(checkoutSessionRepository)
                .revokeActiveSessionsByPaymentId(PAYMENT_ID);

        verify(checkoutSessionRepository)
                .save(any(CheckoutSession.class));
    }

    @Test
    void shouldReturnExistingPaymentForIdenticalRequest() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest request = createRequest(
                new BigDecimal("499.00")
        );

        Payment existingPayment = createPayment(
                PAYMENT_ID,
                request,
                LocalDateTime.now().plusHours(1)
        );

        stubExistingPayment(existingPayment);
        stubCheckoutTokenGeneration();

        PaymentResponse response = paymentCreationService.createPayment(
                merchant,
                request
        );

        assertNotNull(response);

        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals("ORDER-123", response.getMerchantOrderId());
        assertEquals(new BigDecimal("499.00"), response.getAmount());

        assertEquals(RAW_TOKEN, response.getCheckoutToken());
        assertEquals("Checkout session created.", response.getCheckoutMessage());

        verify(paymentRepository).findByPaymentIdForUpdate(PAYMENT_ID);

        verify(paymentRepository, never())
                .saveAndFlush(any(Payment.class));

        verify(checkoutSessionRepository).save(any(CheckoutSession.class));
    }

    @Test
    void shouldThrowConflictWhenSameMerchantOrderIdHasDifferentAmount() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest originalRequest = createRequest(
                new BigDecimal("499.00")
        );

        Payment existingPayment = createPayment(
                PAYMENT_ID,
                originalRequest,
                LocalDateTime.now().plusHours(1)
        );

        PaymentRequest newRequest = createRequest(
                new BigDecimal("250.00")
        );

        stubExistingPayment(existingPayment);

        assertThrows(
                PaymentRequestConflictException.class,
                () -> paymentCreationService.createPayment(
                        merchant,
                        newRequest
                )
        );

        verify(paymentRepository).findByPaymentIdForUpdate(PAYMENT_ID);

        verify(paymentRepository, never())
                .saveAndFlush(any(Payment.class));
    }

    @Test
    void shouldReturnCompletedMessageForSuccessfulPayment() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest request = createRequest(
                new BigDecimal("499.00")
        );

        Payment existingPayment = createPayment(
                PAYMENT_ID,
                request,
                LocalDateTime.now().plusHours(1)
        );

        existingPayment.markSuccessful();

        stubExistingPayment(existingPayment);

        PaymentResponse response = paymentCreationService.createPayment(
                merchant,
                request
        );

        assertEquals(PaymentStatus.SUCCESS, response.getStatus());

        assertEquals(
                "Payment has already been completed.",
                response.getCheckoutMessage()
        );

        assertNull(response.getCheckoutToken());

        verifyNoInteractions(checkoutTokenService);
        verifyNoInteractions(checkoutSessionRepository);
    }

    @Test
    void shouldReturnNonAttemptableMessageForFailedPayment() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest request = createRequest(
                new BigDecimal("499.00")
        );

        Payment existingPayment = createPayment(
                PAYMENT_ID,
                request,
                LocalDateTime.now().plusHours(1)
        );

        existingPayment.markFailed();

        stubExistingPayment(existingPayment);

        PaymentResponse response = paymentCreationService.createPayment(
                merchant,
                request
        );

        assertEquals(PaymentStatus.FAILED, response.getStatus());

        assertEquals(
                "Payment cannot be attempted.",
                response.getCheckoutMessage()
        );

        assertNull(response.getCheckoutToken());

        verifyNoInteractions(checkoutTokenService);
        verifyNoInteractions(checkoutSessionRepository);
    }

    @Test
    void shouldReturnExpiredMessageWithoutCreatingCheckoutSession() {

        AuthenticatedMerchant merchant = createMerchant();

        PaymentRequest request = createRequest(
                new BigDecimal("499.00")
        );

        Payment existingPayment = createPayment(
                PAYMENT_ID,
                request,
                LocalDateTime.now().minusMinutes(5)
        );

        stubExistingPayment(existingPayment);

        PaymentResponse response = paymentCreationService.createPayment(
                merchant,
                request
        );

        assertEquals(PaymentStatus.CREATED, response.getStatus());

        assertEquals(
                "Payment has expired.",
                response.getCheckoutMessage()
        );

        assertNull(response.getCheckoutToken());

        verifyNoInteractions(checkoutTokenService);
        verifyNoInteractions(checkoutSessionRepository);
    }
}
