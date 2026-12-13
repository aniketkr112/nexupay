
package com.nexupay.payment.refund.service;

import com.nexupay.payment.common.util.IdGeneration;
import com.nexupay.payment.common.exception.MerchantAccessDeniedException;
import com.nexupay.payment.common.exception.PaymentNotFoundException;

import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.PaymentRepository;

import com.nexupay.payment.refund.dto.request.CreateRefundRequest;
import com.nexupay.payment.refund.dto.response.CreateRefundResponse;
import com.nexupay.payment.refund.entity.Refund;
import com.nexupay.payment.refund.enums.RefundStatus;
import com.nexupay.payment.refund.exceptions.LargeAmountRefundException;
import com.nexupay.payment.refund.exceptions.PaymentNotEligibleForRefundException;
import com.nexupay.payment.refund.exceptions.RefundRequestConflictException;
import com.nexupay.payment.refund.repository.RefundRepository;

import com.nexupay.payment.security.auth.AuthenticatedMerchant;
import org.springframework.dao.DataIntegrityViolationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefundServiceImplTest {

    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String MERCHANT_REFUND_ID = "MERCHANT_REF_123";

    private PaymentRepository paymentRepository;
    private RefundRepository refundRepository;
    private IdGeneration idGeneration;

    private RefundServiceImpl refundService;

    @BeforeEach
    void setUp() {

        paymentRepository = mock(PaymentRepository.class);
        refundRepository = mock(RefundRepository.class);
        idGeneration = mock(IdGeneration.class);

        refundService = new RefundServiceImpl(
                paymentRepository,
                refundRepository,
                idGeneration
        );
    }

    private AuthenticatedMerchant createMerchant(Long merchantId) {
        return new AuthenticatedMerchant(
                merchantId,
                "MER_PUBLIC_" + merchantId
        );
    }

    private Payment createPayment(Long merchantId) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        return Payment.create(
                merchantId,
                PAYMENT_ID,
                request,
                LocalDateTime.now().plusHours(1)
        );
    }

    private Payment createSuccessfulPayment(Long merchantId) {

        Payment payment = createPayment(merchantId);

        payment.markSuccessful();

        return payment;
    }

    private CreateRefundRequest createRefundRequest(
            String paymentId,
            String merchantRefundId,
            BigDecimal amount
    ) {

        CreateRefundRequest request = mock(CreateRefundRequest.class);

        when(request.getPaymentId()).thenReturn(paymentId);

        when(request.getMerchantRefundId())
                .thenReturn(merchantRefundId);

        when(request.getAmount()).thenReturn(amount);

        return request;
    }

    @Test
    void shouldCreateRefundWhenRequestIsValid() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        )).thenReturn(Optional.empty());

        when(refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                PAYMENT_ID,
                List.of(RefundStatus.PENDING, RefundStatus.SUCCESS)
        )).thenReturn(BigDecimal.ZERO);

        when(idGeneration.generateRefundId())
                .thenReturn("REFU_TEST_123");

        Refund savedRefund = Refund.create(
                "REFU_TEST_123",
                MERCHANT_REFUND_ID,
                payment,
                request
        );

        when(refundRepository.save(any(Refund.class)))
                .thenReturn(savedRefund);

        CreateRefundResponse response =
                refundService.createRefund(merchant, request);

        assertNotNull(response);

        assertEquals("REFU_TEST_123", response.getRefundId());
        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals(MERCHANT_REFUND_ID, response.getMerchantRefundId());
        assertEquals(new BigDecimal("199.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(RefundStatus.PENDING, response.getStatus());

        verify(paymentRepository).findByPaymentIdForUpdate(PAYMENT_ID);

        verify(refundRepository).save(any(Refund.class));
    }

    @Test
    void shouldThrowPaymentNotFoundWhenPaymentDoesNotExist() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> refundService.createRefund(merchant, request)
        );

        verify(paymentRepository).findByPaymentIdForUpdate(PAYMENT_ID);
    }

    @Test
    void shouldThrowMerchantAccessDeniedWhenPaymentBelongsToAnotherMerchant() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(200L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        assertThrows(
                MerchantAccessDeniedException.class,
                () -> refundService.createRefund(merchant, request)
        );
    }

    @Test
    void shouldThrowExceptionWhenPaymentIsNotSuccessful() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        assertThrows(
                PaymentNotEligibleForRefundException.class,
                () -> refundService.createRefund(merchant, request)
        );
    }

    @Test
    void shouldReturnExistingRefundForIdenticalRequest() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        Refund existingRefund = Refund.create(
                "REFU_EXISTING_123",
                MERCHANT_REFUND_ID,
                payment,
                request
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        )).thenReturn(Optional.of(existingRefund));

        CreateRefundResponse response =
                refundService.createRefund(merchant, request);

        assertNotNull(response);

        assertEquals("REFU_EXISTING_123", response.getRefundId());
        assertEquals(MERCHANT_REFUND_ID, response.getMerchantRefundId());
        assertEquals(new BigDecimal("199.00"), response.getAmount());
        assertEquals(RefundStatus.PENDING, response.getStatus());
    }

    @Test
    void shouldThrowConflictWhenMerchantRefundIdIsReusedWithDifferentAmount() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest existingRequest = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        Refund existingRefund = Refund.create(
                "REFU_EXISTING_123",
                MERCHANT_REFUND_ID,
                payment,
                existingRequest
        );

        CreateRefundRequest newRequest = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("250.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        )).thenReturn(Optional.of(existingRefund));

        assertThrows(
                RefundRequestConflictException.class,
                () -> refundService.createRefund(merchant, newRequest)
        );
    }

    @Test
    void shouldThrowExceptionWhenRefundExceedsRemainingRefundableAmount() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("100.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        )).thenReturn(Optional.empty());

        when(refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                PAYMENT_ID,
                List.of(RefundStatus.PENDING, RefundStatus.SUCCESS)
        )).thenReturn(new BigDecimal("400.00"));

        assertThrows(
                LargeAmountRefundException.class,
                () -> refundService.createRefund(merchant, request)
        );
    }

    @Test
    void shouldReturnExistingRefundWhenConcurrentRequestCreatesDuplicate() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        Refund existingRefund = Refund.create(
                "REFU_EXISTING_123",
                MERCHANT_REFUND_ID,
                payment,
                request
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        // First lookup: refund does not exist.
        // Second lookup: another request has already created it.
        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        ))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existingRefund));

        when(refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                PAYMENT_ID,
                List.of(RefundStatus.PENDING, RefundStatus.SUCCESS)
        )).thenReturn(BigDecimal.ZERO);

        when(idGeneration.generateRefundId())
                .thenReturn("REFU_NEW_123");

        when(refundRepository.save(any(Refund.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate key"));

        CreateRefundResponse response =
                refundService.createRefund(merchant, request);

        assertNotNull(response);

        assertEquals("REFU_EXISTING_123", response.getRefundId());
        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals(MERCHANT_REFUND_ID, response.getMerchantRefundId());
        assertEquals(new BigDecimal("199.00"), response.getAmount());
        assertEquals(RefundStatus.PENDING, response.getStatus());

        verify(refundRepository, times(2))
                .findByPaymentIdAndMerchantRefundId(
                        PAYMENT_ID,
                        MERCHANT_REFUND_ID
                );

        verify(refundRepository).save(any(Refund.class));
    }

    @Test
    void shouldThrowConflictWhenConcurrentRequestUsesDifferentAmount() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest existingRequest = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        Refund existingRefund = Refund.create(
                "REFU_EXISTING_123",
                MERCHANT_REFUND_ID,
                payment,
                existingRequest
        );

        CreateRefundRequest newRequest = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("250.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        ))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existingRefund));

        when(refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                PAYMENT_ID,
                List.of(RefundStatus.PENDING, RefundStatus.SUCCESS)
        )).thenReturn(BigDecimal.ZERO);

        when(idGeneration.generateRefundId())
                .thenReturn("REFU_NEW_123");

        when(refundRepository.save(any(Refund.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate key"));

        assertThrows(
                RefundRequestConflictException.class,
                () -> refundService.createRefund(merchant, newRequest)
        );

        verify(refundRepository, times(2))
                .findByPaymentIdAndMerchantRefundId(
                        PAYMENT_ID,
                        MERCHANT_REFUND_ID
                );
    }

    @Test
    void shouldRethrowDatabaseExceptionWhenDuplicateRefundIsNotFound() {

        AuthenticatedMerchant merchant = createMerchant(100L);

        Payment payment = createSuccessfulPayment(100L);

        CreateRefundRequest request = createRefundRequest(
                PAYMENT_ID,
                MERCHANT_REFUND_ID,
                new BigDecimal("199.00")
        );

        when(paymentRepository.findByPaymentIdForUpdate(PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        when(refundRepository.findByPaymentIdAndMerchantRefundId(
                PAYMENT_ID,
                MERCHANT_REFUND_ID
        ))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty());

        when(refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                PAYMENT_ID,
                List.of(RefundStatus.PENDING, RefundStatus.SUCCESS)
        )).thenReturn(BigDecimal.ZERO);

        when(idGeneration.generateRefundId())
                .thenReturn("REFU_NEW_123");

        DataIntegrityViolationException databaseException =
                new DataIntegrityViolationException("Database constraint violation");

        when(refundRepository.save(any(Refund.class)))
                .thenThrow(databaseException);

        DataIntegrityViolationException thrownException = assertThrows(
                DataIntegrityViolationException.class,
                () -> refundService.createRefund(merchant, request)
        );

        assertSame(databaseException, thrownException);

        verify(refundRepository, times(2))
                .findByPaymentIdAndMerchantRefundId(
                        PAYMENT_ID,
                        MERCHANT_REFUND_ID
                );
    }
}
