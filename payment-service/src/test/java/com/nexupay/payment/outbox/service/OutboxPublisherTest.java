
package com.nexupay.payment.outbox.service;

import com.nexupay.payment.outbox.entity.OutboxEvent;
import com.nexupay.payment.outbox.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StreamOperations;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPublisherTest {

    private static final String STREAM_KEY =
            "nexupay:credential-events";

    private OutboxEventRepository outboxEventRepository;
    private RedisTemplate<String, String> redisTemplate;
    private StreamOperations<String, String, String> streamOperations;

    private OutboxClaimService outboxClaimService;
    private OutboxPublishService outboxPublishService;

    private OutboxPublisher outboxPublisher;

    @BeforeEach
    void setUp() {

        outboxEventRepository = mock(OutboxEventRepository.class);

        redisTemplate = mock(RedisTemplate.class);

        streamOperations = mock(StreamOperations.class);

        outboxClaimService = mock(OutboxClaimService.class);

        outboxPublishService = mock(OutboxPublishService.class);

        when(redisTemplate.<String, String>opsForStream())
                .thenReturn(streamOperations);

        outboxPublisher = new OutboxPublisher(
                outboxEventRepository,
                redisTemplate,
                outboxClaimService,
                outboxPublishService
        );
    }

    private OutboxEvent createEvent(Long eventId) {

        OutboxEvent event = mock(OutboxEvent.class);

        when(event.getId()).thenReturn(eventId);

        when(event.getEventType())
                .thenReturn("MERCHANT_CREATED");

        when(event.getAggregateId())
                .thenReturn("MER_TEST_123");

        when(event.getAggregateType())
                .thenReturn("MERCHANT");

        when(event.getPayload())
                .thenReturn("{\"merchantId\":\"MER_TEST_123\"}");

        when(event.getCreatedAt())
                .thenReturn(LocalDateTime.of(2026, 12, 10, 14, 0));

        return event;
    }

    @Test
    void shouldNotPublishAnythingWhenNoUnpublishedEventsExist() {

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of());

        assertDoesNotThrow(
                () -> outboxPublisher.publishEvents()
        );

        verifyNoInteractions(
                outboxClaimService,
                outboxPublishService,
                redisTemplate
        );
    }

    @Test
    void shouldSkipEventWhenItCannotBeClaimed() {

        OutboxEvent event = createEvent(101L);

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of(event));

        when(outboxClaimService.claim(101L))
                .thenReturn(false);

        outboxPublisher.publishEvents();

        verify(outboxClaimService).claim(101L);

        verifyNoInteractions(streamOperations, outboxPublishService);
    }

    @Test
    void shouldPublishClaimedEventAndMarkItPublished() {

        OutboxEvent event = createEvent(101L);

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of(event));

        when(outboxClaimService.claim(101L))
                .thenReturn(true);

        when(outboxPublishService.markPublished(101L))
                .thenReturn(true);

        outboxPublisher.publishEvents();

        verify(outboxClaimService).claim(101L);

        verify(streamOperations).add(
                eq(STREAM_KEY),
                anyMap()
        );

        verify(outboxPublishService).markPublished(101L);
    }

    @Test
    void shouldHandleEventWhenAlreadyMarkedAsPublished() {

        OutboxEvent event = createEvent(101L);

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of(event));

        when(outboxClaimService.claim(101L))
                .thenReturn(true);

        when(outboxPublishService.markPublished(101L))
                .thenReturn(false);

        assertDoesNotThrow(
                () -> outboxPublisher.publishEvents()
        );

        verify(streamOperations).add(
                eq(STREAM_KEY),
                anyMap()
        );

        verify(outboxPublishService).markPublished(101L);
    }

    @Test
    void shouldContinueProcessingWhenClaimingOneEventThrowsException() {

        OutboxEvent firstEvent = createEvent(101L);
        OutboxEvent secondEvent = createEvent(102L);

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of(firstEvent, secondEvent));

        when(outboxClaimService.claim(101L))
                .thenThrow(new RuntimeException("Claim failed"));

        when(outboxClaimService.claim(102L))
                .thenReturn(true);

        when(outboxPublishService.markPublished(102L))
                .thenReturn(true);

        assertDoesNotThrow(
                () -> outboxPublisher.publishEvents()
        );

        verify(outboxClaimService).claim(101L);
        verify(outboxClaimService).claim(102L);

        verify(outboxPublishService, never())
                .markPublished(101L);

        verify(streamOperations).add(
                eq(STREAM_KEY),
                anyMap()
        );

        verify(outboxPublishService).markPublished(102L);
    }

    @Test
    void shouldNotMarkEventPublishedWhenRedisPublishingFails() {

        OutboxEvent event = createEvent(101L);

        when(outboxEventRepository
                .findTop100ByPublishedAtIsNullOrderByIdAsc())
                .thenReturn(List.of(event));

        when(outboxClaimService.claim(101L))
                .thenReturn(true);

        doThrow(new RuntimeException("Redis unavailable"))
                .when(streamOperations)
                .add(eq(STREAM_KEY), anyMap());

        assertDoesNotThrow(
                () -> outboxPublisher.publishEvents()
        );

        verify(streamOperations).add(
                eq(STREAM_KEY),
                anyMap()
        );

        verify(outboxPublishService, never())
                .markPublished(101L);
    }
}
