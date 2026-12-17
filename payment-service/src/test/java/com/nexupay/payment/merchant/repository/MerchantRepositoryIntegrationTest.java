package com.nexupay.payment.merchant.repository;

import com.nexupay.payment.common.enums.MerchantStatus;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class MerchantRepositoryIntegrationTest {

    @Autowired
    private MerchantRepository merchantRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. SAVE AND FIND BY MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldSaveAndFindMerchantByMerchantId() {

        Merchant merchant = createMerchant(
                "MERCHANT_TEST_001",
                "merchant001@nexupay.test",
                "NexuPay Test Business",
                "9876543210"
        );

        Merchant savedMerchant = merchantRepository.saveAndFlush(merchant);

        Merchant result = merchantRepository
                .findByMerchantId("MERCHANT_TEST_001")
                .orElseThrow();

        assertNotNull(savedMerchant.getId());
        assertEquals(savedMerchant.getId(), result.getId());
        assertEquals("MERCHANT_TEST_001", result.getMerchantId());
        assertEquals("merchant001@nexupay.test", result.getEmail());
        assertEquals("NexuPay Test Business", result.getBusinessName());
        assertEquals("9876543210", result.getPhone());
        assertEquals(MerchantStatus.ACTIVE, result.getStatus());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenMerchantIdDoesNotExist() {

        assertTrue(
                merchantRepository
                        .findByMerchantId("MERCHANT_NOT_FOUND")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 3. FIND BY EMAIL
    // ----------------------------------------------------

    @Test
    void shouldFindMerchantByEmail() {

        merchantRepository.saveAndFlush(
                createMerchant(
                        "MERCHANT_TEST_002",
                        "merchant002@nexupay.test",
                        "Merchant Two",
                        "9876543211"
                )
        );

        Merchant result = merchantRepository
                .findByEmail("merchant002@nexupay.test")
                .orElseThrow();

        assertEquals("MERCHANT_TEST_002", result.getMerchantId());
        assertEquals("merchant002@nexupay.test", result.getEmail());
        assertEquals("Merchant Two", result.getBusinessName());
    }


    // ----------------------------------------------------
    // 4. UNKNOWN EMAIL
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenEmailDoesNotExist() {

        assertTrue(
                merchantRepository
                        .findByEmail("unknown@nexupay.test")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 5. FIND BY DATABASE ID
    // ----------------------------------------------------

    @Test
    void shouldFindMerchantByDatabaseId() {

        Merchant savedMerchant = merchantRepository.saveAndFlush(
                createMerchant(
                        "MERCHANT_TEST_003",
                        "merchant003@nexupay.test",
                        "Merchant Three",
                        "9876543212"
                )
        );

        Merchant result = merchantRepository
                .findById(savedMerchant.getId())
                .orElseThrow();

        assertEquals(savedMerchant.getId(), result.getId());
        assertEquals("MERCHANT_TEST_003", result.getMerchantId());
    }


    // ----------------------------------------------------
    // 6. UNKNOWN DATABASE ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenDatabaseIdDoesNotExist() {

        assertTrue(
                merchantRepository
                        .findById(Long.MAX_VALUE)
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 7. DUPLICATE MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateMerchantId() {

        merchantRepository.saveAndFlush(
                createMerchant(
                        "MERCHANT_DUPLICATE_ID",
                        "first_duplicate@nexupay.test",
                        "First Merchant",
                        "9876543213"
                )
        );

        Merchant duplicateMerchant = createMerchant(
                "MERCHANT_DUPLICATE_ID",
                "second_duplicate@nexupay.test",
                "Second Merchant",
                "9876543214"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> merchantRepository.saveAndFlush(duplicateMerchant)
        );
    }


    // ----------------------------------------------------
    // 8. DUPLICATE EMAIL
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateEmail() {

        merchantRepository.saveAndFlush(
                createMerchant(
                        "MERCHANT_EMAIL_001",
                        "duplicate_email@nexupay.test",
                        "First Merchant",
                        "9876543215"
                )
        );

        Merchant duplicateMerchant = createMerchant(
                "MERCHANT_EMAIL_002",
                "duplicate_email@nexupay.test",
                "Second Merchant",
                "9876543216"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> merchantRepository.saveAndFlush(duplicateMerchant)
        );
    }


    // ----------------------------------------------------
    // 9. NULL PHONE IS ALLOWED BY DATABASE
    // ----------------------------------------------------

    @Test
    void shouldAllowMerchantWithNullPhone() {

        Merchant merchant = createMerchant(
                "MERCHANT_NULL_PHONE",
                "nullphone@nexupay.test",
                "Merchant Without Phone",
                null
        );

        Merchant savedMerchant = merchantRepository.saveAndFlush(merchant);

        entityManager.clear();

        Merchant result = merchantRepository
                .findById(savedMerchant.getId())
                .orElseThrow();

        assertNull(result.getPhone());
        assertEquals("MERCHANT_NULL_PHONE", result.getMerchantId());
    }


    // ----------------------------------------------------
    // 10. CREATION TIMESTAMPS
    // ----------------------------------------------------

    @Test
    void shouldPopulateCreatedAtAndUpdatedAtWhenMerchantIsSaved() {

        Merchant merchant = createMerchant(
                "MERCHANT_TIMESTAMP_001",
                "timestamp001@nexupay.test",
                "Timestamp Merchant",
                "9876543217"
        );

        Merchant savedMerchant = merchantRepository.saveAndFlush(merchant);

        assertNotNull(savedMerchant.getCreatedAt());
        assertNotNull(savedMerchant.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 11. UPDATE WEBHOOK URL AND UPDATED TIMESTAMP
    // ----------------------------------------------------

    @Test
    void shouldUpdateWebhookUrlAndUpdatedAt() throws InterruptedException {

        Merchant savedMerchant = merchantRepository.saveAndFlush(
                createMerchant(
                        "MERCHANT_WEBHOOK_001",
                        "webhook001@nexupay.test",
                        "Webhook Merchant",
                        "9876543218"
                )
        );

        LocalDateTime originalUpdatedAt = savedMerchant.getUpdatedAt();

        Thread.sleep(20);

        savedMerchant.updateWebhookUrl(
                "https://merchant.example.com/webhooks"
        );

        merchantRepository.flush();

        entityManager.clear();

        Merchant updatedMerchant = merchantRepository
                .findById(savedMerchant.getId())
                .orElseThrow();

        assertEquals(
                "https://merchant.example.com/webhooks",
                updatedMerchant.getWebhookUrl()
        );

        assertTrue(
                updatedMerchant.getUpdatedAt().isAfter(originalUpdatedAt),
                "updatedAt should change after updating the merchant"
        );
    }


    // ----------------------------------------------------
    // 12. NULL MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldRejectMerchantWithNullMerchantId() {

        Merchant merchant = createMerchant(
                null,
                "nullmerchantid@nexupay.test",
                "Merchant Without ID",
                "9876543219"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> merchantRepository.saveAndFlush(merchant)
        );
    }


    // ----------------------------------------------------
    // 13. NULL BUSINESS NAME
    // ----------------------------------------------------

    @Test
    void shouldRejectMerchantWithNullBusinessName() {

        Merchant merchant = createMerchant(
                "MERCHANT_NULL_NAME",
                "nullname@nexupay.test",
                null,
                "9876543220"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> merchantRepository.saveAndFlush(merchant)
        );
    }


    // ----------------------------------------------------
    // 14. NULL EMAIL
    // ----------------------------------------------------

    @Test
    void shouldRejectMerchantWithNullEmail() {

        Merchant merchant = createMerchant(
                "MERCHANT_NULL_EMAIL",
                null,
                "Merchant Without Email",
                "9876543221"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> merchantRepository.saveAndFlush(merchant)
        );
    }


    // ====================================================
    // TEST DATA HELPER
    // ====================================================

    private Merchant createMerchant(
            String merchantId,
            String email,
            String businessName,
            String phone
    ) {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName(businessName);
        request.setEmail(email);
        request.setPhone(phone);

        return Merchant.create(merchantId, request);
    }
}