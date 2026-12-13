
package com.nexupay.payment.outbox.service;

import com.nexupay.payment.outbox.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxClaimServiceTest {

    private OutboxEventRepository outboxEventRepository;
    private OutboxClaimService outboxClaimService;

    @BeforeEach
    void setUp() {

        outboxEventRepository = mock(OutboxEventRepository.class);

        outboxClaimService =
                new OutboxClaimService(outboxEventRepository);
    }

    @Test
    void shouldReturnTrueWhenOutboxEventIsSuccessfullyClaimed() {

        Long eventId = 101L;

        when(outboxEventRepository.claimEvent(
                eq(eventId),
                any(LocalDateTime.class)
        )).thenReturn(1);

        boolean result = outboxClaimService.claim(eventId);

        assertTrue(result);

        verify(outboxEventRepository).claimEvent(
                eq(eventId),
                any(LocalDateTime.class)
        );
    }

    @Test
    void shouldReturnFalseWhenOutboxEventCannotBeClaimed() {

        Long eventId = 101L;

        when(outboxEventRepository.claimEvent(
                eq(eventId),
                any(LocalDateTime.class)
        )).thenReturn(0);

        boolean result = outboxClaimService.claim(eventId);

        assertFalse(result);

        verify(outboxEventRepository).claimEvent(
                eq(eventId),
                any(LocalDateTime.class)
        );
    }
}
