package com.nexupay.payment.payment.repository;

import com.nexupay.payment.common.enums.PaymentStatus;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.payment.dto.request.PaymentRequest;
import com.nexupay.payment.payment.entity.Payment;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentRepositoryIntegrationTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. FIND BY MERCHANT ID AND MERCHANT ORDER ID
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindPaymentByMerchantIdAndMerchantOrderId() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_001",
                "repo001@nexupay.test"
        );

        Payment payment = createPayment(
                merchant.getId(),
                "PAY_REPO_001",
                "ORDER_REPO_001"
        );

        Payment savedPayment = paymentRepository.saveAndFlush(payment);

        Payment result = paymentRepository
                .findByMerchantIdAndMerchantOrderId(
                        merchant.getId(),
                        "ORDER_REPO_001"
                )
                .orElseThrow();

        assertEquals(savedPayment.getId(), result.getId());
        assertEquals(merchant.getId(), result.getMerchantId());
        assertEquals("PAY_REPO_001", result.getPaymentId());
        assertEquals("ORDER_REPO_001", result.getMerchantOrderId());
        assertEquals(new BigDecimal("100.00"), result.getAmount());
        assertEquals("INR", result.getCurrency());
        assertNotNull(result.getCreatedAt());
        assertNotNull(result.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 2. DUPLICATE ORDER ID FOR THE SAME MERCHANT
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateMerchantOrderIdForSameMerchant() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_002",
                "repo002@nexupay.test"
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant.getId(),
                        "PAY_REPO_002",
                        "ORDER_DUPLICATE"
                )
        );

        Payment duplicatePayment = createPayment(
                merchant.getId(),
                "PAY_REPO_003",
                "ORDER_DUPLICATE"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(duplicatePayment)
        );
    }


    // ----------------------------------------------------
    // 3. SAME ORDER ID FOR DIFFERENT MERCHANTS
    // ----------------------------------------------------

    @Test
    void shouldAllowSameMerchantOrderIdForDifferentMerchants() {

        Merchant merchant1 = createMerchant(
                "MERCHANT_REPO_003",
                "repo003@nexupay.test"
        );

        Merchant merchant2 = createMerchant(
                "MERCHANT_REPO_004",
                "repo004@nexupay.test"
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant1.getId(),
                        "PAY_REPO_004",
                        "ORDER_SHARED"
                )
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant2.getId(),
                        "PAY_REPO_005",
                        "ORDER_SHARED"
                )
        );

        Payment result1 = paymentRepository
                .findByMerchantIdAndMerchantOrderId(
                        merchant1.getId(),
                        "ORDER_SHARED"
                )
                .orElseThrow();

        Payment result2 = paymentRepository
                .findByMerchantIdAndMerchantOrderId(
                        merchant2.getId(),
                        "ORDER_SHARED"
                )
                .orElseThrow();

        assertNotEquals(result1.getId(), result2.getId());
        assertEquals(merchant1.getId(), result1.getMerchantId());
        assertEquals(merchant2.getId(), result2.getMerchantId());
    }


    // ----------------------------------------------------
    // 4. FIND BY PAYMENT ID
    // ----------------------------------------------------

    @Test
    void shouldFindPaymentByPaymentId() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_005",
                "repo005@nexupay.test"
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant.getId(),
                        "PAY_REPO_LOOKUP",
                        "ORDER_LOOKUP"
                )
        );

        Payment result = paymentRepository
                .findByPaymentId("PAY_REPO_LOOKUP")
                .orElseThrow();

        assertEquals("PAY_REPO_LOOKUP", result.getPaymentId());
        assertEquals("ORDER_LOOKUP", result.getMerchantOrderId());
        assertEquals(merchant.getId(), result.getMerchantId());
    }


    // ----------------------------------------------------
    // 5. UNKNOWN PAYMENT ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenPaymentIdDoesNotExist() {

        assertTrue(
                paymentRepository
                        .findByPaymentId("PAY_DOES_NOT_EXIST")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 6. UNKNOWN MERCHANT AND ORDER ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenMerchantOrderCombinationDoesNotExist() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_006",
                "repo006@nexupay.test"
        );

        assertTrue(
                paymentRepository
                        .findByMerchantIdAndMerchantOrderId(
                                merchant.getId(),
                                "UNKNOWN_ORDER"
                        )
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 7. DUPLICATE PAYMENT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicatePaymentId() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_007",
                "repo007@nexupay.test"
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant.getId(),
                        "PAY_DUPLICATE_ID",
                        "ORDER_REPO_007"
                )
        );

        Payment duplicatePayment = createPayment(
                merchant.getId(),
                "PAY_DUPLICATE_ID",
                "ORDER_REPO_008"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(duplicatePayment)
        );
    }


    // ----------------------------------------------------
    // 8. INVALID MERCHANT FOREIGN KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectPaymentWithNonExistentMerchantId() {

        Long nonExistentMerchantId = Long.MAX_VALUE;

        assertFalse(merchantRepository.existsById(nonExistentMerchantId));

        Payment payment = createPayment(
                nonExistentMerchantId,
                "PAY_INVALID_MERCHANT",
                "ORDER_INVALID_MERCHANT"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(payment)
        );
    }


    // ----------------------------------------------------
    // 9. NULL REQUIRED FIELD
    // ----------------------------------------------------

    @Test
    void shouldRejectPaymentWhenAmountIsNull() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_009",
                "repo009@nexupay.test"
        );

        Payment payment = createPayment(
                merchant.getId(),
                "PAY_NULL_AMOUNT",
                "ORDER_NULL_AMOUNT",
                null
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(payment)
        );
    }


    // ----------------------------------------------------
    // 10. AMOUNT PRECISION AND SCALE
    // ----------------------------------------------------

    @Test
    void shouldPersistPaymentAmountWithCorrectPrecisionAndScale() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_010",
                "repo010@nexupay.test"
        );

        BigDecimal expectedAmount =
                new BigDecimal("12345678901234567.89");

        Payment payment = createPayment(
                merchant.getId(),
                "PAY_AMOUNT_PRECISION",
                "ORDER_AMOUNT_PRECISION",
                expectedAmount
        );

        paymentRepository.saveAndFlush(payment);

        Payment result = paymentRepository
                .findByPaymentId("PAY_AMOUNT_PRECISION")
                .orElseThrow();

        assertEquals(0, expectedAmount.compareTo(result.getAmount()));
        assertEquals(2, result.getAmount().scale());
    }


    // ----------------------------------------------------
    // 11. CREATION TIMESTAMPS
    // ----------------------------------------------------

    @Test
    void shouldPopulateCreatedAtAndUpdatedAtWhenPaymentIsSaved() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_011",
                "repo011@nexupay.test"
        );

        Payment payment = createPayment(
                merchant.getId(),
                "PAY_TIMESTAMP",
                "ORDER_TIMESTAMP"
        );

        Payment savedPayment = paymentRepository.saveAndFlush(payment);

        assertNotNull(savedPayment.getCreatedAt());
        assertNotNull(savedPayment.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 12. UPDATE TIMESTAMP
    // ----------------------------------------------------

    @Test
    void shouldUpdateUpdatedAtWhenPaymentIsModified()
            throws InterruptedException {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_012",
                "repo012@nexupay.test"
        );

        Payment payment = paymentRepository.saveAndFlush(
                createPayment(
                        merchant.getId(),
                        "PAY_UPDATE_TIMESTAMP",
                        "ORDER_UPDATE_TIMESTAMP"
                )
        );

        LocalDateTime originalUpdatedAt = payment.getUpdatedAt();

        Thread.sleep(20);

        payment.markSuccessful();

        paymentRepository.flush();

        entityManager.clear();

        Payment updatedPayment = paymentRepository
                .findByPaymentId("PAY_UPDATE_TIMESTAMP")
                .orElseThrow();

        assertTrue(updatedPayment.getUpdatedAt().isAfter(originalUpdatedAt));
        assertEquals(PaymentStatus.SUCCESS, updatedPayment.getStatus());
    }


    // ----------------------------------------------------
    // 13. FIND BY PAYMENT ID WITH PESSIMISTIC WRITE LOCK
    // ----------------------------------------------------

    @Test
    void shouldFindPaymentByPaymentIdForUpdate() {

        Merchant merchant = createMerchant(
                "MERCHANT_REPO_013",
                "repo013@nexupay.test"
        );

        paymentRepository.saveAndFlush(
                createPayment(
                        merchant.getId(),
                        "PAY_FOR_UPDATE",
                        "ORDER_FOR_UPDATE"
                )
        );

        Payment result = paymentRepository
                .findByPaymentIdForUpdate("PAY_FOR_UPDATE")
                .orElseThrow();

        assertEquals("PAY_FOR_UPDATE", result.getPaymentId());
    }


    // ----------------------------------------------------
    // 14. CONCURRENT PESSIMISTIC LOCK BEHAVIOR
    // ----------------------------------------------------

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldBlockSecondTransactionUntilFirstTransactionReleasesLock()
            throws Exception {

        String suffix = UUID.randomUUID().toString().replace("-", "");

        String merchantId = "MERCHANT_LOCK_" + suffix;
        String merchantEmail = "lock_" + suffix + "@nexupay.test";

        String paymentId = "PAY_LOCK_" + suffix;
        String orderId = "ORDER_LOCK_" + suffix;

        // Create and commit the test payment before starting
        // the two independent transactions.

        Long savedPaymentId = new TransactionTemplate(transactionManager)
                .execute(status -> {

                    Merchant merchant = createMerchant(
                            merchantId,
                            merchantEmail
                    );

                    Payment payment = paymentRepository.saveAndFlush(
                            createPayment(
                                    merchant.getId(),
                                    paymentId,
                                    orderId
                            )
                    );

                    return payment.getId();
                });

        assertNotNull(savedPaymentId);

        CountDownLatch firstLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseFirstLock = new CountDownLatch(1);
        CountDownLatch secondAttemptingQuery = new CountDownLatch(1);
        CountDownLatch secondCompleted = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {

            // Transaction A:
            // Acquires the payment row lock and holds it.

            Future<?> firstTransaction = executor.submit(() -> {

                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status -> {

                            paymentRepository
                                    .findByPaymentIdForUpdate(paymentId)
                                    .orElseThrow();

                            firstLockAcquired.countDown();

                            awaitLatch(releaseFirstLock);
                        });
            });

            assertTrue(
                    firstLockAcquired.await(5, TimeUnit.SECONDS),
                    "First transaction did not acquire the payment lock"
            );


            // Transaction B:
            // Attempts to acquire the same payment row lock.

            Future<?> secondTransaction = executor.submit(() -> {

                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status -> {

                            secondAttemptingQuery.countDown();

                            paymentRepository
                                    .findByPaymentIdForUpdate(paymentId)
                                    .orElseThrow();
                        });

                secondCompleted.countDown();
            });

            assertTrue(
                    secondAttemptingQuery.await(5, TimeUnit.SECONDS),
                    "Second transaction did not start its lock query"
            );

            // Transaction B should not finish while Transaction A
            // is still holding the pessimistic write lock.

            assertFalse(
                    secondCompleted.await(300, TimeUnit.MILLISECONDS),
                    "Second transaction completed while the first transaction still held the lock"
            );

            // Release Transaction A.
            releaseFirstLock.countDown();

            // Both transactions should now complete.

            firstTransaction.get(5, TimeUnit.SECONDS);
            secondTransaction.get(5, TimeUnit.SECONDS);

            assertTrue(secondCompleted.getCount() == 0);

        } finally {

            // Always release the first transaction, even when
            // an assertion fails.

            releaseFirstLock.countDown();
            executor.shutdownNow();
        }
    }


    // ====================================================
    // TEST DATA HELPERS
    // ====================================================

    private Merchant createMerchant(String merchantId, String email) {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("NexuPay Integration Test Merchant");
        request.setEmail(email);
        request.setPhone("9876543210");

        Merchant merchant = Merchant.create(merchantId, request);

        return merchantRepository.saveAndFlush(merchant);
    }


    private Payment createPayment(
            Long merchantId,
            String paymentId,
            String merchantOrderId
    ) {

        return createPayment(
                merchantId,
                paymentId,
                merchantOrderId,
                new BigDecimal("100.00")
        );
    }


    private Payment createPayment(
            Long merchantId,
            String paymentId,
            String merchantOrderId,
            BigDecimal amount
    ) {

        PaymentRequest request = new PaymentRequest();

        request.setMerchantOrderId(merchantOrderId);
        request.setCustomerName("Integration Test Customer");
        request.setCustomerEmail("customer@nexupay.test");
        request.setCustomerPhone("9876543210");
        request.setAmount(amount);
        request.setCurrency("INR");

        return Payment.create(
                merchantId,
                paymentId,
                request,
                LocalDateTime.now().plusMinutes(15)
        );
    }


    private void awaitLatch(CountDownLatch latch) {

        try {

            boolean released = latch.await(10, TimeUnit.SECONDS);

            if (!released) {
                throw new IllegalStateException(
                        "Timed out while waiting for the transaction lock to be released"
                );
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Transaction thread was interrupted",
                    exception
            );
        }
    }
}