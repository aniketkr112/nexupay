
package com.nexupay.payment.payment.service;

import com.nexupay.payment.common.enums.CheckoutStatus;
import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.common.exception.MerchantNotFoundException;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.payment.dto.response.CheckoutResponse;
import com.nexupay.payment.payment.entity.Payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CheckoutServiceImplTest {

    private static final String PAYMENT_ID = "PAY_TEST_123";
    private static final String AUTHORIZATION_HEADER = "Bearer test-token";
    private static final Long MERCHANT_ID = 100L;

    private CheckoutAuthorizationService checkoutAuthorizationService;
    private MerchantRepository merchantRepository;
    private CheckoutServiceImpl checkoutService;

    @BeforeEach
    void setUp() {

        checkoutAuthorizationService =
                mock(CheckoutAuthorizationService.class);

        merchantRepository = mock(MerchantRepository.class);

        checkoutService = new CheckoutServiceImpl(
                checkoutAuthorizationService,
                merchantRepository
        );
    }

    private Payment givenAuthorizedPayment(
            PaymentStatus status,
            LocalDateTime expiresAt
    ) {

        Payment payment = mock(Payment.class);

        when(payment.getPaymentId()).thenReturn(PAYMENT_ID);
        when(payment.getMerchantId()).thenReturn(MERCHANT_ID);
        when(payment.getStatus()).thenReturn(status);
        when(payment.getExpiresAt()).thenReturn(expiresAt);
        when(payment.getAmount()).thenReturn(new BigDecimal("499.00"));
        when(payment.getCurrency()).thenReturn("INR");
        when(payment.getCustomerName()).thenReturn("Test Customer");

        when(checkoutAuthorizationService.authorize(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        )).thenReturn(payment);

        return payment;
    }

    private void givenMerchantExists() {

        Merchant merchant = mock(Merchant.class);

        when(merchant.getBusinessName())
                .thenReturn("Test Merchant");

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.of(merchant));
    }

    @Test
    void shouldReturnPayableCheckoutForCreatedPayment() {

        givenAuthorizedPayment(
                PaymentStatus.CREATED,
                LocalDateTime.now().plusMinutes(15)
        );

        givenMerchantExists();

        CheckoutResponse response = checkoutService.getCheckout(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        );

        assertNotNull(response);

        assertEquals(PAYMENT_ID, response.getPaymentId());
        assertEquals(CheckoutStatus.PAYABLE, response.getCheckoutStatus());
        assertEquals("Test Merchant", response.getMerchantName());
        assertEquals(new BigDecimal("499.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals("Test Customer", response.getCustomerName());

        assertEquals(
                CheckoutStatus.PAYABLE.getMessage(),
                response.getMessage()
        );

        verify(checkoutAuthorizationService).authorize(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        );

        verify(merchantRepository).findById(MERCHANT_ID);
    }

    @Test
    void shouldReturnCompletedCheckoutForSuccessfulPayment() {

        givenAuthorizedPayment(
                PaymentStatus.SUCCESS,
                LocalDateTime.now().minusMinutes(5)
        );

        givenMerchantExists();

        CheckoutResponse response = checkoutService.getCheckout(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        );

        assertEquals(
                CheckoutStatus.COMPLETED,
                response.getCheckoutStatus()
        );

        assertEquals(
                CheckoutStatus.COMPLETED.getMessage(),
                response.getMessage()
        );
    }

    @Test
    void shouldReturnExpiredCheckoutForExpiredPayment() {

        givenAuthorizedPayment(
                PaymentStatus.CREATED,
                LocalDateTime.now().minusMinutes(5)
        );

        givenMerchantExists();

        CheckoutResponse response = checkoutService.getCheckout(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        );

        assertEquals(
                CheckoutStatus.EXPIRED,
                response.getCheckoutStatus()
        );

        assertEquals(
                CheckoutStatus.EXPIRED.getMessage(),
                response.getMessage()
        );
    }

    @Test
    void shouldReturnFailedCheckoutForFailedPayment() {

        givenAuthorizedPayment(
                PaymentStatus.FAILED,
                LocalDateTime.now().plusMinutes(15)
        );

        givenMerchantExists();

        CheckoutResponse response = checkoutService.getCheckout(
                PAYMENT_ID,
                AUTHORIZATION_HEADER
        );

        assertEquals(
                CheckoutStatus.FAILED,
                response.getCheckoutStatus()
        );

        assertEquals(
                CheckoutStatus.FAILED.getMessage(),
                response.getMessage()
        );
    }

    @Test
    void shouldThrowMerchantNotFoundWhenMerchantDoesNotExist() {

        givenAuthorizedPayment(
                PaymentStatus.CREATED,
                LocalDateTime.now().plusMinutes(15)
        );

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                MerchantNotFoundException.class,
                () -> checkoutService.getCheckout(
                        PAYMENT_ID,
                        AUTHORIZATION_HEADER
                )
        );

        verify(merchantRepository).findById(MERCHANT_ID);
    }
}
