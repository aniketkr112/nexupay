
package com.nexupay.payment.payment.repository;

import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.CheckoutSession;
import com.nexupay.payment.payment.entity.Payment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class CheckoutSessionRepositoryIntegrationTest {

    @Autowired
    private CheckoutSessionRepository checkoutSessionRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND FIND ACTIVE SESSION BY TOKEN HASH
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindActiveSessionByTokenHash() {

        Payment payment = createPayment("PAY_SESSION_001");

        String tokenHash = hash('a');

        CheckoutSession savedSession =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, tokenHash)
                );

        entityManager.clear();

        CheckoutSession result = checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(tokenHash)
                .orElseThrow();

        assertNotNull(savedSession.getId());
        assertEquals(savedSession.getId(), result.getId());
        assertEquals(tokenHash, result.getTokenHash());
        assertEquals(payment.getId(), result.getPayment().getId());
        assertFalse(result.isRevoked());
        assertNotNull(result.getExpiresAt());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN TOKEN HASH
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenTokenHashDoesNotExist() {

        assertTrue(
                checkoutSessionRepository
                        .findActiveSessionWithPaymentByTokenHash(hash('b'))
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 3. REVOKED SESSION MUST NOT BE RETURNED
    // ----------------------------------------------------

    @Test
    void shouldNotFindRevokedSessionByTokenHash() {

        Payment payment = createPayment("PAY_SESSION_003");

        String tokenHash = hash('c');

        CheckoutSession session =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, tokenHash)
                );

        session.revoke();

        checkoutSessionRepository.flush();
        entityManager.clear();

        assertTrue(
                checkoutSessionRepository
                        .findActiveSessionWithPaymentByTokenHash(tokenHash)
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 4. FIND CORRECT SESSION WHEN PAYMENT HAS MULTIPLE
    // ----------------------------------------------------

    @Test
    void shouldFindCorrectSessionWhenPaymentHasMultipleSessions() {

        Payment payment = createPayment("PAY_SESSION_004");

        String firstHash = hash('d');
        String secondHash = hash('e');

        checkoutSessionRepository.saveAndFlush(
                createSession(payment, firstHash)
        );

        checkoutSessionRepository.saveAndFlush(
                createSession(payment, secondHash)
        );

        entityManager.clear();

        CheckoutSession result = checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(secondHash)
                .orElseThrow();

        assertEquals(secondHash, result.getTokenHash());
        assertEquals(payment.getId(), result.getPayment().getId());
    }


    // ----------------------------------------------------
    // 5. VERIFY PAYMENT IS FETCHED WITH SESSION
    // ----------------------------------------------------

    @Test
    void shouldFetchPaymentTogetherWithCheckoutSession() {

        Payment payment = createPayment("PAY_SESSION_005");

        String tokenHash = hash('f');

        checkoutSessionRepository.saveAndFlush(
                createSession(payment, tokenHash)
        );

        entityManager.clear();

        CheckoutSession result = checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(tokenHash)
                .orElseThrow();

        boolean paymentLoaded = entityManager
                .getEntityManagerFactory()
                .getPersistenceUnitUtil()
                .isLoaded(result, "payment");

        assertTrue(
                paymentLoaded,
                "Payment should be loaded by the JOIN FETCH query"
        );

        assertEquals(
                "PAY_SESSION_005",
                result.getPayment().getPaymentId()
        );
    }


    // ----------------------------------------------------
    // 6. REVOKE ALL ACTIVE SESSIONS FOR A PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldRevokeAllActiveSessionsForPayment() {

        Payment payment = createPayment("PAY_SESSION_006");

        CheckoutSession session1 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('g'))
                );

        CheckoutSession session2 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('h'))
                );

        CheckoutSession session3 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('i'))
                );

        int updatedRows =
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment.getPaymentId()
                        );

        assertEquals(3, updatedRows);

        entityManager.clear();

        CheckoutSession result1 = checkoutSessionRepository
                .findById(session1.getId())
                .orElseThrow();

        CheckoutSession result2 = checkoutSessionRepository
                .findById(session2.getId())
                .orElseThrow();

        CheckoutSession result3 = checkoutSessionRepository
                .findById(session3.getId())
                .orElseThrow();

        assertTrue(result1.isRevoked());
        assertTrue(result2.isRevoked());
        assertTrue(result3.isRevoked());
    }


    // ----------------------------------------------------
    // 7. REVOKE SESSIONS ONLY FOR REQUESTED PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldRevokeSessionsOnlyForRequestedPayment() {

        Payment payment1 = createPayment("PAY_SESSION_007_A");
        Payment payment2 = createPayment("PAY_SESSION_007_B");

        CheckoutSession session1 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment1, hash('j'))
                );

        CheckoutSession session2 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment2, hash('k'))
                );

        int updatedRows =
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment1.getPaymentId()
                        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        CheckoutSession result1 = checkoutSessionRepository
                .findById(session1.getId())
                .orElseThrow();

        CheckoutSession result2 = checkoutSessionRepository
                .findById(session2.getId())
                .orElseThrow();

        assertTrue(result1.isRevoked());
        assertFalse(result2.isRevoked());
    }


    // ----------------------------------------------------
    // 8. ALREADY-REVOKED SESSIONS MUST NOT BE UPDATED
    // ----------------------------------------------------

    @Test
    void shouldUpdateOnlyActiveSessionsWhenSomeAreAlreadyRevoked() {

        Payment payment = createPayment("PAY_SESSION_008");

        CheckoutSession activeSession =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('l'))
                );

        CheckoutSession revokedSession =
                createSession(payment, hash('m'));

        revokedSession.revoke();

        revokedSession =
                checkoutSessionRepository.saveAndFlush(revokedSession);

        int updatedRows =
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment.getPaymentId()
                        );

        assertEquals(1, updatedRows);

        entityManager.clear();

        CheckoutSession activeResult = checkoutSessionRepository
                .findById(activeSession.getId())
                .orElseThrow();

        CheckoutSession revokedResult = checkoutSessionRepository
                .findById(revokedSession.getId())
                .orElseThrow();

        assertTrue(activeResult.isRevoked());
        assertTrue(revokedResult.isRevoked());
    }


    // ----------------------------------------------------
    // 9. NO ACTIVE SESSIONS
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenPaymentHasNoActiveSessions() {

        Payment payment = createPayment("PAY_SESSION_009");

        assertEquals(
                0,
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment.getPaymentId()
                        )
        );
    }


    // ----------------------------------------------------
    // 10. UNKNOWN PAYMENT ID
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenPaymentIdDoesNotExist() {

        assertEquals(
                0,
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                "PAYMENT_DOES_NOT_EXIST"
                        )
        );
    }


    // ----------------------------------------------------
    // 11. REPEATED REVOCATION
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenRevokingSessionsForSecondTime() {

        Payment payment = createPayment("PAY_SESSION_011");

        checkoutSessionRepository.saveAndFlush(
                createSession(payment, hash('n'))
        );

        int firstUpdate =
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment.getPaymentId()
                        );

        int secondUpdate =
                checkoutSessionRepository
                        .revokeActiveSessionsByPaymentId(
                                payment.getPaymentId()
                        );

        assertEquals(1, firstUpdate);
        assertEquals(0, secondUpdate);
    }


    // ----------------------------------------------------
    // 12. MULTIPLE SESSIONS ARE ALLOWED FOR SAME PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldAllowMultipleSessionsForSamePayment() {

        Payment payment = createPayment("PAY_SESSION_012");

        CheckoutSession session1 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('o'))
                );

        CheckoutSession session2 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('p'))
                );

        CheckoutSession session3 =
                checkoutSessionRepository.saveAndFlush(
                        createSession(payment, hash('q'))
                );

        assertNotEquals(session1.getId(), session2.getId());
        assertNotEquals(session2.getId(), session3.getId());

        assertEquals(
                3,
                checkoutSessionRepository.count()
        );
    }


    // ----------------------------------------------------
    // 13. DUPLICATE TOKEN HASH
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateTokenHash() {

        Payment payment = createPayment("PAY_SESSION_013");

        String tokenHash = hash('r');

        checkoutSessionRepository.saveAndFlush(
                createSession(payment, tokenHash)
        );

        CheckoutSession duplicate =
                createSession(payment, tokenHash);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> checkoutSessionRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 14. NONEXISTENT PAYMENT FOREIGN KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectSessionWithNonExistentPayment() {

        Payment existingPayment = createPayment(
                "PAY_SESSION_INVALID_FK"
        );

        CheckoutSession session = CheckoutSession.create(
                existingPayment,
                hash('s'),
                LocalDateTime.now().plusMinutes(30)
        );

        Payment nonExistentPayment = entityManager.getReference(
                Payment.class,
                Long.MAX_VALUE
        );

        ReflectionTestUtils.setField(
                session,
                "payment",
                nonExistentPayment
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> checkoutSessionRepository.saveAndFlush(session)
        );
    }


    // ----------------------------------------------------
    // 15. INVALID TOKEN HASH LENGTH
    // ----------------------------------------------------

    @Test
    void shouldRejectTokenHashThatViolatesDatabaseLengthConstraint() {

        Payment payment = createPayment("PAY_SESSION_015");

        CheckoutSession session = createSession(payment, hash('t'));

        // The factory validates the hash before persistence.
        // Change it after factory creation to test the database
        // constraint independently.

        ReflectionTestUtils.setField(
                session,
                "tokenHash",
                "short-hash"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> checkoutSessionRepository.saveAndFlush(session)
        );
    }


    // ----------------------------------------------------
    // 16. CREATION DEFAULTS AND TIMESTAMP CALLBACKS
    // ----------------------------------------------------

    @Test
    void shouldSetDefaultRevokedStatusAndPopulateTimestamps()
            throws InterruptedException {

        Payment payment = createPayment("PAY_SESSION_016");

        CheckoutSession session = createSession(
                payment,
                hash('u')
        );

        assertFalse(session.isRevoked());

        CheckoutSession savedSession =
                checkoutSessionRepository.saveAndFlush(session);

        assertNotNull(savedSession.getCreatedAt());
        assertNotNull(savedSession.getUpdatedAt());

        LocalDateTime originalUpdatedAt = savedSession.getUpdatedAt();

        Thread.sleep(20);

        savedSession.revoke();

        checkoutSessionRepository.flush();
        entityManager.clear();

        CheckoutSession result = checkoutSessionRepository
                .findById(savedSession.getId())
                .orElseThrow();

        assertTrue(result.isRevoked());
        assertNotNull(result.getCreatedAt());

        assertTrue(
                result.getUpdatedAt().isAfter(originalUpdatedAt),
                "updatedAt should change when the entity is revoked"
        );
    }


    // ----------------------------------------------------
    // ADDITIONAL QUERY BEHAVIOR: EXPIRY IS NOT A REPOSITORY
    // FILTER
    // ----------------------------------------------------

    @Test
    void shouldFindExpiredSessionWhenItHasNotBeenRevoked() {

        Payment payment = createPayment("PAY_SESSION_EXPIRED");

        String tokenHash = hash('v');

        CheckoutSession session = createSession(payment, tokenHash);

        // Create with a valid future expiry first, then move it
        // into the past to isolate repository query behavior.

        ReflectionTestUtils.setField(
                session,
                "expiresAt",
                LocalDateTime.now().minusMinutes(1)
        );

        checkoutSessionRepository.saveAndFlush(session);

        entityManager.clear();

        CheckoutSession result = checkoutSessionRepository
                .findActiveSessionWithPaymentByTokenHash(tokenHash)
                .orElseThrow();

        assertFalse(result.isRevoked());
        assertTrue(result.getExpiresAt().isBefore(LocalDateTime.now()));
    }


    // ====================================================
    // TEST DATA HELPERS
    // ====================================================

    private CheckoutSession createSession(
            Payment payment,
            String tokenHash
    ) {

        return CheckoutSession.create(
                payment,
                tokenHash,
                LocalDateTime.now().plusMinutes(30)
        );
    }


    private Payment createPayment(String paymentId) {

        CreateMerchantRequest merchantRequest =
                new CreateMerchantRequest();

        merchantRequest.setBusinessName(
                "NexuPay Checkout Integration Test Merchant"
        );

        merchantRequest.setEmail(
                paymentId.toLowerCase() + "@nexupay.test"
        );

        merchantRequest.setPhone("9876543210");

        Merchant merchant = Merchant.create(
                "MERCHANT_" + paymentId,
                merchantRequest
        );

        Merchant savedMerchant =
                merchantRepository.saveAndFlush(merchant);

        PaymentRequest paymentRequest = new PaymentRequest();

        paymentRequest.setMerchantOrderId("ORDER_" + paymentId);
        paymentRequest.setCustomerName("Checkout Test Customer");
        paymentRequest.setCustomerEmail("customer@nexupay.test");
        paymentRequest.setCustomerPhone("9876543210");
        paymentRequest.setAmount(new BigDecimal("100.00"));
        paymentRequest.setCurrency("INR");

        Payment payment = Payment.create(
                savedMerchant.getId(),
                paymentId,
                paymentRequest,
                LocalDateTime.now().plusHours(2)
        );

        return paymentRepository.saveAndFlush(payment);
    }


    private String hash(char character) {
        return String.format("%064x", (int) character);
    }
}
