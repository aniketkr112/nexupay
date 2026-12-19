
package com.nexupay.payment.refund.repository;

import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.refund.dto.request.CreateRefundRequest;
import com.nexupay.payment.refund.entity.Refund;
import com.nexupay.payment.refund.enums.RefundStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class RefundRepositoryIntegrationTest {

    @Autowired
    private RefundRepository refundRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND FIND BY REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindRefundByRefundId() {

        Payment payment = createPayment("PAY_REFUND_001");

        Refund savedRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_001",
                        "MERCHANT_REFUND_001",
                        new BigDecimal("100.00")
                )
        );

        Refund result = refundRepository
                .findByRefundId("REFUND_001")
                .orElseThrow();

        assertNotNull(savedRefund.getId());
        assertEquals(savedRefund.getId(), result.getId());
        assertEquals("REFUND_001", result.getRefundId());
        assertEquals(payment.getPaymentId(), result.getPaymentId());
        assertEquals("MERCHANT_REFUND_001", result.getMerchantRefundId());
        assertEquals(new BigDecimal("100.00"), result.getAmount());
        assertEquals("INR", result.getCurrency());
        assertEquals(RefundStatus.PENDING, result.getStatus());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenRefundIdDoesNotExist() {

        assertTrue(
                refundRepository
                        .findByRefundId("REFUND_NOT_FOUND")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 3. FIND BY PAYMENT ID AND MERCHANT REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldFindRefundByPaymentIdAndMerchantRefundId() {

        Payment payment = createPayment("PAY_REFUND_003");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_LOOKUP_001",
                        "MERCHANT_REFUND_LOOKUP",
                        new BigDecimal("50.00")
                )
        );

        Refund result = refundRepository
                .findByPaymentIdAndMerchantRefundId(
                        payment.getPaymentId(),
                        "MERCHANT_REFUND_LOOKUP"
                )
                .orElseThrow();

        assertEquals("REFUND_LOOKUP_001", result.getRefundId());
        assertEquals(payment.getPaymentId(), result.getPaymentId());
    }


    // ----------------------------------------------------
    // 4. UNKNOWN PAYMENT AND MERCHANT REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenPaymentAndMerchantRefundCombinationDoesNotExist() {

        Payment payment = createPayment("PAY_REFUND_004");

        assertTrue(
                refundRepository
                        .findByPaymentIdAndMerchantRefundId(
                                payment.getPaymentId(),
                                "UNKNOWN_MERCHANT_REFUND"
                        )
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 5. SAME MERCHANT REFUND ID FOR DIFFERENT PAYMENTS
    // ----------------------------------------------------

    @Test
    void shouldFindSameMerchantRefundIdSeparatelyForDifferentPayments() {

        Payment payment1 = createPayment("PAY_REFUND_005");
        Payment payment2 = createPayment("PAY_REFUND_006");

        refundRepository.saveAndFlush(
                createRefund(
                        payment1,
                        "REFUND_SCOPE_001",
                        "SAME_MERCHANT_REFUND_ID",
                        new BigDecimal("100.00")
                )
        );

        refundRepository.saveAndFlush(
                createRefund(
                        payment2,
                        "REFUND_SCOPE_002",
                        "SAME_MERCHANT_REFUND_ID",
                        new BigDecimal("200.00")
                )
        );

        Refund result1 = refundRepository
                .findByPaymentIdAndMerchantRefundId(
                        payment1.getPaymentId(),
                        "SAME_MERCHANT_REFUND_ID"
                )
                .orElseThrow();

        Refund result2 = refundRepository
                .findByPaymentIdAndMerchantRefundId(
                        payment2.getPaymentId(),
                        "SAME_MERCHANT_REFUND_ID"
                )
                .orElseThrow();

        assertEquals("REFUND_SCOPE_001", result1.getRefundId());
        assertEquals("REFUND_SCOPE_002", result2.getRefundId());
        assertNotEquals(result1.getId(), result2.getId());
    }


    // ----------------------------------------------------
    // 6. SUM PENDING AND SUCCESS REFUNDS
    // ----------------------------------------------------

    @Test
    void shouldCalculateSumOfRefundsForSelectedStatuses() {

        Payment payment = createPayment("PAY_REFUND_007");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_SUM_001",
                        "MERCHANT_SUM_001",
                        new BigDecimal("100.00")
                )
        );

        Refund successfulRefund = createRefund(
                payment,
                "REFUND_SUM_002",
                "MERCHANT_SUM_002",
                new BigDecimal("200.00")
        );

        successfulRefund.markSuccessful("BANK_REF_SUM_001");

        refundRepository.saveAndFlush(successfulRefund);

        Refund failedRefund = createRefund(
                payment,
                "REFUND_SUM_003",
                "MERCHANT_SUM_003",
                new BigDecimal("300.00")
        );

        failedRefund.markFailed();

        refundRepository.saveAndFlush(failedRefund);

        BigDecimal result =
                refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                        payment.getPaymentId(),
                        List.of(
                                RefundStatus.PENDING,
                                RefundStatus.SUCCESS
                        )
                );

        assertEquals(
                0,
                new BigDecimal("300.00").compareTo(result)
        );
    }


    // ----------------------------------------------------
    // 7. SUM ONLY ONE SELECTED STATUS
    // ----------------------------------------------------

    @Test
    void shouldCalculateRefundSumForSingleStatus() {

        Payment payment = createPayment("PAY_REFUND_008");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_SINGLE_001",
                        "MERCHANT_SINGLE_001",
                        new BigDecimal("100.00")
                )
        );

        Refund successfulRefund = createRefund(
                payment,
                "REFUND_SINGLE_002",
                "MERCHANT_SINGLE_002",
                new BigDecimal("200.00")
        );

        successfulRefund.markSuccessful("BANK_REF_SINGLE");

        refundRepository.saveAndFlush(successfulRefund);

        BigDecimal result =
                refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                        payment.getPaymentId(),
                        List.of(RefundStatus.SUCCESS)
                );

        assertEquals(
                0,
                new BigDecimal("200.00").compareTo(result)
        );
    }


    // ----------------------------------------------------
    // 8. NO MATCHING REFUNDS
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenNoRefundMatchesSelectedStatuses() {

        Payment payment = createPayment("PAY_REFUND_009");

        BigDecimal result =
                refundRepository.sumRefundAmountByPaymentIdAndStatusIn(
                        payment.getPaymentId(),
                        List.of(
                                RefundStatus.PENDING,
                                RefundStatus.SUCCESS
                        )
                );

        assertNotNull(result);
        assertEquals(0, BigDecimal.ZERO.compareTo(result));
    }


    // ----------------------------------------------------
    // 9. FIND REFUNDS BY STATUS
    // ----------------------------------------------------

    @Test
    void shouldFindRefundsByStatus() {

        Payment payment = createPayment("PAY_REFUND_010");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_STATUS_001",
                        "MERCHANT_STATUS_001",
                        new BigDecimal("100.00")
                )
        );

        Refund successfulRefund = createRefund(
                payment,
                "REFUND_STATUS_002",
                "MERCHANT_STATUS_002",
                new BigDecimal("200.00")
        );

        successfulRefund.markSuccessful("BANK_REF_STATUS");

        refundRepository.saveAndFlush(successfulRefund);

        List<Refund> result = refundRepository.findByStatus(
                RefundStatus.SUCCESS,
                PageRequest.of(0, 10)
        );

        assertEquals(1, result.size());
        assertEquals("REFUND_STATUS_002", result.get(0).getRefundId());
        assertEquals(RefundStatus.SUCCESS, result.get(0).getStatus());
    }


    // ----------------------------------------------------
    // 10. FIND REFUNDS WITH PAGINATION
    // ----------------------------------------------------

    @Test
    void shouldLimitRefundResultsUsingPageable() {

        Payment payment = createPayment("PAY_REFUND_011");

        for (int i = 1; i <= 3; i++) {
            refundRepository.saveAndFlush(
                    createRefund(
                            payment,
                            "REFUND_PAGE_" + i,
                            "MERCHANT_PAGE_" + i,
                            new BigDecimal("100.00")
                    )
            );
        }

        List<Refund> result = refundRepository.findByStatus(
                RefundStatus.PENDING,
                PageRequest.of(0, 2)
        );

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        refund -> refund.getStatus() == RefundStatus.PENDING
                )
        );
    }


    // ----------------------------------------------------
    // 11. NO REFUNDS FOR REQUESTED STATUS
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyListWhenNoRefundMatchesStatus() {

        Payment payment = createPayment("PAY_REFUND_012");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_EMPTY_001",
                        "MERCHANT_EMPTY_001",
                        new BigDecimal("100.00")
                )
        );

        List<Refund> result = refundRepository.findByStatus(
                RefundStatus.FAILED,
                PageRequest.of(0, 10)
        );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 12. FIND NEVER-CLAIMED REFUNDS
    // ----------------------------------------------------

    @Test
    void shouldFindRefundsThatHaveNeverBeenClaimed() {

        Payment payment = createPayment("PAY_REFUND_013");

        Refund pendingRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_NEVER_CLAIMED_001",
                        "MERCHANT_NEVER_CLAIMED_001",
                        new BigDecimal("100.00")
                )
        );

        Refund anotherPendingRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_NEVER_CLAIMED_002",
                        "MERCHANT_NEVER_CLAIMED_002",
                        new BigDecimal("200.00")
                )
        );

        Refund successfulRefund = createRefund(
                payment,
                "REFUND_NEVER_CLAIMED_003",
                "MERCHANT_NEVER_CLAIMED_003",
                new BigDecimal("300.00")
        );

        successfulRefund.markSuccessful("BANK_REF_NEVER_CLAIMED");

        refundRepository.saveAndFlush(successfulRefund);

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.PENDING,
                LocalDateTime.now().plusSeconds(5),
                PageRequest.of(0, 10)
        );

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        refund -> refund.getProcessingStartedAt() == null
                )
        );

        assertTrue(
                result.stream().anyMatch(
                        refund -> refund.getId().equals(pendingRefund.getId())
                )
        );

        assertTrue(
                result.stream().anyMatch(
                        refund -> refund.getId().equals(anotherPendingRefund.getId())
                )
        );
    }


    // ----------------------------------------------------
    // 13. FIND REFUNDS WITH EXPIRED CLAIMS
    // ----------------------------------------------------

    @Test
    void shouldFindRefundWithExpiredProcessingClaim()
            throws InterruptedException {

        Payment payment = createPayment("PAY_REFUND_014");

        Refund expiredClaim = createRefund(
                payment,
                "REFUND_EXPIRED_CLAIM",
                "MERCHANT_EXPIRED_CLAIM",
                new BigDecimal("100.00")
        );

        expiredClaim.startProcessing();

        refundRepository.saveAndFlush(expiredClaim);

        Thread.sleep(30);

        LocalDateTime expirationTime = LocalDateTime.now();

        Refund freshClaim = createRefund(
                payment,
                "REFUND_FRESH_CLAIM",
                "MERCHANT_FRESH_CLAIM",
                new BigDecimal("200.00")
        );

        freshClaim.startProcessing();

        refundRepository.saveAndFlush(freshClaim);

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.PENDING,
                expirationTime,
                PageRequest.of(0, 10)
        );

        assertEquals(1, result.size());
        assertEquals("REFUND_EXPIRED_CLAIM", result.get(0).getRefundId());
    }


    // ----------------------------------------------------
    // 14. EXCLUDE FRESHLY CLAIMED REFUNDS
    // ----------------------------------------------------

    @Test
    void shouldExcludeRefundWithFreshProcessingClaim() {

        Payment payment = createPayment("PAY_REFUND_015");

        Refund refund = createRefund(
                payment,
                "REFUND_FRESH_EXCLUDED",
                "MERCHANT_FRESH_EXCLUDED",
                new BigDecimal("100.00")
        );

        refund.startProcessing();

        Refund savedRefund = refundRepository.saveAndFlush(refund);

        LocalDateTime expirationTime =
                savedRefund.getProcessingStartedAt().minusSeconds(1);

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.PENDING,
                expirationTime,
                PageRequest.of(0, 10)
        );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 15. FIND UNCLAIMED REFUNDS BY STATUS
    // ----------------------------------------------------

    @Test
    void shouldFilterUnclaimedRefundsByStatus() {

        Payment payment = createPayment("PAY_REFUND_016");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_FILTER_PENDING",
                        "MERCHANT_FILTER_PENDING",
                        new BigDecimal("100.00")
                )
        );

        Refund successfulRefund = createRefund(
                payment,
                "REFUND_FILTER_SUCCESS",
                "MERCHANT_FILTER_SUCCESS",
                new BigDecimal("200.00")
        );

        successfulRefund.markSuccessful("BANK_REF_FILTER");

        refundRepository.saveAndFlush(successfulRefund);

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.SUCCESS,
                LocalDateTime.now().plusSeconds(5),
                PageRequest.of(0, 10)
        );

        assertEquals(1, result.size());
        assertEquals("REFUND_FILTER_SUCCESS", result.get(0).getRefundId());
        assertEquals(RefundStatus.SUCCESS, result.get(0).getStatus());
    }


    // ----------------------------------------------------
    // 16. OLDEST REFUNDS FIRST
    // ----------------------------------------------------

    @Test
    void shouldReturnUnclaimedRefundsInAscendingCreatedAtOrder()
            throws InterruptedException {

        Payment payment = createPayment("PAY_REFUND_017");

        Refund first = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_ORDER_001",
                        "MERCHANT_ORDER_001",
                        new BigDecimal("100.00")
                )
        );

        Thread.sleep(30);

        Refund second = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_ORDER_002",
                        "MERCHANT_ORDER_002",
                        new BigDecimal("100.00")
                )
        );

        Thread.sleep(30);

        Refund third = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_ORDER_003",
                        "MERCHANT_ORDER_003",
                        new BigDecimal("100.00")
                )
        );

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.PENDING,
                LocalDateTime.now().plusSeconds(5),
                PageRequest.of(0, 10)
        );

        assertEquals(3, result.size());

        assertEquals(first.getRefundId(), result.get(0).getRefundId());
        assertEquals(second.getRefundId(), result.get(1).getRefundId());
        assertEquals(third.getRefundId(), result.get(2).getRefundId());

        assertTrue(
                result.get(0).getCreatedAt()
                        .isBefore(result.get(1).getCreatedAt())
        );

        assertTrue(
                result.get(1).getCreatedAt()
                        .isBefore(result.get(2).getCreatedAt())
        );
    }


    // ----------------------------------------------------
    // 17. LIMIT UNCLAIMED REFUND RESULTS
    // ----------------------------------------------------

    @Test
    void shouldLimitUnclaimedRefundResultsUsingPageable() {

        Payment payment = createPayment("PAY_REFUND_018");

        for (int i = 1; i <= 3; i++) {
            refundRepository.saveAndFlush(
                    createRefund(
                            payment,
                            "REFUND_UNCLAIMED_PAGE_" + i,
                            "MERCHANT_UNCLAIMED_PAGE_" + i,
                            new BigDecimal("100.00")
                    )
            );
        }

        List<Refund> result = refundRepository.findUnclaimedRefunds(
                RefundStatus.PENDING,
                LocalDateTime.now().plusSeconds(5),
                PageRequest.of(0, 2)
        );

        assertEquals(2, result.size());
    }


    // ----------------------------------------------------
    // 18. CLAIM AN UNCLAIMED REFUND
    // ----------------------------------------------------

    @Test
    void shouldClaimRefundThatHasNeverBeenClaimed() {

        Payment payment = createPayment("PAY_REFUND_019");

        Refund savedRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_CLAIM_001",
                        "MERCHANT_CLAIM_001",
                        new BigDecimal("100.00")
                )
        );

        int updated = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(1, updated);

        entityManager.clear();

        Refund result = refundRepository
                .findById(savedRefund.getId())
                .orElseThrow();

        assertNotNull(result.getProcessingStartedAt());
    }


    // ----------------------------------------------------
    // 19. RECLAIM AN EXPIRED REFUND
    // ----------------------------------------------------

    @Test
    void shouldClaimRefundWhenPreviousClaimHasExpired()
            throws InterruptedException {

        Payment payment = createPayment("PAY_REFUND_020");

        Refund refund = createRefund(
                payment,
                "REFUND_RECLAIM_001",
                "MERCHANT_RECLAIM_001",
                new BigDecimal("100.00")
        );

        refund.startProcessing();

        Refund savedRefund = refundRepository.saveAndFlush(refund);

        Thread.sleep(30);

        int updated = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                LocalDateTime.now()
        );

        assertEquals(1, updated);

        entityManager.clear();

        Refund result = refundRepository
                .findById(savedRefund.getId())
                .orElseThrow();

        assertNotNull(result.getProcessingStartedAt());
    }


    // ----------------------------------------------------
    // 20. DO NOT CLAIM A FRESH REFUND
    // ----------------------------------------------------

    @Test
    void shouldNotClaimRefundWhenExistingClaimIsStillFresh() {

        Payment payment = createPayment("PAY_REFUND_021");

        Refund refund = createRefund(
                payment,
                "REFUND_CLAIM_FRESH",
                "MERCHANT_CLAIM_FRESH",
                new BigDecimal("100.00")
        );

        refund.startProcessing();

        Refund savedRefund = refundRepository.saveAndFlush(refund);

        int updated = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                savedRefund.getProcessingStartedAt().minusSeconds(1)
        );

        assertEquals(0, updated);
    }


    // ----------------------------------------------------
    // 21. DO NOT CLAIM A NON-PENDING REFUND
    // ----------------------------------------------------

    @Test
    void shouldNotClaimRefundWhenStatusDoesNotMatch() {

        Payment payment = createPayment("PAY_REFUND_022");

        Refund refund = createRefund(
                payment,
                "REFUND_CLAIM_STATUS",
                "MERCHANT_CLAIM_STATUS",
                new BigDecimal("100.00")
        );

        refund.markSuccessful("BANK_REF_CLAIM_STATUS");

        Refund savedRefund = refundRepository.saveAndFlush(refund);

        int updated = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, updated);
    }


    // ----------------------------------------------------
    // 22. CLAIM NONEXISTENT REFUND
    // ----------------------------------------------------

    @Test
    void shouldReturnZeroWhenClaimingNonExistentRefund() {

        int updated = refundRepository.claimRefund(
                Long.MAX_VALUE,
                RefundStatus.PENDING,
                LocalDateTime.now().minusMinutes(5)
        );

        assertEquals(0, updated);
    }


    // ----------------------------------------------------
    // 23. PREVENT SECOND CLAIM WHILE FIRST CLAIM IS FRESH
    // ----------------------------------------------------

    @Test
    void shouldPreventSecondClaimWhileFirstClaimIsStillFresh() {

        Payment payment = createPayment("PAY_REFUND_023");

        Refund savedRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_DOUBLE_CLAIM",
                        "MERCHANT_DOUBLE_CLAIM",
                        new BigDecimal("100.00")
                )
        );

        LocalDateTime expirationTime =
                LocalDateTime.now().minusMinutes(5);

        int firstClaim = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                expirationTime
        );

        int secondClaim = refundRepository.claimRefund(
                savedRefund.getId(),
                RefundStatus.PENDING,
                expirationTime
        );

        assertEquals(1, firstClaim);
        assertEquals(0, secondClaim);
    }


    // ----------------------------------------------------
    // 24. DUPLICATE REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateRefundId() {

        Payment payment = createPayment("PAY_REFUND_024");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_DUPLICATE_ID",
                        "MERCHANT_DUPLICATE_001",
                        new BigDecimal("100.00")
                )
        );

        Refund duplicate = createRefund(
                payment,
                "REFUND_DUPLICATE_ID",
                "MERCHANT_DUPLICATE_002",
                new BigDecimal("200.00")
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> refundRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 25. DUPLICATE MERCHANT REFUND ID FOR SAME PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateMerchantRefundIdForSamePayment() {

        Payment payment = createPayment("PAY_REFUND_025");

        refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_COMPOSITE_001",
                        "MERCHANT_REFUND_DUPLICATE",
                        new BigDecimal("100.00")
                )
        );

        Refund duplicate = createRefund(
                payment,
                "REFUND_COMPOSITE_002",
                "MERCHANT_REFUND_DUPLICATE",
                new BigDecimal("200.00")
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> refundRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 26. SAME MERCHANT REFUND ID FOR DIFFERENT PAYMENTS
    // ----------------------------------------------------

    @Test
    void shouldAllowSameMerchantRefundIdForDifferentPayments() {

        Payment payment1 = createPayment("PAY_REFUND_026_A");
        Payment payment2 = createPayment("PAY_REFUND_026_B");

        Refund refund1 = refundRepository.saveAndFlush(
                createRefund(
                        payment1,
                        "REFUND_COMPOSITE_ALLOWED_001",
                        "SAME_MERCHANT_REFUND",
                        new BigDecimal("100.00")
                )
        );

        Refund refund2 = refundRepository.saveAndFlush(
                createRefund(
                        payment2,
                        "REFUND_COMPOSITE_ALLOWED_002",
                        "SAME_MERCHANT_REFUND",
                        new BigDecimal("200.00")
                )
        );

        assertNotEquals(refund1.getId(), refund2.getId());

        assertEquals(
                payment1.getPaymentId(),
                refund1.getPaymentId()
        );

        assertEquals(
                payment2.getPaymentId(),
                refund2.getPaymentId()
        );
    }


    // ----------------------------------------------------
    // 27. CREATION TIMESTAMPS AND DEFAULT SUBMISSION FLAG
    // ----------------------------------------------------

    @Test
    void shouldPopulateCreationTimestampsAndDefaultSubmissionFlag() {

        Payment payment = createPayment("PAY_REFUND_027");

        Refund savedRefund = refundRepository.saveAndFlush(
                createRefund(
                        payment,
                        "REFUND_DEFAULTS",
                        "MERCHANT_REFUND_DEFAULTS",
                        new BigDecimal("100.00")
                )
        );

        assertNotNull(savedRefund.getCreatedAt());
        assertNotNull(savedRefund.getUpdatedAt());
        assertFalse(savedRefund.isBankSubmissionAttempted());

        entityManager.clear();

        Refund result = refundRepository
                .findByRefundId("REFUND_DEFAULTS")
                .orElseThrow();

        assertNotNull(result.getCreatedAt());
        assertNotNull(result.getUpdatedAt());
        assertFalse(result.isBankSubmissionAttempted());
    }


    // ====================================================
    // TEST DATA HELPERS
    // ====================================================

    private Payment createPayment(String paymentId) {

        CreateMerchantRequest merchantRequest =
                new CreateMerchantRequest();

        merchantRequest.setBusinessName(
                "NexuPay Refund Integration Test Merchant"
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
        paymentRequest.setCustomerName("Refund Integration Customer");
        paymentRequest.setCustomerEmail("customer@nexupay.test");
        paymentRequest.setCustomerPhone("9876543210");
        paymentRequest.setAmount(new BigDecimal("1000.00"));
        paymentRequest.setCurrency("INR");

        Payment payment = Payment.create(
                savedMerchant.getId(),
                paymentId,
                paymentRequest,
                LocalDateTime.now().plusMinutes(15)
        );

        return paymentRepository.saveAndFlush(payment);
    }


    private Refund createRefund(
            Payment payment,
            String refundId,
            String merchantRefundId,
            BigDecimal amount
    ) {

        CreateRefundRequest request = new CreateRefundRequest();

        ReflectionTestUtils.setField(
                request,
                "amount",
                amount
        );

        return Refund.create(
                refundId,
                merchantRefundId,
                payment,
                request
        );
    }
}
