
package com.nexupay.payment.paymentattempt.service;

import com.nexupay.payment.bank.dto.BankResponse;
import com.nexupay.payment.bank.service.BankService;
import com.nexupay.payment.common.enums.PaymentAttemptStatus;
import com.nexupay.payment.paymentattempt.entity.PaymentAttempt;
import com.nexupay.payment.paymentattempt.repository.PaymentAttemptRepository;
import com.nexupay.payment.paymentattempt.service.transaction.PaymentAttemptTransactionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentRecoveryServiceTest {

    private PaymentAttemptRepository paymentAttemptRepository;
    private BankService bankService;
    private PaymentAttemptTransactionService transactionService;

    private PaymentRecoveryService paymentRecoveryService;

    @BeforeEach
    void setUp() {

        paymentAttemptRepository = mock(PaymentAttemptRepository.class);
        bankService = mock(BankService.class);

        transactionService =
                mock(PaymentAttemptTransactionService.class);

        paymentRecoveryService = new PaymentRecoveryService(
                paymentAttemptRepository,
                bankService,
                transactionService
        );
    }

    private PaymentAttempt createAttempt(String attemptId) {

        PaymentAttempt attempt = mock(PaymentAttempt.class);

        when(attempt.getAttemptId()).thenReturn(attemptId);

        return attempt;
    }

    private void stubRecoverableAttempts(List<PaymentAttempt> attempts) {

        Pageable expectedPageable = PageRequest.of(
                0,
                100,
                Sort.by("createdAt").ascending()
        );

        when(paymentAttemptRepository.findByStatusAndCreatedAtBefore(
                eq(PaymentAttemptStatus.CREATED),
                any(LocalDateTime.class),
                eq(expectedPageable)
        )).thenReturn(attempts);
    }

    @Test
    void shouldNotProcessAnythingWhenNoRecoverableAttemptsExist() {

        stubRecoverableAttempts(List.of());

        assertDoesNotThrow(
                () -> paymentRecoveryService.recoverPayments()
        );

        verifyNoInteractions(bankService, transactionService);
    }

    @Test
    void shouldRecoverAllAvailablePaymentAttempts() {

        PaymentAttempt firstAttempt = createAttempt("ATT_TEST_1");
        PaymentAttempt secondAttempt = createAttempt("ATT_TEST_2");

        stubRecoverableAttempts(
                List.of(firstAttempt, secondAttempt)
        );

        BankResponse firstResponse =
                BankResponse.success("BANK_REF_1");

        BankResponse secondResponse =
                BankResponse.unknown();

        when(bankService.checkPaymentStatus("ATT_TEST_1"))
                .thenReturn(firstResponse);

        when(bankService.checkPaymentStatus("ATT_TEST_2"))
                .thenReturn(secondResponse);

        paymentRecoveryService.recoverPayments();

        verify(bankService).checkPaymentStatus("ATT_TEST_1");
        verify(bankService).checkPaymentStatus("ATT_TEST_2");

        verify(transactionService).finalizePaymentAttempt(
                "ATT_TEST_1",
                firstResponse
        );

        verify(transactionService).finalizePaymentAttempt(
                "ATT_TEST_2",
                secondResponse
        );
    }

    @Test
    void shouldContinueRecoveringOtherAttemptsWhenBankLookupFails() {

        PaymentAttempt firstAttempt = createAttempt("ATT_TEST_1");
        PaymentAttempt secondAttempt = createAttempt("ATT_TEST_2");

        stubRecoverableAttempts(
                List.of(firstAttempt, secondAttempt)
        );

        BankResponse secondResponse =
                BankResponse.success("BANK_REF_2");

        when(bankService.checkPaymentStatus("ATT_TEST_1"))
                .thenThrow(new RuntimeException("Bank unavailable"));

        when(bankService.checkPaymentStatus("ATT_TEST_2"))
                .thenReturn(secondResponse);

        paymentRecoveryService.recoverPayments();

        verify(bankService).checkPaymentStatus("ATT_TEST_1");
        verify(bankService).checkPaymentStatus("ATT_TEST_2");

        verify(transactionService, never()).finalizePaymentAttempt(
                eq("ATT_TEST_1"),
                any(BankResponse.class)
        );

        verify(transactionService).finalizePaymentAttempt(
                "ATT_TEST_2",
                secondResponse
        );
    }

    @Test
    void shouldContinueRecoveringWhenFinalizationFailsForOneAttempt() {

        PaymentAttempt firstAttempt = createAttempt("ATT_TEST_1");
        PaymentAttempt secondAttempt = createAttempt("ATT_TEST_2");

        stubRecoverableAttempts(
                List.of(firstAttempt, secondAttempt)
        );

        BankResponse firstResponse =
                BankResponse.success("BANK_REF_1");

        BankResponse secondResponse =
                BankResponse.success("BANK_REF_2");

        when(bankService.checkPaymentStatus("ATT_TEST_1"))
                .thenReturn(firstResponse);

        when(bankService.checkPaymentStatus("ATT_TEST_2"))
                .thenReturn(secondResponse);

        when(transactionService.finalizePaymentAttempt(
                "ATT_TEST_1",
                firstResponse
        )).thenThrow(new RuntimeException("Finalization failed"));

        paymentRecoveryService.recoverPayments();

        verify(transactionService).finalizePaymentAttempt(
                "ATT_TEST_1",
                firstResponse
        );

        verify(transactionService).finalizePaymentAttempt(
                "ATT_TEST_2",
                secondResponse
        );
    }
}
