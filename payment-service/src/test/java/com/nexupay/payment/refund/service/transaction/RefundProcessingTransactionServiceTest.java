
package com.nexupay.payment.refund.service.transaction;

import com.nexupay.payment.bank.dto.BankRefundLookupResponse;
import com.nexupay.payment.bank.dto.BankRefundSubmissionResponse;
import com.nexupay.payment.bank.enums.BankRefundLookupStatus;
import com.nexupay.payment.bank.enums.BankRefundSubmissionStatus;
import com.nexupay.payment.bank.exceptions.BankCommunicationException;
import com.nexupay.payment.bank.service.BankService;

import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;

import com.nexupay.payment.refund.dto.request.CreateRefundRequest;
import com.nexupay.payment.refund.entity.Refund;
import com.nexupay.payment.refund.enums.RefundStatus;
import com.nexupay.payment.refund.repository.RefundRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefundProcessingTransactionServiceTest {

    private static final String REFUND_ID = "REFU_TEST_123";
    private static final String BANK_REFERENCE_ID = "BANK_REF_123";

    private RefundRepository refundRepository;
    private BankService bankService;

    private RefundProcessingTransactionService service;

    @BeforeEach
    void setUp() {

        refundRepository = mock(RefundRepository.class);
        bankService = mock(BankService.class);

        service = new RefundProcessingTransactionService(
                refundRepository,
                bankService
        );
    }

    private Refund createRefund() {

        PaymentRequest paymentRequest = new PaymentRequest();

        paymentRequest.setMerchantOrderId("ORDER-123");
        paymentRequest.setCustomerName("Test Customer");
        paymentRequest.setCustomerEmail("test@example.com");
        paymentRequest.setCustomerPhone("9876543210");
        paymentRequest.setAmount(new BigDecimal("499.00"));
        paymentRequest.setCurrency("INR");

        Payment payment = Payment.create(
                100L,
                "PAY_TEST_123",
                paymentRequest,
                LocalDateTime.now().plusHours(1)
        );

        CreateRefundRequest request =
                mock(CreateRefundRequest.class);

        when(request.getAmount())
                .thenReturn(new BigDecimal("199.00"));

        return Refund.create(
                REFUND_ID,
                "MERCHANT_REF_123",
                payment,
                request
        );
    }

    private Refund createRefundWithPreviousSubmission() {

        Refund refund = createRefund();

        refund.markBankSubmissionAttempted();

        return refund;
    }

    // =========================================================
    // NEW REFUND SUBMISSION
    // =========================================================

    @Test
    void shouldMarkRefundSuccessfulWhenBankSubmissionSucceeds() {

        Refund refund = createRefund();

        refund.startProcessing();

        BankRefundSubmissionResponse response =
                new BankRefundSubmissionResponse(
                        REFUND_ID,
                        BANK_REFERENCE_ID,
                        BankRefundSubmissionStatus.SUCCESS
                );

        when(bankService.submitRefund(any()))
                .thenReturn(response);

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.SUCCESS, refund.getStatus());

        assertEquals(
                BANK_REFERENCE_ID,
                refund.getBankReferenceId()
        );

        assertFalse(refund.isBankSubmissionAttempted());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).submitRefund(any());
        verify(refundRepository).save(refund);
    }

    @Test
    void shouldMarkRefundFailedWhenBankSubmissionFails() {

        Refund refund = createRefund();

        refund.startProcessing();

        BankRefundSubmissionResponse response =
                new BankRefundSubmissionResponse(
                        REFUND_ID,
                        null,
                        BankRefundSubmissionStatus.FAILED
                );

        when(bankService.submitRefund(any()))
                .thenReturn(response);

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.FAILED, refund.getStatus());

        assertNull(refund.getBankReferenceId());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).submitRefund(any());
        verify(refundRepository).save(refund);
    }

    @Test
    void shouldKeepRefundPendingWhenBankSubmissionOutcomeIsUncertain() {

        Refund refund = createRefund();

        refund.startProcessing();

        when(bankService.submitRefund(any()))
                .thenThrow(
                        new BankCommunicationException("Bank timeout")
                );

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.PENDING, refund.getStatus());

        assertTrue(refund.isBankSubmissionAttempted());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).submitRefund(any());
        verify(refundRepository).save(refund);
    }

    // =========================================================
    // REFUND RECOVERY
    // =========================================================

    @Test
    void shouldMarkRefundSuccessfulWhenBankLookupReturnsSuccess() {

        Refund refund = createRefundWithPreviousSubmission();

        refund.startProcessing();

        BankRefundLookupResponse response =
                new BankRefundLookupResponse(
                        REFUND_ID,
                        BANK_REFERENCE_ID,
                        BankRefundLookupStatus.SUCCESS
                );

        when(bankService.lookupRefund(REFUND_ID))
                .thenReturn(response);

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.SUCCESS, refund.getStatus());

        assertEquals(
                BANK_REFERENCE_ID,
                refund.getBankReferenceId()
        );

        assertTrue(refund.isBankSubmissionAttempted());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).lookupRefund(REFUND_ID);
        verify(refundRepository).save(refund);

        verify(bankService, never()).submitRefund(any());
    }

    @Test
    void shouldMarkRefundFailedWhenBankLookupReturnsFailed() {

        Refund refund = createRefundWithPreviousSubmission();

        refund.startProcessing();

        BankRefundLookupResponse response =
                new BankRefundLookupResponse(
                        REFUND_ID,
                        null,
                        BankRefundLookupStatus.FAILED
                );

        when(bankService.lookupRefund(REFUND_ID))
                .thenReturn(response);

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.FAILED, refund.getStatus());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).lookupRefund(REFUND_ID);
        verify(refundRepository).save(refund);

        verify(bankService, never()).submitRefund(any());
    }

    @Test
    void shouldResubmitRefundWhenBankLookupReturnsNotFound() {

        Refund refund = createRefundWithPreviousSubmission();

        refund.startProcessing();

        BankRefundLookupResponse lookupResponse =
                new BankRefundLookupResponse(
                        REFUND_ID,
                        null,
                        BankRefundLookupStatus.NOT_FOUND
                );

        BankRefundSubmissionResponse submissionResponse =
                new BankRefundSubmissionResponse(
                        REFUND_ID,
                        BANK_REFERENCE_ID,
                        BankRefundSubmissionStatus.SUCCESS
                );

        when(bankService.lookupRefund(REFUND_ID))
                .thenReturn(lookupResponse);

        when(bankService.submitRefund(any()))
                .thenReturn(submissionResponse);

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.SUCCESS, refund.getStatus());

        assertEquals(
                BANK_REFERENCE_ID,
                refund.getBankReferenceId()
        );

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).lookupRefund(REFUND_ID);
        verify(bankService).submitRefund(any());

        verify(refundRepository, times(2)).save(refund);
    }

    @Test
    void shouldKeepRefundPendingWhenBankRecoveryLookupFails() {

        Refund refund = createRefundWithPreviousSubmission();

        refund.startProcessing();

        when(bankService.lookupRefund(REFUND_ID))
                .thenThrow(
                        new BankCommunicationException("Bank lookup timeout")
                );

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.PENDING, refund.getStatus());

        assertTrue(refund.isBankSubmissionAttempted());

        assertNotNull(refund.getProcessingStartedAt());

        verify(bankService).lookupRefund(REFUND_ID);

        verifyNoInteractions(refundRepository);

        verify(bankService, never()).submitRefund(any());
    }

    @Test
    void shouldKeepRefundPendingWhenResubmissionOutcomeIsUncertain() {

        Refund refund = createRefundWithPreviousSubmission();

        refund.startProcessing();

        BankRefundLookupResponse lookupResponse =
                new BankRefundLookupResponse(
                        REFUND_ID,
                        null,
                        BankRefundLookupStatus.NOT_FOUND
                );

        when(bankService.lookupRefund(REFUND_ID))
                .thenReturn(lookupResponse);

        when(bankService.submitRefund(any()))
                .thenThrow(
                        new BankCommunicationException("Bank timeout")
                );

        service.processSingleRefund(refund);

        assertEquals(RefundStatus.PENDING, refund.getStatus());

        assertTrue(refund.isBankSubmissionAttempted());

        assertNull(refund.getProcessingStartedAt());

        verify(bankService).lookupRefund(REFUND_ID);
        verify(bankService).submitRefund(any());

        verify(refundRepository, times(2)).save(refund);
    }
}
