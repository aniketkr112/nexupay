
package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.util.IdGeneration;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.dto.response.PaymentResponse;
import com.nexupay.payment.payment.repository.CheckoutSessionRepository;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.security.auth.AuthenticatedMerchant;

import org.hibernate.exception.ConstraintViolationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {

    private PaymentRepository paymentRepository;
    private IdGeneration idGeneration;
    private CheckoutTokenService checkoutTokenService;
    private CheckoutSessionRepository checkoutSessionRepository;
    private PaymentCreationTransactionService paymentCreationTransactionService;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {

        paymentRepository = mock(PaymentRepository.class);
        idGeneration = mock(IdGeneration.class);
        checkoutTokenService = mock(CheckoutTokenService.class);
        checkoutSessionRepository = mock(CheckoutSessionRepository.class);

        paymentCreationTransactionService =
                mock(PaymentCreationTransactionService.class);

        paymentService = new PaymentService(
                paymentRepository,
                idGeneration,
                checkoutTokenService,
                checkoutSessionRepository,
                paymentCreationTransactionService
        );
    }

    private AuthenticatedMerchant createMerchant() {
        return new AuthenticatedMerchant(100L, "MER_PUBLIC_100");
    }

    private PaymentRequest createRequest() {
        return new PaymentRequest();
    }

    @Test
    void shouldReturnPaymentResponseWhenCreationSucceeds() {

        AuthenticatedMerchant merchant = createMerchant();
        PaymentRequest request = createRequest();

        PaymentResponse expectedResponse = mock(PaymentResponse.class);

        when(paymentCreationTransactionService.createPayment(
                merchant,
                request
        )).thenReturn(expectedResponse);

        PaymentResponse actualResponse =
                paymentService.createPayment(merchant, request);

        assertSame(expectedResponse, actualResponse);

        verify(paymentCreationTransactionService)
                .createPayment(merchant, request);
    }

    @Test
    void shouldRetryPaymentCreationWhenMerchantOrderConstraintIsViolated() {

        AuthenticatedMerchant merchant = createMerchant();
        PaymentRequest request = createRequest();

        PaymentResponse expectedResponse = mock(PaymentResponse.class);

        SQLException sqlException =
                new SQLException("Duplicate key", "23505");

        ConstraintViolationException constraintException =
                new ConstraintViolationException(
                        "Duplicate merchant order",
                        sqlException,
                        "uk_payment_merchant_order"
                );

        // Simulate a nested Hibernate constraint exception.
        RuntimeException wrappedException =
                new RuntimeException("Persistence failure", constraintException);

        DataIntegrityViolationException databaseException =
                new DataIntegrityViolationException(
                        "Payment already exists",
                        wrappedException
                );

        when(paymentCreationTransactionService.createPayment(
                merchant,
                request
        ))
                .thenThrow(databaseException)
                .thenReturn(expectedResponse);

        PaymentResponse actualResponse =
                paymentService.createPayment(merchant, request);

        assertSame(expectedResponse, actualResponse);

        verify(paymentCreationTransactionService, times(2))
                .createPayment(merchant, request);
    }

    @Test
    void shouldNotRetryWhenDifferentDatabaseConstraintIsViolated() {

        AuthenticatedMerchant merchant = createMerchant();
        PaymentRequest request = createRequest();

        SQLException sqlException =
                new SQLException("Duplicate key", "23505");

        ConstraintViolationException constraintException =
                new ConstraintViolationException(
                        "Different constraint violated",
                        sqlException,
                        "uk_payment_another_constraint"
                );

        DataIntegrityViolationException databaseException =
                new DataIntegrityViolationException(
                        "Database constraint violation",
                        constraintException
                );

        when(paymentCreationTransactionService.createPayment(
                merchant,
                request
        )).thenThrow(databaseException);

        DataIntegrityViolationException thrownException = assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentService.createPayment(merchant, request)
        );

        assertSame(databaseException, thrownException);

        verify(paymentCreationTransactionService)
                .createPayment(merchant, request);

        verifyNoMoreInteractions(paymentCreationTransactionService);
    }

    @Test
    void shouldRethrowDatabaseExceptionWhenNoHibernateConstraintExists() {

        AuthenticatedMerchant merchant = createMerchant();
        PaymentRequest request = createRequest();

        DataIntegrityViolationException databaseException =
                new DataIntegrityViolationException(
                        "Unexpected database integrity violation"
                );

        when(paymentCreationTransactionService.createPayment(
                merchant,
                request
        )).thenThrow(databaseException);

        DataIntegrityViolationException thrownException = assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentService.createPayment(merchant, request)
        );

        assertSame(databaseException, thrownException);

        verify(paymentCreationTransactionService)
                .createPayment(merchant, request);

        verifyNoMoreInteractions(paymentCreationTransactionService);
    }
}
