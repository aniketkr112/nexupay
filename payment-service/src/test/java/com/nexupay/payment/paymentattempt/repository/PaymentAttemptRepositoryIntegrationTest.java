package com.nexupay.payment.paymentattempt.repository;

import com.nexupay.payment.bank.enums.BankFailureReason;
import com.nexupay.payment.common.enums.PaymentAttemptStatus;
import com.nexupay.payment.common.enums.PaymentMethod;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import com.nexupay.payment.payment.repository.PaymentRepository;
import com.nexupay.payment.paymentattempt.entity.PaymentAttempt;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class PaymentAttemptRepositoryIntegrationTest {

    @Autowired
    private PaymentAttemptRepository paymentAttemptRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND FIND BY ATTEMPT ID
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindAttemptByAttemptId() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_001",
                "ORDER_ATTEMPT_001"
        );

        PaymentAttempt savedAttempt = paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        "ATTEMPT_001",
                        payment,
                        1,
                        PaymentMethod.UPI
                )
        );

        PaymentAttempt result = paymentAttemptRepository
                .findByAttemptId("ATTEMPT_001")
                .orElseThrow();

        assertNotNull(savedAttempt.getId());
        assertEquals(savedAttempt.getId(), result.getId());
        assertEquals("ATTEMPT_001", result.getAttemptId());
        assertEquals(payment.getId(), result.getPayment().getId());
        assertEquals(1, result.getAttemptNumber());
        assertEquals(PaymentAttemptStatus.CREATED, result.getStatus());
        assertEquals(PaymentMethod.UPI, result.getPaymentMethod());
        assertNotNull(result.getCreatedAt());
        assertNotNull(result.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN ATTEMPT ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenAttemptIdDoesNotExist() {

        assertTrue(
                paymentAttemptRepository
                        .findByAttemptId("ATTEMPT_NOT_FOUND")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 3. PAYMENT WITHOUT ATTEMPTS
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyMaximumAttemptNumberWhenNoAttemptsExist() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_003",
                "ORDER_ATTEMPT_003"
        );

        Optional<Integer> result =
                paymentAttemptRepository.findMaxAttemptNumber(payment);

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 4. FIND MAXIMUM ATTEMPT NUMBER
    // ----------------------------------------------------

    @Test
    void shouldFindMaximumAttemptNumberForPayment() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_004",
                "ORDER_ATTEMPT_004"
        );

        saveAttempt("ATTEMPT_MAX_001", payment, 1);
        saveAttempt("ATTEMPT_MAX_002", payment, 2);
        saveAttempt("ATTEMPT_MAX_003", payment, 5);

        Optional<Integer> result =
                paymentAttemptRepository.findMaxAttemptNumber(payment);

        assertTrue(result.isPresent());
        assertEquals(5, result.get());
    }


    // ----------------------------------------------------
    // 5. MAXIMUM ATTEMPT NUMBER IS PAYMENT-SPECIFIC
    // ----------------------------------------------------

    @Test
    void shouldCalculateMaximumAttemptNumberSeparatelyForEachPayment() {

        Payment payment1 = createPayment(
                "PAY_ATTEMPT_005",
                "ORDER_ATTEMPT_005"
        );

        Payment payment2 = createPayment(
                "PAY_ATTEMPT_006",
                "ORDER_ATTEMPT_006"
        );

        saveAttempt("ATTEMPT_SCOPE_001", payment1, 1);
        saveAttempt("ATTEMPT_SCOPE_002", payment1, 4);

        saveAttempt("ATTEMPT_SCOPE_003", payment2, 1);
        saveAttempt("ATTEMPT_SCOPE_004", payment2, 2);

        assertEquals(
                Optional.of(4),
                paymentAttemptRepository.findMaxAttemptNumber(payment1)
        );

        assertEquals(
                Optional.of(2),
                paymentAttemptRepository.findMaxAttemptNumber(payment2)
        );
    }


    // ----------------------------------------------------
    // 6. FILTER BY STATUS AND CREATION TIME
    // ----------------------------------------------------

    @Test
    void shouldFindAttemptsMatchingStatusAndCreatedAtBeforeCutoff()
            throws InterruptedException {

        Payment payment = createPayment(
                "PAY_ATTEMPT_007",
                "ORDER_ATTEMPT_007"
        );

        PaymentAttempt oldCreatedAttempt = saveAttempt(
                "ATTEMPT_TIME_OLD_CREATED",
                payment,
                1
        );

        PaymentAttempt oldFailedAttempt = createAttempt(
                "ATTEMPT_TIME_OLD_FAILED",
                payment,
                2,
                PaymentMethod.CARD
        );

        oldFailedAttempt.markFailed(
                BankFailureReason.INSUFFICIENT_BALANCE
        );

        paymentAttemptRepository.saveAndFlush(oldFailedAttempt);

        Thread.sleep(30);

        LocalDateTime cutoff = LocalDateTime.now();

        Thread.sleep(30);

        PaymentAttempt newCreatedAttempt = saveAttempt(
                "ATTEMPT_TIME_NEW_CREATED",
                payment,
                3
        );

        List<PaymentAttempt> result =
                paymentAttemptRepository.findByStatusAndCreatedAtBefore(
                        PaymentAttemptStatus.CREATED,
                        cutoff,
                        PageRequest.of(0, 10)
                );

        assertEquals(1, result.size());

        assertEquals(
                oldCreatedAttempt.getAttemptId(),
                result.get(0).getAttemptId()
        );

        assertFalse(
                result.stream().anyMatch(
                        attempt -> attempt.getAttemptId().equals(
                                oldFailedAttempt.getAttemptId()
                        )
                )
        );

        assertFalse(
                result.stream().anyMatch(
                        attempt -> attempt.getAttemptId().equals(
                                newCreatedAttempt.getAttemptId()
                        )
                )
        );
    }


    // ----------------------------------------------------
    // 7. CREATED AT MUST BE STRICTLY BEFORE CUTOFF
    // ----------------------------------------------------

    @Test
    void shouldExcludeAttemptWhenCreatedAtEqualsCutoff() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_008",
                "ORDER_ATTEMPT_008"
        );

        paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        "ATTEMPT_EXACT_CUTOFF",
                        payment,
                        1,
                        PaymentMethod.UPI
                )
        );

        entityManager.clear();

        PaymentAttempt persistedAttempt =
                paymentAttemptRepository
                        .findByAttemptId("ATTEMPT_EXACT_CUTOFF")
                        .orElseThrow();

        LocalDateTime cutoff = persistedAttempt.getCreatedAt();

        List<PaymentAttempt> result =
                paymentAttemptRepository.findByStatusAndCreatedAtBefore(
                        PaymentAttemptStatus.CREATED,
                        cutoff,
                        PageRequest.of(0, 10)
                );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 8. PAGINATION LIMIT
    // ----------------------------------------------------

    @Test
    void shouldLimitQueryResultsUsingPageable() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_009",
                "ORDER_ATTEMPT_009"
        );

        saveAttempt("ATTEMPT_PAGE_001", payment, 1);
        saveAttempt("ATTEMPT_PAGE_002", payment, 2);
        saveAttempt("ATTEMPT_PAGE_003", payment, 3);

        LocalDateTime cutoff = LocalDateTime.now().plusSeconds(1);

        List<PaymentAttempt> result =
                paymentAttemptRepository.findByStatusAndCreatedAtBefore(
                        PaymentAttemptStatus.CREATED,
                        cutoff,
                        PageRequest.of(0, 2)
                );

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        attempt ->
                                attempt.getStatus() == PaymentAttemptStatus.CREATED
                )
        );
    }


    // ----------------------------------------------------
    // 9. EXISTS BY PAYMENT AND STATUS
    // ----------------------------------------------------

    @Test
    void shouldReturnTrueWhenPaymentHasAttemptWithRequestedStatus() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_010",
                "ORDER_ATTEMPT_010"
        );

        saveAttempt("ATTEMPT_EXISTS_001", payment, 1);

        assertTrue(
                paymentAttemptRepository.existsByPaymentAndStatus(
                        payment,
                        PaymentAttemptStatus.CREATED
                )
        );
    }


    // ----------------------------------------------------
    // 10. STATUS DOES NOT EXIST FOR PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldReturnFalseWhenPaymentDoesNotHaveRequestedStatus() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_011",
                "ORDER_ATTEMPT_011"
        );

        saveAttempt("ATTEMPT_EXISTS_002", payment, 1);

        assertFalse(
                paymentAttemptRepository.existsByPaymentAndStatus(
                        payment,
                        PaymentAttemptStatus.FAILED
                )
        );
    }


    // ----------------------------------------------------
    // 11. EXISTS QUERY MUST BE PAYMENT-SPECIFIC
    // ----------------------------------------------------

    @Test
    void shouldNotFindAnotherPaymentsAttempt() {

        Payment payment1 = createPayment(
                "PAY_ATTEMPT_012",
                "ORDER_ATTEMPT_012"
        );

        Payment payment2 = createPayment(
                "PAY_ATTEMPT_013",
                "ORDER_ATTEMPT_013"
        );

        PaymentAttempt attempt = createAttempt(
                "ATTEMPT_ISOLATION_001",
                payment1,
                1,
                PaymentMethod.UPI
        );

        attempt.markSuccess("BANK_REF_ISOLATION");

        paymentAttemptRepository.saveAndFlush(attempt);

        assertTrue(
                paymentAttemptRepository.existsByPaymentAndStatus(
                        payment1,
                        PaymentAttemptStatus.SUCCESS
                )
        );

        assertFalse(
                paymentAttemptRepository.existsByPaymentAndStatus(
                        payment2,
                        PaymentAttemptStatus.SUCCESS
                )
        );
    }


    // ----------------------------------------------------
    // 12. DUPLICATE ATTEMPT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateAttemptId() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_014",
                "ORDER_ATTEMPT_014"
        );

        saveAttempt("ATTEMPT_DUPLICATE_ID", payment, 1);

        PaymentAttempt duplicate = createAttempt(
                "ATTEMPT_DUPLICATE_ID",
                payment,
                2,
                PaymentMethod.CARD
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 13. DUPLICATE ATTEMPT NUMBER FOR SAME PAYMENT
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateAttemptNumberForSamePayment() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_015",
                "ORDER_ATTEMPT_015"
        );

        saveAttempt("ATTEMPT_DUPLICATE_NUMBER_001", payment, 1);

        PaymentAttempt duplicate = createAttempt(
                "ATTEMPT_DUPLICATE_NUMBER_002",
                payment,
                1,
                PaymentMethod.CARD
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 14. SAME ATTEMPT NUMBER FOR DIFFERENT PAYMENTS
    // ----------------------------------------------------

    @Test
    void shouldAllowSameAttemptNumberForDifferentPayments() {

        Payment payment1 = createPayment(
                "PAY_ATTEMPT_016",
                "ORDER_ATTEMPT_016"
        );

        Payment payment2 = createPayment(
                "PAY_ATTEMPT_017",
                "ORDER_ATTEMPT_017"
        );

        PaymentAttempt attempt1 = saveAttempt(
                "ATTEMPT_DIFFERENT_PAYMENT_001",
                payment1,
                1
        );

        PaymentAttempt attempt2 = saveAttempt(
                "ATTEMPT_DIFFERENT_PAYMENT_002",
                payment2,
                1
        );

        assertEquals(1, attempt1.getAttemptNumber());
        assertEquals(1, attempt2.getAttemptNumber());

        assertNotEquals(
                attempt1.getPayment().getId(),
                attempt2.getPayment().getId()
        );
    }


    // ----------------------------------------------------
    // 15. NONEXISTENT PAYMENT FOREIGN KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectAttemptWithNonExistentPayment() {

        Payment nonExistentPayment = entityManager.getReference(
                Payment.class,
                Long.MAX_VALUE
        );

        PaymentAttempt attempt = createAttempt(
                "ATTEMPT_INVALID_PAYMENT",
                nonExistentPayment,
                1,
                PaymentMethod.UPI
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(attempt)
        );
    }


    // ----------------------------------------------------
    // 16. NULL ATTEMPT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectAttemptWithNullAttemptId() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_018",
                "ORDER_ATTEMPT_018"
        );

        PaymentAttempt attempt = createAttempt(
                null,
                payment,
                1,
                PaymentMethod.UPI
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(attempt)
        );
    }


    // ----------------------------------------------------
    // 17. NULL PAYMENT RELATIONSHIP
    // ----------------------------------------------------

    @Test
    void shouldRejectAttemptWithNullPayment() {

        PaymentAttempt attempt = createAttempt(
                "ATTEMPT_NULL_PAYMENT",
                null,
                1,
                PaymentMethod.UPI
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(attempt)
        );
    }


    // ----------------------------------------------------
    // 18. NULL ATTEMPT NUMBER
    // ----------------------------------------------------

    @Test
    void shouldRejectAttemptWithNullAttemptNumber() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_019",
                "ORDER_ATTEMPT_019"
        );

        PaymentAttempt attempt = createAttempt(
                "ATTEMPT_NULL_NUMBER",
                payment,
                null,
                PaymentMethod.UPI
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(attempt)
        );
    }


    // ----------------------------------------------------
    // 19. NULL PAYMENT METHOD
    // ----------------------------------------------------

    @Test
    void shouldRejectAttemptWithNullPaymentMethod() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_020",
                "ORDER_ATTEMPT_020"
        );

        PaymentAttempt attempt = createAttempt(
                "ATTEMPT_NULL_METHOD",
                payment,
                1,
                null
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentAttemptRepository.saveAndFlush(attempt)
        );
    }


    // ----------------------------------------------------
    // 20. MARK ATTEMPT SUCCESSFUL
    // ----------------------------------------------------

    @Test
    void shouldPersistSuccessfulAttemptWithBankReference() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_021",
                "ORDER_ATTEMPT_021"
        );

        PaymentAttempt attempt = paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        "ATTEMPT_SUCCESS",
                        payment,
                        1,
                        PaymentMethod.UPI
                )
        );

        attempt.markSuccess("BANK_REF_SUCCESS_001");

        paymentAttemptRepository.flush();
        entityManager.clear();

        PaymentAttempt result = paymentAttemptRepository
                .findByAttemptId("ATTEMPT_SUCCESS")
                .orElseThrow();

        assertEquals(PaymentAttemptStatus.SUCCESS, result.getStatus());
        assertEquals("BANK_REF_SUCCESS_001", result.getBankReferenceId());
        assertNull(result.getFailureReason());
    }


    // ----------------------------------------------------
    // 21. MARK ATTEMPT FAILED
    // ----------------------------------------------------

    @Test
    void shouldPersistFailedAttemptWithFailureReason() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_022",
                "ORDER_ATTEMPT_022"
        );

        PaymentAttempt attempt = paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        "ATTEMPT_FAILED",
                        payment,
                        1,
                        PaymentMethod.CARD
                )
        );

        attempt.markFailed(BankFailureReason.INSUFFICIENT_BALANCE);

        paymentAttemptRepository.flush();
        entityManager.clear();

        PaymentAttempt result = paymentAttemptRepository
                .findByAttemptId("ATTEMPT_FAILED")
                .orElseThrow();

        assertEquals(PaymentAttemptStatus.FAILED, result.getStatus());

        assertEquals(
                BankFailureReason.INSUFFICIENT_BALANCE,
                result.getFailureReason()
        );

        assertNull(result.getBankReferenceId());
    }


    // ----------------------------------------------------
    // 22. MARK ATTEMPT UNKNOWN
    // ----------------------------------------------------

    @Test
    void shouldPersistUnknownAttemptWithFailureReason() {

        Payment payment = createPayment(
                "PAY_ATTEMPT_023",
                "ORDER_ATTEMPT_023"
        );

        PaymentAttempt attempt = paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        "ATTEMPT_UNKNOWN",
                        payment,
                        1,
                        PaymentMethod.NET_BANKING
                )
        );

        attempt.markUnknown(BankFailureReason.NETWORK_ERROR);

        paymentAttemptRepository.flush();
        entityManager.clear();

        PaymentAttempt result = paymentAttemptRepository
                .findByAttemptId("ATTEMPT_UNKNOWN")
                .orElseThrow();

        assertEquals(PaymentAttemptStatus.CREATED, result.getStatus());

        assertEquals(
                BankFailureReason.NETWORK_ERROR,
                result.getFailureReason()
        );

        assertNull(result.getBankReferenceId());
    }


    // ====================================================
    // TEST DATA HELPERS
    // ====================================================

    private Merchant createMerchant(
            String merchantId,
            String email
    ) {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("NexuPay Integration Test Merchant");
        request.setEmail(email);
        request.setPhone("9876543210");

        Merchant merchant = Merchant.create(merchantId, request);

        return merchantRepository.saveAndFlush(merchant);
    }


    private Payment createPayment(
            String paymentId,
            String merchantOrderId
    ) {

        Merchant merchant = createMerchant(
                "MERCHANT_" + paymentId,
                paymentId.toLowerCase() + "@nexupay.test"
        );

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId(merchantOrderId);
        request.setCustomerName("Integration Test Customer");
        request.setCustomerEmail("customer@nexupay.test");
        request.setCustomerPhone("9876543210");
        request.setAmount(new BigDecimal("100.00"));
        request.setCurrency("INR");

        Payment payment = Payment.create(
                merchant.getId(),
                paymentId,
                request,
                LocalDateTime.now().plusMinutes(15)
        );

        return paymentRepository.saveAndFlush(payment);
    }


    private PaymentAttempt createAttempt(
            String attemptId,
            Payment payment,
            Integer attemptNumber,
            PaymentMethod paymentMethod
    ) {

        return new PaymentAttempt(
                attemptId,
                payment,
                attemptNumber,
                paymentMethod
        );
    }


    private PaymentAttempt saveAttempt(
            String attemptId,
            Payment payment,
            Integer attemptNumber
    ) {

        return paymentAttemptRepository.saveAndFlush(
                createAttempt(
                        attemptId,
                        payment,
                        attemptNumber,
                        PaymentMethod.UPI
                )
        );
    }
}