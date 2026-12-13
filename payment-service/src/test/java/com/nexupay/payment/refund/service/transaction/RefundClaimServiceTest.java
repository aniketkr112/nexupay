
package com.nexupay.payment.refund.service.transaction;

import com.nexupay.payment.refund.enums.RefundStatus;
import com.nexupay.payment.refund.repository.RefundRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RefundClaimServiceTest {

    private RefundRepository refundRepository;
    private RefundClaimService refundClaimService;

    @BeforeEach
    void setUp() {

        refundRepository = mock(RefundRepository.class);

        refundClaimService =
                new RefundClaimService(refundRepository);
    }

    @Test
    void shouldReturnTrueWhenRefundIsSuccessfullyClaimed() {

        Long refundId = 101L;

        when(refundRepository.claimRefund(
                eq(refundId),
                eq(RefundStatus.PENDING),
                any(LocalDateTime.class)
        )).thenReturn(1);

        boolean result = refundClaimService.claimRefund(refundId);

        assertTrue(result);

        verify(refundRepository).claimRefund(
                eq(refundId),
                eq(RefundStatus.PENDING),
                any(LocalDateTime.class)
        );
    }

    @Test
    void shouldReturnFalseWhenRefundCannotBeClaimed() {

        Long refundId = 101L;

        when(refundRepository.claimRefund(
                eq(refundId),
                eq(RefundStatus.PENDING),
                any(LocalDateTime.class)
        )).thenReturn(0);

        boolean result = refundClaimService.claimRefund(refundId);

        assertFalse(result);

        verify(refundRepository).claimRefund(
                eq(refundId),
                eq(RefundStatus.PENDING),
                any(LocalDateTime.class)
        );
    }
}
