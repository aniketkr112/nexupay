package com.nexupay.payment.common.util;

import com.nexupay.payment.bank.enums.BankFailureReason;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentMessagesTest {

    @Test
    void shouldReturnPaymentSuccessMessage() {

        String result = PaymentMessages.success();

        assertEquals(
                "Payment completed successfully.",
                result
        );
    }

    @Test
    void shouldReturnInsufficientBalanceMessage() {

        String result = PaymentMessages.failed(
                BankFailureReason.INSUFFICIENT_BALANCE
        );

        assertEquals("Insufficient balance.", result);
    }

    @Test
    void shouldReturnInvalidUpiMessage() {

        String result = PaymentMessages.failed(
                BankFailureReason.INVALID_UPI
        );

        assertEquals("Invalid UPI ID.", result);
    }

    @Test
    void shouldReturnLimitExceededMessage() {

        String result = PaymentMessages.failed(
                BankFailureReason.LIMIT_EXCEEDED
        );

        assertEquals("Transaction limit exceeded.", result);
    }

    @Test
    void shouldReturnNetworkErrorMessage() {

        String result = PaymentMessages.failed(
                BankFailureReason.NETWORK_ERROR
        );

        assertEquals(
                "Bank network error. Please try again.",
                result
        );
    }

    @Test
    void shouldReturnPaymentFailedMessageWhenBankServerIsDown() {

        String result = PaymentMessages.failed(
                BankFailureReason.BANK_SERVER_DOWN
        );

        assertEquals("Payment failed.", result);
    }

    @Test
    void shouldReturnPaymentFailedMessageForUnknownError() {

        String result = PaymentMessages.failed(
                BankFailureReason.UNKNOWN_ERROR
        );

        assertEquals("Payment failed.", result);
    }

    @Test
    void shouldReturnPaymentFailedMessageWhenTransactionIsNotFound() {

        String result = PaymentMessages.failed(
                BankFailureReason.TRANSACTION_NOT_FOUND
        );

        assertEquals("Payment failed.", result);
    }

    @Test
    void shouldReturnPendingVerificationMessage() {

        String result = PaymentMessages.unknown();

        assertEquals(
                "Payment status is pending verification.",
                result
        );
    }
}