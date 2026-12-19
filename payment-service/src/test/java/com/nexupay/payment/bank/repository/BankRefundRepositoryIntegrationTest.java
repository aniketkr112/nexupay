
package com.nexupay.payment.bank.repository;

import com.nexupay.payment.bank.dto.BankRefundRequest;
import com.nexupay.payment.bank.entity.BankRefund;
import com.nexupay.payment.bank.enums.BankRefundStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class BankRefundRepositoryIntegrationTest {

    @Autowired
    private BankRefundRepository bankRefundRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND FIND BY REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindBankRefundByRefundId() {

        BankRefund savedRefund = bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_BANK_001",
                        "PAYMENT_BANK_001",
                        "BANK_REF_001",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        BankRefund result = bankRefundRepository
                .findByRefundId("REFUND_BANK_001")
                .orElseThrow();

        assertNotNull(savedRefund.getId());
        assertEquals(savedRefund.getId(), result.getId());
        assertEquals("REFUND_BANK_001", result.getRefundId());
        assertEquals("PAYMENT_BANK_001", result.getPaymentId());
        assertEquals("BANK_REF_001", result.getBankReferenceId());
        assertEquals(new BigDecimal("100.00"), result.getAmount());
        assertEquals("INR", result.getCurrency());
        assertEquals(BankRefundStatus.SUCCESS, result.getStatus());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenRefundIdDoesNotExist() {

        Optional<BankRefund> result =
                bankRefundRepository.findByRefundId(
                        "REFUND_DOES_NOT_EXIST"
                );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 3. SUCCESS AND FAILED STATUS PERSISTENCE
    // ----------------------------------------------------

    @Test
    void shouldPersistOnlyDatabaseSupportedBankRefundStatuses() {

        bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_STATUS_SUCCESS",
                        "PAYMENT_STATUS_SUCCESS",
                        "BANK_REF_STATUS_SUCCESS",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_STATUS_FAILED",
                        "PAYMENT_STATUS_FAILED",
                        "BANK_REF_STATUS_FAILED",
                        new BigDecimal("200.00"),
                        BankRefundStatus.FAILED
                )
        );

        entityManager.clear();

        BankRefund successResult = bankRefundRepository
                .findByRefundId("REFUND_STATUS_SUCCESS")
                .orElseThrow();

        BankRefund failedResult = bankRefundRepository
                .findByRefundId("REFUND_STATUS_FAILED")
                .orElseThrow();

        assertEquals(BankRefundStatus.SUCCESS, successResult.getStatus());
        assertEquals(BankRefundStatus.FAILED, failedResult.getStatus());

        // Java enum contains NOT_FOUND, but V3 migration
        // permits only SUCCESS and FAILED.

        BankRefund unsupportedStatus = createBankRefund(
                "REFUND_STATUS_NOT_FOUND",
                "PAYMENT_STATUS_NOT_FOUND",
                "BANK_REF_STATUS_NOT_FOUND",
                new BigDecimal("300.00"),
                BankRefundStatus.NOT_FOUND
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(unsupportedStatus)
        );
    }


    // ----------------------------------------------------
    // 4. DUPLICATE REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateRefundId() {

        bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_DUPLICATE_ID",
                        "PAYMENT_DUPLICATE_001",
                        "BANK_REF_DUPLICATE_001",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        BankRefund duplicate = createBankRefund(
                "REFUND_DUPLICATE_ID",
                "PAYMENT_DUPLICATE_002",
                "BANK_REF_DUPLICATE_002",
                new BigDecimal("200.00"),
                BankRefundStatus.FAILED
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 5. DUPLICATE BANK REFERENCE ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateBankReferenceId() {

        bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_BANK_REF_001",
                        "PAYMENT_BANK_REF_001",
                        "DUPLICATE_BANK_REFERENCE",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        BankRefund duplicate = createBankRefund(
                "REFUND_BANK_REF_002",
                "PAYMENT_BANK_REF_002",
                "DUPLICATE_BANK_REFERENCE",
                new BigDecimal("200.00"),
                BankRefundStatus.FAILED
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 6. NULL REFUND ID
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullRefundId() {

        BankRefund refund = createBankRefund(
                null,
                "PAYMENT_NULL_REFUND_ID",
                "BANK_REF_NULL_REFUND_ID",
                new BigDecimal("100.00"),
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 7. NULL PAYMENT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullPaymentId() {

        BankRefund refund = createBankRefund(
                "REFUND_NULL_PAYMENT_ID",
                null,
                "BANK_REF_NULL_PAYMENT_ID",
                new BigDecimal("100.00"),
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 8. NULL AMOUNT
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullAmount() {

        BankRefund refund = createBankRefund(
                "REFUND_NULL_AMOUNT",
                "PAYMENT_NULL_AMOUNT",
                "BANK_REF_NULL_AMOUNT",
                null,
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 9. NULL CURRENCY
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullCurrency() {

        BankRefund refund = createBankRefund(
                "REFUND_NULL_CURRENCY",
                "PAYMENT_NULL_CURRENCY",
                "BANK_REF_NULL_CURRENCY",
                new BigDecimal("100.00"),
                BankRefundStatus.SUCCESS,
                null
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 10. NULL BANK REFERENCE ID
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullBankReferenceId() {

        BankRefund refund = createBankRefund(
                "REFUND_NULL_BANK_REF",
                "PAYMENT_NULL_BANK_REF",
                null,
                new BigDecimal("100.00"),
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 11. NULL STATUS
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNullStatus() {

        BankRefund refund = createBankRefund(
                "REFUND_NULL_STATUS",
                "PAYMENT_NULL_STATUS",
                "BANK_REF_NULL_STATUS",
                new BigDecimal("100.00"),
                null
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 12. ZERO AMOUNT
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithZeroAmount() {

        BankRefund refund = createBankRefund(
                "REFUND_ZERO_AMOUNT",
                "PAYMENT_ZERO_AMOUNT",
                "BANK_REF_ZERO_AMOUNT",
                BigDecimal.ZERO,
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 13. NEGATIVE AMOUNT
    // ----------------------------------------------------

    @Test
    void shouldRejectBankRefundWithNegativeAmount() {

        BankRefund refund = createBankRefund(
                "REFUND_NEGATIVE_AMOUNT",
                "PAYMENT_NEGATIVE_AMOUNT",
                "BANK_REF_NEGATIVE_AMOUNT",
                new BigDecimal("-100.00"),
                BankRefundStatus.SUCCESS
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ----------------------------------------------------
    // 14. AMOUNT PRECISION AND SCALE
    // ----------------------------------------------------

    @Test
    void shouldPersistAmountWithCorrectPrecisionAndScale() {

        BigDecimal expectedAmount =
                new BigDecimal("12345678901234567.89");

        BankRefund savedRefund = bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_PRECISION",
                        "PAYMENT_PRECISION",
                        "BANK_REF_PRECISION",
                        expectedAmount,
                        BankRefundStatus.SUCCESS
                )
        );

        entityManager.clear();

        BankRefund result = bankRefundRepository
                .findByRefundId("REFUND_PRECISION")
                .orElseThrow();

        assertEquals(savedRefund.getId(), result.getId());
        assertEquals(0, expectedAmount.compareTo(result.getAmount()));
        assertEquals(2, result.getAmount().scale());
    }


    // ----------------------------------------------------
    // 15. CREATION TIMESTAMPS
    // ----------------------------------------------------

    @Test
    void shouldPopulateCreatedAtAndUpdatedAtWhenRefundIsSaved() {

        BankRefund savedRefund = bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_TIMESTAMP",
                        "PAYMENT_TIMESTAMP",
                        "BANK_REF_TIMESTAMP",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        assertNotNull(savedRefund.getCreatedAt());
        assertNotNull(savedRefund.getUpdatedAt());

        entityManager.clear();

        BankRefund result = bankRefundRepository
                .findByRefundId("REFUND_TIMESTAMP")
                .orElseThrow();

        assertNotNull(result.getCreatedAt());
        assertNotNull(result.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 16. SAME PAYMENT ID FOR DIFFERENT REFUNDS
    // ----------------------------------------------------

    @Test
    void shouldAllowMultipleRefundsForSamePaymentId() {

        String paymentId = "PAYMENT_MULTIPLE_REFUNDS";

        BankRefund refund1 = bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_MULTIPLE_001",
                        paymentId,
                        "BANK_REF_MULTIPLE_001",
                        new BigDecimal("100.00"),
                        BankRefundStatus.SUCCESS
                )
        );

        BankRefund refund2 = bankRefundRepository.saveAndFlush(
                createBankRefund(
                        "REFUND_MULTIPLE_002",
                        paymentId,
                        "BANK_REF_MULTIPLE_002",
                        new BigDecimal("200.00"),
                        BankRefundStatus.FAILED
                )
        );

        assertNotEquals(refund1.getId(), refund2.getId());
        assertEquals(paymentId, refund1.getPaymentId());
        assertEquals(paymentId, refund2.getPaymentId());
    }


    // ----------------------------------------------------
    // 17. CURRENCY LENGTH CONSTRAINT
    // ----------------------------------------------------

    @Test
    void shouldRejectCurrencyLongerThanThreeCharacters() {

        BankRefund refund = createBankRefund(
                "REFUND_INVALID_CURRENCY",
                "PAYMENT_INVALID_CURRENCY",
                "BANK_REF_INVALID_CURRENCY",
                new BigDecimal("100.00"),
                BankRefundStatus.SUCCESS,
                "INRU"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> bankRefundRepository.saveAndFlush(refund)
        );
    }


    // ====================================================
    // TEST DATA HELPERS
    // ====================================================

    private BankRefund createBankRefund(
            String refundId,
            String paymentId,
            String bankReferenceId,
            BigDecimal amount,
            BankRefundStatus status
    ) {

        return createBankRefund(
                refundId,
                paymentId,
                bankReferenceId,
                amount,
                status,
                "INR"
        );
    }


    private BankRefund createBankRefund(
            String refundId,
            String paymentId,
            String bankReferenceId,
            BigDecimal amount,
            BankRefundStatus status,
            String currency
    ) {

        BankRefundRequest request = new BankRefundRequest(
                refundId,
                paymentId,
                amount,
                currency
        );

        return BankRefund.create(
                request,
                bankReferenceId,
                status
        );
    }
}
