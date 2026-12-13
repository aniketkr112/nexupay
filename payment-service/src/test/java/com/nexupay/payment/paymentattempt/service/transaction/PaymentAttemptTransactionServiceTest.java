
package com.nexupay.payment.paymentattempt.service.transaction;

import com.nexupay.payment.bank.dto.BankResponse;
import com.nexupay.payment.bank.enums.BankFailureReason;

import com.nexupay.payment.common.enums.PaymentAttemptStatus;
import com.nexupay.payment.common.enums.PaymentMethod;
import com.nexupay.payment.common.enums.PaymentStatus;

import com.nexupay.payment.common.exception.InvalidPaymentStateException;
import com.nexupay.payment.common.exception.MerchantNotFoundException;
import com.nexupay.payment.common.exception.PaymentAttemptInProgressException;
import com.nexupay.payment.common.exception.PaymentAttemptNotFoundException;
import com.nexupay.payment.common.exception.PaymentExpiredException;
import com.nexupay.payment.common.exception.PaymentNotFoundException;

import com.nexupay.payment.common.util.IdGeneration;

import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;

import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.entity.PaymentWebhook;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.payment.repository.PaymentWebhookRepository;

import com.nexupay.payment.paymentattempt.dto.UpiPaymentAttemptRequest;
import com.nexupay.payment.paymentattempt.entity.PaymentAttempt;
import com.nexupay.payment.paymentattempt.repository.PaymentAttemptRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PaymentAttemptTransactionServiceTest {

    private static final Long MERCHANT_ID = 100L;
    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String ATTEMPT_ID = "ATT_TEST_123";

    private PaymentRepository paymentRepository;
    private PaymentAttemptRepository paymentAttemptRepository;
    private IdGeneration idGeneration;
    private MerchantRepository merchantRepository;
    private PaymentWebhookRepository paymentWebhookRepository;

    private PaymentAttemptTransactionService service;

    @BeforeEach
    void setUp() {

        paymentRepository = mock(PaymentRepository.class);
        paymentAttemptRepository = mock(PaymentAttemptRepository.class);
        idGeneration = mock(IdGeneration.class);
        merchantRepository = mock(MerchantRepository.class);
        paymentWebhookRepository = mock(PaymentWebhookRepository.class);

        service = new PaymentAttemptTransactionService(
                paymentRepository,
                paymentAttemptRepository,
                idGeneration,
                merchantRepository,
                paymentWebhookRepository
        );
    }

    private Payment createPayment(LocalDateTime expiryTime) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                MERCHANT_ID,
                PAYMENT_ID,
                request,
                expiryTime
        );
    }

    private UpiPaymentAttemptRequest createRequest() {

        UpiPaymentAttemptRequest request =
                mock(UpiPaymentAttemptRequest.class);

        when(request.getPaymentId()).thenReturn(PAYMENT_ID);

        return request;
    }

    private PaymentAttempt createStoredAttempt(
            String attemptId,
            Payment payment,
            int attemptNumber
    ) {

        PaymentAttempt attempt = new PaymentAttempt(
                attemptId,
                payment,
                attemptNumber,
                PaymentMethod.UPI
        );

        when(paymentAttemptRepository.findByAttemptId(attemptId))
                .thenReturn(Optional.of(attempt));

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        return attempt;
    }

    private void stubMerchantWebhookUrl(String webhookUrl) {

        Merchant merchant = mock(Merchant.class);

        when(merchant.getWebhookUrl()).thenReturn(webhookUrl);

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.of(merchant));
    }

    // =========================================================
    // PREPARE PAYMENT ATTEMPT
    // =========================================================

    @Test
    void shouldPreparePaymentAttemptWithNextAttemptNumber() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        UpiPaymentAttemptRequest request = createRequest();

        PaymentAttempt savedAttempt = new PaymentAttempt(
                ATTEMPT_ID,
                payment,
                3,
                PaymentMethod.UPI
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(paymentAttemptRepository.existsByPaymentAndStatus(
                payment,
                PaymentAttemptStatus.CREATED
        )).thenReturn(false);

        when(paymentAttemptRepository.findMaxAttemptNumber(payment))
                .thenReturn(Optional.of(2));

        when(idGeneration.generatePaymentAttemptId())
                .thenReturn(ATTEMPT_ID);

        when(paymentAttemptRepository.save(any(PaymentAttempt.class)))
                .thenReturn(savedAttempt);

        PaymentAttempt result =
                service.preparePaymentAttempt(request);

        assertNotNull(result);
        assertEquals(ATTEMPT_ID, result.getAttemptId());
        assertEquals(3, result.getAttemptNumber());
        assertEquals(PaymentAttemptStatus.CREATED, result.getStatus());

        verify(paymentAttemptRepository).save(any(PaymentAttempt.class));
    }

    @Test
    void shouldStartAttemptNumberAtOneWhenNoPreviousAttemptsExist() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(paymentAttemptRepository.existsByPaymentAndStatus(
                payment,
                PaymentAttemptStatus.CREATED
        )).thenReturn(false);

        when(paymentAttemptRepository.findMaxAttemptNumber(payment))
                .thenReturn(Optional.empty());

        when(idGeneration.generatePaymentAttemptId())
                .thenReturn(ATTEMPT_ID);

        PaymentAttempt savedAttempt = new PaymentAttempt(
                ATTEMPT_ID,
                payment,
                1,
                PaymentMethod.UPI
        );

        when(paymentAttemptRepository.save(any(PaymentAttempt.class)))
                .thenReturn(savedAttempt);

        PaymentAttempt result =
                service.preparePaymentAttempt(createRequest());

        assertEquals(1, result.getAttemptNumber());
    }

    @Test
    void shouldThrowPaymentNotFoundWhenPreparingAttempt() {

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> service.preparePaymentAttempt(createRequest())
        );

        verifyNoInteractions(paymentAttemptRepository);
    }

    @Test
    void shouldRejectAttemptWhenPaymentIsNotCreated() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        payment.markSuccessful();

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        assertThrows(
                InvalidPaymentStateException.class,
                () -> service.preparePaymentAttempt(createRequest())
        );

        verifyNoInteractions(paymentAttemptRepository);
    }

    @Test
    void shouldRejectAttemptWhenPaymentIsExpired() {

        Payment payment = createPayment(
                LocalDateTime.now().minusMinutes(5)
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        assertThrows(
                PaymentExpiredException.class,
                () -> service.preparePaymentAttempt(createRequest())
        );

        verifyNoInteractions(paymentAttemptRepository);
    }

    @Test
    void shouldRejectAttemptWhenAnotherAttemptIsInProgress() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(paymentAttemptRepository.existsByPaymentAndStatus(
                payment,
                PaymentAttemptStatus.CREATED
        )).thenReturn(true);

        assertThrows(
                PaymentAttemptInProgressException.class,
                () -> service.preparePaymentAttempt(createRequest())
        );

        verify(paymentAttemptRepository)
                .existsByPaymentAndStatus(
                        payment,
                        PaymentAttemptStatus.CREATED
                );

        verify(paymentAttemptRepository, never())
                .save(any(PaymentAttempt.class));
    }

    // =========================================================
    // FINALIZE PAYMENT ATTEMPT
    // =========================================================

    @Test
    void shouldThrowWhenPaymentAttemptDoesNotExist() {

        when(paymentAttemptRepository.findByAttemptId(ATTEMPT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentAttemptNotFoundException.class,
                () -> service.finalizePaymentAttempt(
                        ATTEMPT_ID,
                        BankResponse.success("BANK_REF_123")
                )
        );

        verifyNoInteractions(paymentRepository);
    }

    @Test
    void shouldThrowWhenOriginalPaymentDoesNotExist() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                new PaymentAttempt(
                        ATTEMPT_ID,
                        payment,
                        1,
                        PaymentMethod.UPI
                );

        when(paymentAttemptRepository.findByAttemptId(ATTEMPT_ID))
                .thenReturn(Optional.of(attempt));

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> service.finalizePaymentAttempt(
                        ATTEMPT_ID,
                        BankResponse.success("BANK_REF_123")
                )
        );
    }

    @Test
    void shouldNotProcessBankResponseWhenPaymentIsAlreadySuccessful() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        payment.markSuccessful();

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        PaymentAttempt result =
                service.finalizePaymentAttempt(
                        ATTEMPT_ID,
                        BankResponse.failed()
                );

        assertSame(attempt, result);

        assertEquals(PaymentAttemptStatus.CREATED, attempt.getStatus());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        verifyNoInteractions(merchantRepository);
        verifyNoInteractions(paymentWebhookRepository);
    }

    @Test
    void shouldMarkAttemptAndPaymentSuccessfulAndCreateWebhook() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        stubMerchantWebhookUrl(
                "https://merchant.example.com/webhook"
        );

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.success("BANK_REF_123")
        );

        assertEquals(PaymentAttemptStatus.SUCCESS, attempt.getStatus());
        assertEquals("BANK_REF_123", attempt.getBankReferenceId());

        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        verify(merchantRepository).findById(MERCHANT_ID);
        verify(paymentWebhookRepository).save(any(PaymentWebhook.class));
    }

    @Test
    void shouldNotCreateWebhookWhenMerchantHasNoWebhookUrl() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        stubMerchantWebhookUrl(null);

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.success("BANK_REF_123")
        );

        assertEquals(PaymentAttemptStatus.SUCCESS, attempt.getStatus());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());

        verify(merchantRepository).findById(MERCHANT_ID);
        verifyNoInteractions(paymentWebhookRepository);
    }

    @Test
    void shouldMarkAttemptFailedWithoutFailingPaymentBeforeMaximumAttempts() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.failed()
        );

        assertEquals(PaymentAttemptStatus.FAILED, attempt.getStatus());

        assertEquals(
                BankFailureReason.INSUFFICIENT_BALANCE,
                attempt.getFailureReason()
        );

        assertEquals(PaymentStatus.CREATED, payment.getStatus());

        verifyNoInteractions(merchantRepository);
        verifyNoInteractions(paymentWebhookRepository);
    }

    @Test
    void shouldFailPaymentAndCreateWebhookOnThirdFailedAttempt() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 3);

        stubMerchantWebhookUrl(
                "https://merchant.example.com/webhook"
        );

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.failed()
        );

        assertEquals(PaymentAttemptStatus.FAILED, attempt.getStatus());
        assertEquals(PaymentStatus.FAILED, payment.getStatus());

        verify(merchantRepository).findById(MERCHANT_ID);
        verify(paymentWebhookRepository).save(any(PaymentWebhook.class));
    }

    @Test
    void shouldMarkAttemptFailedWhenBankReportsTransactionNotFound() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.notFound()
        );

        assertEquals(PaymentAttemptStatus.FAILED, attempt.getStatus());

        assertEquals(
                BankFailureReason.TRANSACTION_NOT_FOUND,
                attempt.getFailureReason()
        );

        assertEquals(PaymentStatus.CREATED, payment.getStatus());
    }

    @Test
    void shouldKeepAttemptCreatedWhenBankResponseIsUnknown() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 2);

        service.finalizePaymentAttempt(
                ATTEMPT_ID,
                BankResponse.unknown()
        );

        assertEquals(PaymentAttemptStatus.CREATED, attempt.getStatus());

        assertEquals(
                BankFailureReason.NETWORK_ERROR,
                attempt.getFailureReason()
        );

        assertNull(attempt.getBankReferenceId());

        assertEquals(PaymentStatus.CREATED, payment.getStatus());

        verifyNoInteractions(merchantRepository);
        verifyNoInteractions(paymentWebhookRepository);
    }

    @Test
    void shouldThrowMerchantNotFoundWhenCreatingWebhook() {

        Payment payment = createPayment(
                LocalDateTime.now().plusHours(1)
        );

        PaymentAttempt attempt =
                createStoredAttempt(ATTEMPT_ID, payment, 1);

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                MerchantNotFoundException.class,
                () -> service.finalizePaymentAttempt(
                        ATTEMPT_ID,
                        BankResponse.success("BANK_REF_123")
                )
        );

        verify(merchantRepository).findById(MERCHANT_ID);
        verifyNoInteractions(paymentWebhookRepository);
    }
}
