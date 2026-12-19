
package com.nexupay.payment.payment.repository;

import com.nexupay.payment.common.enums.PaymentWebhookStatus;
import com.nexupay.payment.payment.entity.PaymentWebhook;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentWebhookRepositoryIntegrationTest {

    @Autowired
    private PaymentWebhookRepository paymentWebhookRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    private PaymentWebhook createWebhook() {
        String paymentId = "PAY_WEBHOOK_" + UUID.randomUUID();

        return PaymentWebhook.create(
                paymentId,
                "https://merchant.example.com/webhook"
        );
    }

    private PaymentWebhook saveWebhook() {
        return paymentWebhookRepository.saveAndFlush(createWebhook());
    }

    // ---------------------------------------------------------
    // Basic persistence
    // ---------------------------------------------------------

    @Test
    void shouldSaveAndFindWebhook() {
        PaymentWebhook webhook = createWebhook();

        PaymentWebhook saved =
                paymentWebhookRepository.saveAndFlush(webhook);

        assertNotNull(saved.getId());

        entityManager.clear();

        PaymentWebhook found = paymentWebhookRepository
                .findById(saved.getId())
                .orElseThrow();

        assertEquals(saved.getPaymentId(), found.getPaymentId());
        assertEquals(
                "https://merchant.example.com/webhook",
                found.getWebhookUrl()
        );
    }

    @Test
    void shouldSetDefaultValuesAndPopulateTimestamps() {
        PaymentWebhook webhook = createWebhook();

        PaymentWebhook saved =
                paymentWebhookRepository.saveAndFlush(webhook);

        assertEquals(PaymentWebhookStatus.PENDING, saved.getStatus());
        assertEquals(0, saved.getAttemptCount());
        assertNull(saved.getProcessingStartedAt());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
    }

    // ---------------------------------------------------------
    // Find by status
    // ---------------------------------------------------------

    @Test
    void shouldFindWebhooksByStatus() {
        PaymentWebhook pendingWebhook = createWebhook();
        PaymentWebhook successWebhook = createWebhook();

        successWebhook.markSuccess();

        paymentWebhookRepository.save(pendingWebhook);
        paymentWebhookRepository.save(successWebhook);
        paymentWebhookRepository.flush();

        List<PaymentWebhook> results =
                paymentWebhookRepository.findByStatus(
                        PaymentWebhookStatus.PENDING,
                        PageRequest.of(0, 10)
                );

        assertEquals(1, results.size());
        assertEquals(
                pendingWebhook.getPaymentId(),
                results.get(0).getPaymentId()
        );
    }

    @Test
    void shouldReturnEmptyListWhenNoWebhookMatchesStatus() {
        PaymentWebhook webhook = createWebhook();

        paymentWebhookRepository.saveAndFlush(webhook);

        List<PaymentWebhook> results =
                paymentWebhookRepository.findByStatus(
                        PaymentWebhookStatus.SUCCESS,
                        PageRequest.of(0, 10)
                );

        assertTrue(results.isEmpty());
    }

    @Test
    void shouldApplyPaginationWhenFindingWebhooksByStatus() {
        paymentWebhookRepository.save(createWebhook());
        paymentWebhookRepository.save(createWebhook());
        paymentWebhookRepository.save(createWebhook());
        paymentWebhookRepository.flush();

        List<PaymentWebhook> firstPage =
                paymentWebhookRepository.findByStatus(
                        PaymentWebhookStatus.PENDING,
                        PageRequest.of(
                                0,
                                2,
                                Sort.by("id").ascending()
                        )
                );

        List<PaymentWebhook> secondPage =
                paymentWebhookRepository.findByStatus(
                        PaymentWebhookStatus.PENDING,
                        PageRequest.of(
                                1,
                                2,
                                Sort.by("id").ascending()
                        )
                );

        assertEquals(2, firstPage.size());
        assertEquals(1, secondPage.size());

        assertNotEquals(
                firstPage.get(0).getId(),
                secondPage.get(0).getId()
        );
    }

    // ---------------------------------------------------------
    // Database constraints
    // ---------------------------------------------------------

    @Test
    void shouldRejectDuplicatePaymentId() {
        PaymentWebhook first = PaymentWebhook.create(
                "PAY_WEBHOOK_DUPLICATE",
                "https://merchant.example.com/webhook"
        );

        PaymentWebhook second = PaymentWebhook.create(
                "PAY_WEBHOOK_DUPLICATE",
                "https://another.example.com/webhook"
        );

        paymentWebhookRepository.saveAndFlush(first);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentWebhookRepository.saveAndFlush(second)
        );
    }

    @Test
    void shouldRejectInvalidStatusAtDatabaseLevel() {
        PaymentWebhook webhook = saveWebhook();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "UPDATE payment_webhook SET status = ? WHERE id = ?",
                        "INVALID",
                        webhook.getId()
                )
        );
    }

    // ---------------------------------------------------------
    // Claim webhook
    // ---------------------------------------------------------

    @Test
    void shouldClaimWebhookWhenProcessingStartedAtIsNull() {
        PaymentWebhook webhook = saveWebhook();

        assertNull(webhook.getProcessingStartedAt());

        int updatedRows = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        PaymentWebhook updated = paymentWebhookRepository
                .findById(webhook.getId())
                .orElseThrow();

        assertNotNull(updated.getProcessingStartedAt());
    }

    @Test
    void shouldNotClaimWebhookWhenStatusDoesNotMatch() {
        PaymentWebhook webhook = saveWebhook();

        int updatedRows = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.SUCCESS,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, updatedRows);

        entityManager.clear();

        PaymentWebhook unchanged = paymentWebhookRepository
                .findById(webhook.getId())
                .orElseThrow();

        assertNull(unchanged.getProcessingStartedAt());
    }

    @Test
    void shouldNotClaimWebhookWhenExistingClaimHasNotExpired() {
        PaymentWebhook webhook = saveWebhook();

        webhook.markProcessingStarted();
        paymentWebhookRepository.saveAndFlush(webhook);

        int updatedRows = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, updatedRows);
    }

    @Test
    void shouldClaimWebhookWhenExistingClaimHasExpired() {
        PaymentWebhook webhook = saveWebhook();

        LocalDateTime oldProcessingTime =
                LocalDateTime.now().minusMinutes(10);

        ReflectionTestUtils.setField(
                webhook,
                "processingStartedAt",
                oldProcessingTime
        );

        paymentWebhookRepository.saveAndFlush(webhook);
        entityManager.clear();

        int updatedRows = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        PaymentWebhook updated = paymentWebhookRepository
                .findById(webhook.getId())
                .orElseThrow();

        assertNotNull(updated.getProcessingStartedAt());
        assertTrue(
                updated.getProcessingStartedAt().isAfter(oldProcessingTime)
        );
    }

    @Test
    void shouldReturnZeroWhenClaimingNonExistentWebhook() {
        int updatedRows = paymentWebhookRepository.claimWebhook(
                Long.MAX_VALUE,
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, updatedRows);
    }

    @Test
    void shouldNotAllowSecondClaimWhileFirstClaimIsActive() {
        PaymentWebhook webhook = saveWebhook();

        int firstClaim = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(1, firstClaim);

        int secondClaim = paymentWebhookRepository.claimWebhook(
                webhook.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, secondClaim);
    }

    @Test
    void shouldClaimOnlyTheRequestedWebhook() {
        PaymentWebhook first = saveWebhook();
        PaymentWebhook second = saveWebhook();

        int updatedRows = paymentWebhookRepository.claimWebhook(
                first.getId(),
                PaymentWebhookStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        PaymentWebhook updatedFirst = paymentWebhookRepository
                .findById(first.getId())
                .orElseThrow();

        PaymentWebhook unchangedSecond = paymentWebhookRepository
                .findById(second.getId())
                .orElseThrow();

        assertNotNull(updatedFirst.getProcessingStartedAt());
        assertNull(unchangedSecond.getProcessingStartedAt());
    }
}
