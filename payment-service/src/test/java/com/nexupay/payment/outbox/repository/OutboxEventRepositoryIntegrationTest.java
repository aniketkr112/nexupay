
package com.nexupay.payment.outbox.repository;

import com.nexupay.payment.outbox.entity.OutboxEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class OutboxEventRepositoryIntegrationTest {

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND RETRIEVE OUTBOX EVENT
    // ----------------------------------------------------

    @Test
    void shouldSaveOutboxEvent() {

        OutboxEvent event = createEvent(
                "MERCHANT_CREATED",
                "MERCHANT",
                "MERCHANT_001",
                "{\"merchantId\":\"MERCHANT_001\"}"
        );

        OutboxEvent savedEvent =
                outboxEventRepository.saveAndFlush(event);

        entityManager.clear();

        OutboxEvent result = outboxEventRepository
                .findById(savedEvent.getId())
                .orElseThrow();

        assertNotNull(result.getId());
        assertEquals("MERCHANT_CREATED", result.getEventType());
        assertEquals("MERCHANT", result.getAggregateType());
        assertEquals("MERCHANT_001", result.getAggregateId());
        assertEquals(
                "{\"merchantId\":\"MERCHANT_001\"}",
                result.getPayload()
        );

        assertNotNull(result.getCreatedAt());
        assertNull(result.getPublishedAt());
        assertNull(result.getClaimedAt());
        assertNull(result.getClaimUntil());
    }


    // ----------------------------------------------------
    // 2. FIND ONLY UNPUBLISHED EVENTS
    // ----------------------------------------------------

    @Test
    void shouldFindOnlyUnpublishedEvents() {

        OutboxEvent unpublished1 = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_001",
                        "MERCHANT",
                        "MERCHANT_001",
                        "{\"event\":1}"
                )
        );

        OutboxEvent published = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_002",
                        "MERCHANT",
                        "MERCHANT_002",
                        "{\"event\":2}"
                )
        );

        OutboxEvent unpublished2 = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_003",
                        "MERCHANT",
                        "MERCHANT_003",
                        "{\"event\":3}"
                )
        );

        assertEquals(1, outboxEventRepository.markPublished(published.getId()));

        entityManager.clear();

        List<OutboxEvent> result =
                outboxEventRepository
                        .findTop100ByPublishedAtIsNullOrderByIdAsc();

        assertEquals(2, result.size());

        assertTrue(
                result.stream().anyMatch(
                        event -> event.getId().equals(unpublished1.getId())
                )
        );

        assertTrue(
                result.stream().anyMatch(
                        event -> event.getId().equals(unpublished2.getId())
                )
        );

        assertFalse(
                result.stream().anyMatch(
                        event -> event.getId().equals(published.getId())
                )
        );
    }


    // ----------------------------------------------------
    // 3. EVENTS MUST BE RETURNED IN ASCENDING ID ORDER
    // ----------------------------------------------------

    @Test
    void shouldReturnUnpublishedEventsInAscendingIdOrder() {

        OutboxEvent first = outboxEventRepository.saveAndFlush(
                createEvent("EVENT_A", "MERCHANT", "A", "{\"event\":\"A\"}")
        );

        OutboxEvent second = outboxEventRepository.saveAndFlush(
                createEvent("EVENT_B", "MERCHANT", "B", "{\"event\":\"B\"}")
        );

        OutboxEvent third = outboxEventRepository.saveAndFlush(
                createEvent("EVENT_C", "MERCHANT", "C", "{\"event\":\"C\"}")
        );

        entityManager.clear();

        List<OutboxEvent> result =
                outboxEventRepository
                        .findTop100ByPublishedAtIsNullOrderByIdAsc();

        assertEquals(3, result.size());

        assertEquals(first.getId(), result.get(0).getId());
        assertEquals(second.getId(), result.get(1).getId());
        assertEquals(third.getId(), result.get(2).getId());

        assertTrue(result.get(0).getId() < result.get(1).getId());
        assertTrue(result.get(1).getId() < result.get(2).getId());
    }


    // ----------------------------------------------------
    // 4. MAXIMUM 100 UNPUBLISHED EVENTS
    // ----------------------------------------------------

    @Test
    void shouldReturnMaximum100UnpublishedEvents() {

        List<OutboxEvent> events = new ArrayList<>();

        for (int i = 1; i <= 105; i++) {
            events.add(
                    createEvent(
                            "EVENT_BATCH",
                            "MERCHANT",
                            "MERCHANT_" + i,
                            "{\"eventNumber\":" + i + "}"
                    )
            );
        }

        List<OutboxEvent> savedEvents =
                outboxEventRepository.saveAllAndFlush(events);

        entityManager.clear();

        List<OutboxEvent> result =
                outboxEventRepository
                        .findTop100ByPublishedAtIsNullOrderByIdAsc();

        assertEquals(100, result.size());

        assertEquals(
                savedEvents.get(0).getId(),
                result.get(0).getId()
        );

        assertEquals(
                savedEvents.get(99).getId(),
                result.get(99).getId()
        );

        assertTrue(
                result.get(0).getId() < result.get(99).getId()
        );
    }


    // ----------------------------------------------------
    // 5. NO UNPUBLISHED EVENTS
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyListWhenNoUnpublishedEventsExist() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_PUBLISHED",
                        "MERCHANT",
                        "MERCHANT_PUBLISHED",
                        "{\"event\":\"published\"}"
                )
        );

        assertEquals(1, outboxEventRepository.markPublished(event.getId()));

        entityManager.clear();

        List<OutboxEvent> result =
                outboxEventRepository
                        .findTop100ByPublishedAtIsNullOrderByIdAsc();

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 6. MARK UNPUBLISHED EVENT AS PUBLISHED
    // ----------------------------------------------------

    @Test
    void shouldMarkUnpublishedEventAsPublished() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_MARK_PUBLISHED",
                        "MERCHANT",
                        "MERCHANT_MARK_PUBLISHED",
                        "{\"event\":\"publish\"}"
                )
        );

        int updatedRows =
                outboxEventRepository.markPublished(event.getId());

        assertEquals(1, updatedRows);

        entityManager.clear();

        OutboxEvent result = outboxEventRepository
                .findById(event.getId())
                .orElseThrow();

        assertNotNull(result.getPublishedAt());
    }


    // ----------------------------------------------------
    // 7. MARK NONEXISTENT EVENT AS PUBLISHED
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenPublishingNonExistentEvent() {

        int updatedRows =
                outboxEventRepository.markPublished(Long.MAX_VALUE);

        assertEquals(0, updatedRows);
    }


    // ----------------------------------------------------
    // 8. ALREADY-PUBLISHED EVENT CANNOT BE PUBLISHED AGAIN
    // ----------------------------------------------------

    @Test
    void shouldNotMarkAlreadyPublishedEventAgain() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_ALREADY_PUBLISHED",
                        "MERCHANT",
                        "MERCHANT_ALREADY_PUBLISHED",
                        "{\"event\":\"alreadyPublished\"}"
                )
        );

        int firstUpdate =
                outboxEventRepository.markPublished(event.getId());

        int secondUpdate =
                outboxEventRepository.markPublished(event.getId());

        assertEquals(1, firstUpdate);
        assertEquals(0, secondUpdate);
    }


    // ----------------------------------------------------
    // 9. CLAIM NEVER-CLAIMED EVENT
    // ----------------------------------------------------

    @Test
    void shouldClaimEventThatHasNeverBeenClaimed() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_CLAIM",
                        "MERCHANT",
                        "MERCHANT_CLAIM",
                        "{\"event\":\"claim\"}"
                )
        );

        LocalDateTime claimUntil = LocalDateTime.now().plusSeconds(30);

        int updatedRows =
                outboxEventRepository.claimEvent(
                        event.getId(),
                        claimUntil
                );

        assertEquals(1, updatedRows);

        entityManager.clear();

        OutboxEvent result = outboxEventRepository
                .findById(event.getId())
                .orElseThrow();

        assertNotNull(result.getClaimedAt());
        assertNotNull(result.getClaimUntil());
        assertEquals(claimUntil, result.getClaimUntil());
    }


    // ----------------------------------------------------
    // 10. FRESH CLAIM CANNOT BE CLAIMED AGAIN
    // ----------------------------------------------------

    @Test
    void shouldNotClaimEventWithFreshClaim() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_FRESH_CLAIM",
                        "MERCHANT",
                        "MERCHANT_FRESH_CLAIM",
                        "{\"event\":\"freshClaim\"}"
                )
        );

        LocalDateTime firstClaimUntil =
                LocalDateTime.now().plusMinutes(1);

        int firstClaim = outboxEventRepository.claimEvent(
                event.getId(),
                firstClaimUntil
        );

        int secondClaim = outboxEventRepository.claimEvent(
                event.getId(),
                LocalDateTime.now().plusMinutes(2)
        );

        assertEquals(1, firstClaim);
        assertEquals(0, secondClaim);
    }


    // ----------------------------------------------------
    // 11. CLAIM EVENT WITH EXPIRED CLAIM
    // ----------------------------------------------------

    @Test
    void shouldClaimEventWhenPreviousClaimHasExpired() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_EXPIRED_CLAIM",
                        "MERCHANT",
                        "MERCHANT_EXPIRED_CLAIM",
                        "{\"event\":\"expiredClaim\"}"
                )
        );

        // Simulate an event whose previous worker claim expired.
        entityManager.createNativeQuery("""
                UPDATE outbox_event
                SET claimed_at = CURRENT_TIMESTAMP - INTERVAL '2 minutes',
                    claim_until = CURRENT_TIMESTAMP - INTERVAL '1 minute'
                WHERE id = :id
                """)
                .setParameter("id", event.getId())
                .executeUpdate();

        entityManager.clear();

        int updatedRows = outboxEventRepository.claimEvent(
                event.getId(),
                LocalDateTime.now().plusMinutes(1)
        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        OutboxEvent result = outboxEventRepository
                .findById(event.getId())
                .orElseThrow();

        assertNotNull(result.getClaimedAt());
        assertTrue(result.getClaimUntil().isAfter(LocalDateTime.now()));
    }


    // ----------------------------------------------------
    // 12. PUBLISHED EVENT CANNOT BE CLAIMED
    // ----------------------------------------------------

    @Test
    void shouldNotClaimAlreadyPublishedEvent() {

        OutboxEvent event = outboxEventRepository.saveAndFlush(
                createEvent(
                        "EVENT_PUBLISHED_CLAIM",
                        "MERCHANT",
                        "MERCHANT_PUBLISHED_CLAIM",
                        "{\"event\":\"published\"}"
                )
        );

        int publishedRows =
                outboxEventRepository.markPublished(event.getId());

        assertEquals(1, publishedRows);

        entityManager.clear();

        int claimedRows = outboxEventRepository.claimEvent(
                event.getId(),
                LocalDateTime.now().plusMinutes(1)
        );

        assertEquals(0, claimedRows);
    }


    // ----------------------------------------------------
    // 13. CLAIM NONEXISTENT EVENT
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenClaimingNonExistentEvent() {

        int updatedRows = outboxEventRepository.claimEvent(
                Long.MAX_VALUE,
                LocalDateTime.now().plusMinutes(1)
        );

        assertEquals(0, updatedRows);
    }


    // ----------------------------------------------------
    // 14. NULL EVENT TYPE
    // ----------------------------------------------------

    @Test
    void shouldRejectOutboxEventWithNullEventType() {

        OutboxEvent event = new OutboxEvent(
                null,
                "MERCHANT",
                "MERCHANT_NULL_EVENT_TYPE",
                "{\"event\":\"test\"}"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> outboxEventRepository.saveAndFlush(event)
        );
    }


    // ----------------------------------------------------
    // 15. NULL AGGREGATE TYPE
    // ----------------------------------------------------

    @Test
    void shouldRejectOutboxEventWithNullAggregateType() {

        OutboxEvent event = new OutboxEvent(
                "MERCHANT_CREATED",
                null,
                "MERCHANT_NULL_AGGREGATE_TYPE",
                "{\"event\":\"test\"}"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> outboxEventRepository.saveAndFlush(event)
        );
    }


    // ----------------------------------------------------
    // 16. NULL AGGREGATE ID
    // ----------------------------------------------------

    @Test
    void shouldRejectOutboxEventWithNullAggregateId() {

        OutboxEvent event = new OutboxEvent(
                "MERCHANT_CREATED",
                "MERCHANT",
                null,
                "{\"event\":\"test\"}"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> outboxEventRepository.saveAndFlush(event)
        );
    }


    // ----------------------------------------------------
    // 17. NULL PAYLOAD
    // ----------------------------------------------------

    @Test
    void shouldRejectOutboxEventWithNullPayload() {

        OutboxEvent event = new OutboxEvent(
                "MERCHANT_CREATED",
                "MERCHANT",
                "MERCHANT_NULL_PAYLOAD",
                null
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> outboxEventRepository.saveAndFlush(event)
        );
    }


    // ====================================================
    // TEST DATA HELPER
    // ====================================================

    private OutboxEvent createEvent(
            String eventType,
            String aggregateType,
            String aggregateId,
            String payload
    ) {

        return new OutboxEvent(
                eventType,
                aggregateType,
                aggregateId,
                payload
        );
    }
}
