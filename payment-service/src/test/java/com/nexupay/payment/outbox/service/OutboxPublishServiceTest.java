
package com.nexupay.payment.outbox.service;

import com.nexupay.payment.outbox.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxPublishServiceTest {

    private OutboxEventRepository outboxEventRepository;
    private OutboxPublishService outboxPublishService;

    @BeforeEach
    void setUp() {

        outboxEventRepository = mock(OutboxEventRepository.class);

        outboxPublishService =
                new OutboxPublishService(outboxEventRepository);
    }

    @Test
    void shouldReturnTrueWhenOutboxEventIsMarkedPublished() {

        Long eventId = 101L;

        when(outboxEventRepository.markPublished(eventId))
                .thenReturn(1);

        boolean result = outboxPublishService.markPublished(eventId);

        assertTrue(result);

        verify(outboxEventRepository).markPublished(eventId);
    }

    @Test
    void shouldReturnFalseWhenOutboxEventIsNotMarkedPublished() {

        Long eventId = 101L;

        when(outboxEventRepository.markPublished(eventId))
                .thenReturn(0);

        boolean result = outboxPublishService.markPublished(eventId);

        assertFalse(result);

        verify(outboxEventRepository).markPublished(eventId);
    }
}
