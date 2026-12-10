package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.common.exception.MerchantAccessDeniedException;
import com.nexupay.payment.common.exception.PaymentNotFoundException;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.dto.response.PaymentStatusResponse;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.security.auth.AuthenticatedMerchant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentStatusServiceImplTest {

    private PaymentRepository paymentRepository;
    private PaymentStatusServiceImpl paymentStatusService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);

        paymentStatusService =
                new PaymentStatusServiceImpl(paymentRepository);
    }

    private Payment createPayment(Long merchantId) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId("ORDER-123");
        request.setCustomerName("Test Customer");
        request.setCustomerEmail("test@example.com");
        request.setCustomerPhone("9876543210");
        request.setAmount(new BigDecimal("499.00"));
        request.setCurrency("INR");

        Payment payment = Payment.create(
                merchantId,
                "PAY_TEST_123",
                request,
                LocalDateTime.of(2026, 12, 10, 14, 0)
        );

        payment.prePersist();

        return payment;
    }

    @Test
    void shouldThrowPaymentNotFoundWhenPaymentDoesNotExist() {

        AuthenticatedMerchant merchant =
                new AuthenticatedMerchant(100L, "MER_PUBLIC_100");

        String paymentId = "PAY_NOT_EXIST";

        when(paymentRepository.findByPaymentId(paymentId))
                .thenReturn(Optional.empty());

        assertThrows(
                PaymentNotFoundException.class,
                () -> paymentStatusService.getPaymentStatus(
                        merchant,
                        paymentId
                )
        );

        verify(paymentRepository).findByPaymentId(paymentId);
    }

    @Test
    void shouldThrowMerchantAccessDeniedWhenPaymentBelongsToAnotherMerchant() {

        AuthenticatedMerchant merchant =
                new AuthenticatedMerchant(100L, "MER_PUBLIC_100");

        Payment payment = createPayment(200L);

        when(paymentRepository.findByPaymentId(payment.getPaymentId()))
                .thenReturn(Optional.of(payment));

        assertThrows(
                MerchantAccessDeniedException.class,
                () -> paymentStatusService.getPaymentStatus(
                        merchant,
                        payment.getPaymentId()
                )
        );

        verify(paymentRepository).findByPaymentId(payment.getPaymentId());
    }

    @Test
    void shouldReturnPaymentStatusForOwningMerchant() {

        AuthenticatedMerchant merchant =
                new AuthenticatedMerchant(100L, "MER_PUBLIC_100");

        Payment payment = createPayment(100L);

        when(paymentRepository.findByPaymentId(payment.getPaymentId()))
                .thenReturn(Optional.of(payment));

        PaymentStatusResponse response =
                paymentStatusService.getPaymentStatus(
                        merchant,
                        payment.getPaymentId()
                );

        assertNotNull(response);

        assertEquals("PAY_TEST_123", response.getPaymentId());
        assertEquals("ORDER-123", response.getMerchantOrderId());
        assertEquals(PaymentStatus.CREATED, response.getStatus());
        assertEquals(new BigDecimal("499.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(payment.getCreatedAt(), response.getCreatedAt());
        assertEquals(payment.getExpiresAt(), response.getExpiresAt());

        verify(paymentRepository).findByPaymentId(payment.getPaymentId());
    }
}