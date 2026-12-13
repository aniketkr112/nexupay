
package com.nexupay.payment.refund.service;

import com.nexupay.payment.refund.entity.Refund;
import com.nexupay.payment.refund.enums.RefundStatus;
import com.nexupay.payment.refund.repository.RefundRepository;
import com.nexupay.payment.refund.service.transaction.RefundClaimService;
import com.nexupay.payment.refund.service.transaction.RefundProcessingTransactionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class RefundProcessorImplTest {

    private RefundRepository refundRepository;
    private RefundProcessingTransactionService processingService;
    private RefundClaimService refundClaimService;

    private RefundProcessorImpl refundProcessor;

    @BeforeEach
    void setUp() {

        refundRepository = mock(RefundRepository.class);

        processingService =
                mock(RefundProcessingTransactionService.class);

        refundClaimService = mock(RefundClaimService.class);

        refundProcessor = new RefundProcessorImpl(
                refundRepository,
                processingService,
                refundClaimService
        );
    }

    private Refund createRefund(Long id, String refundId) {

        Refund refund = mock(Refund.class);

        when(refund.getId()).thenReturn(id);
        when(refund.getRefundId()).thenReturn(refundId);

        return refund;
    }

    @Test
    void shouldNotProcessRefundsWhenNoPendingRefundsExist() {

        when(refundRepository.findUnclaimedRefunds(
                eq(RefundStatus.PENDING),
                any(),
                any(Pageable.class)
        )).thenReturn(List.of());

        assertDoesNotThrow(
                () -> refundProcessor.processPendingRefunds()
        );

        verifyNoInteractions(refundClaimService, processingService);
    }

    @Test
    void shouldProcessRefundWhenSuccessfullyClaimed() {

        Refund refund = createRefund(101L, "REFU_TEST_101");

        when(refundRepository.findUnclaimedRefunds(
                eq(RefundStatus.PENDING),
                any(),
                any(Pageable.class)
        )).thenReturn(List.of(refund));

        when(refundClaimService.claimRefund(101L))
                .thenReturn(true);

        refundProcessor.processPendingRefunds();

        verify(refundClaimService).claimRefund(101L);

        verify(processingService).processSingleRefund(refund);
    }

    @Test
    void shouldSkipRefundWhenAlreadyClaimedByAnotherWorker() {

        Refund refund = createRefund(101L, "REFU_TEST_101");

        when(refundRepository.findUnclaimedRefunds(
                eq(RefundStatus.PENDING),
                any(),
                any(Pageable.class)
        )).thenReturn(List.of(refund));

        when(refundClaimService.claimRefund(101L))
                .thenReturn(false);

        refundProcessor.processPendingRefunds();

        verify(refundClaimService).claimRefund(101L);

        verifyNoInteractions(processingService);
    }

    @Test
    void shouldContinueProcessingWhenOneRefundFails() {

        Refund firstRefund = createRefund(101L, "REFU_TEST_101");
        Refund secondRefund = createRefund(102L, "REFU_TEST_102");

        when(refundRepository.findUnclaimedRefunds(
                eq(RefundStatus.PENDING),
                any(),
                any(Pageable.class)
        )).thenReturn(List.of(firstRefund, secondRefund));

        when(refundClaimService.claimRefund(101L))
                .thenReturn(true);

        when(refundClaimService.claimRefund(102L))
                .thenReturn(true);

        doThrow(new RuntimeException("Refund processing failed"))
                .when(processingService)
                .processSingleRefund(firstRefund);

        refundProcessor.processPendingRefunds();

        verify(processingService).processSingleRefund(firstRefund);
        verify(processingService).processSingleRefund(secondRefund);
    }

    @Test
    void shouldContinueProcessingWhenClaimingOneRefundFails() {

        Refund firstRefund = createRefund(101L, "REFU_TEST_101");
        Refund secondRefund = createRefund(102L, "REFU_TEST_102");

        when(refundRepository.findUnclaimedRefunds(
                eq(RefundStatus.PENDING),
                any(),
                any(Pageable.class)
        )).thenReturn(List.of(firstRefund, secondRefund));

        when(refundClaimService.claimRefund(101L))
                .thenThrow(new RuntimeException("Claim operation failed"));

        when(refundClaimService.claimRefund(102L))
                .thenReturn(true);

        refundProcessor.processPendingRefunds();

        verify(refundClaimService).claimRefund(101L);
        verify(refundClaimService).claimRefund(102L);

        verify(processingService, never())
                .processSingleRefund(firstRefund);

        verify(processingService)
                .processSingleRefund(secondRefund);
    }
}
