package com.nexupay.payment.credential.repository;

import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.credential.entity.ApiCredential;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class ApiCredentialRepositoryIntegrationTest {

    @Autowired
    private ApiCredentialRepository apiCredentialRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @PersistenceContext
    private EntityManager entityManager;


    // ----------------------------------------------------
    // 1. FIND BY API KEY
    // ----------------------------------------------------

    @Test
    void shouldFindCredentialByApiKey() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_001",
                "merchantcred001@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_001",
                        "Initial credential",
                        "pk_test_credential_001",
                        "hash_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        ApiCredential result = apiCredentialRepository
                .findByApiKey("pk_test_credential_001")
                .orElseThrow();

        assertEquals("CRED_001", result.getCredentialId());
        assertEquals("pk_test_credential_001", result.getApiKey());
        assertEquals(merchant.getId(), result.getMerchant().getId());
        assertEquals(CredentialStatus.ACTIVE, result.getStatus());
    }


    // ----------------------------------------------------
    // 2. UNKNOWN API KEY
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenApiKeyDoesNotExist() {

        assertTrue(
                apiCredentialRepository
                        .findByApiKey("pk_test_unknown")
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 3. FIND BY CREDENTIAL ID AND MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldFindCredentialByCredentialIdAndMerchantId() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_002",
                "merchantcred002@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_002",
                        "Production API",
                        "pk_live_credential_002",
                        "hash_002",
                        Environment.PRODUCTION,
                        CredentialStatus.ACTIVE
                )
        );

        ApiCredential result = apiCredentialRepository
                .findByCredentialIdAndMerchantId(
                        "CRED_002",
                        merchant.getId()
                )
                .orElseThrow();

        assertEquals("CRED_002", result.getCredentialId());
        assertEquals(merchant.getId(), result.getMerchant().getId());
    }


    // ----------------------------------------------------
    // 4. WRONG MERCHANT ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenCredentialBelongsToAnotherMerchant() {

        Merchant merchant1 = createMerchant(
                "MERCHANT_CRED_003",
                "merchantcred003@nexupay.test"
        );

        Merchant merchant2 = createMerchant(
                "MERCHANT_CRED_004",
                "merchantcred004@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant1,
                        "CRED_003",
                        "Merchant One Credential",
                        "pk_test_credential_003",
                        "hash_003",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        assertTrue(
                apiCredentialRepository
                        .findByCredentialIdAndMerchantId(
                                "CRED_003",
                                merchant2.getId()
                        )
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 5. UNKNOWN CREDENTIAL ID
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyWhenCredentialIdDoesNotExist() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_005",
                "merchantcred005@nexupay.test"
        );

        assertTrue(
                apiCredentialRepository
                        .findByCredentialIdAndMerchantId(
                                "CRED_UNKNOWN",
                                merchant.getId()
                        )
                        .isEmpty()
        );
    }


    // ----------------------------------------------------
    // 6. FIND ALL ACTIVE CREDENTIALS
    // ----------------------------------------------------

    @Test
    void shouldFindAllActiveCredentials() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_006",
                "merchantcred006@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ACTIVE_001",
                        "Active One",
                        "pk_test_active_001",
                        "hash_active_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ACTIVE_002",
                        "Active Two",
                        "pk_test_active_002",
                        "hash_active_002",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_REVOKED_001",
                        "Revoked One",
                        "pk_test_revoked_001",
                        "hash_revoked_001",
                        Environment.SANDBOX,
                        CredentialStatus.REVOKED
                )
        );

        List<ApiCredential> result =
                apiCredentialRepository.findAllByStatus(
                        CredentialStatus.ACTIVE
                );

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        credential ->
                                credential.getStatus() == CredentialStatus.ACTIVE
                )
        );
    }


    // ----------------------------------------------------
    // 7. FIND ALL REVOKED CREDENTIALS
    // ----------------------------------------------------

    @Test
    void shouldFindAllRevokedCredentials() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_007",
                "merchantcred007@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_REVOKED_002",
                        "Revoked One",
                        "pk_test_revoked_002",
                        "hash_revoked_002",
                        Environment.SANDBOX,
                        CredentialStatus.REVOKED
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_REVOKED_003",
                        "Revoked Two",
                        "pk_test_revoked_003",
                        "hash_revoked_003",
                        Environment.SANDBOX,
                        CredentialStatus.REVOKED
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ACTIVE_003",
                        "Active One",
                        "pk_test_active_003",
                        "hash_active_003",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        List<ApiCredential> result =
                apiCredentialRepository.findAllByStatus(
                        CredentialStatus.REVOKED
                );

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        credential ->
                                credential.getStatus() == CredentialStatus.REVOKED
                )
        );
    }


    // ----------------------------------------------------
    // 8. NO CREDENTIALS FOR A STATUS
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyListWhenNoCredentialsMatchStatus() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_008",
                "merchantcred008@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ACTIVE_004",
                        "Active Credential",
                        "pk_test_active_004",
                        "hash_active_004",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        List<ApiCredential> result =
                apiCredentialRepository.findAllByStatus(
                        CredentialStatus.REVOKED
                );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 9. FIND MERCHANT CREDENTIALS NEWEST FIRST
    // ----------------------------------------------------

    @Test
    void shouldReturnMerchantCredentialsInDescendingCreatedAtOrder()
            throws InterruptedException {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_009",
                "merchantcred009@nexupay.test"
        );

        ApiCredential first = apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ORDER_001",
                        "First Credential",
                        "pk_test_order_001",
                        "hash_order_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        Thread.sleep(30);

        ApiCredential second = apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ORDER_002",
                        "Second Credential",
                        "pk_test_order_002",
                        "hash_order_002",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        Thread.sleep(30);

        ApiCredential third = apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_ORDER_003",
                        "Third Credential",
                        "pk_test_order_003",
                        "hash_order_003",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        entityManager.clear();

        List<ApiCredential> result =
                apiCredentialRepository
                        .findAllByMerchantIdOrderByCreatedAtDesc(
                                merchant.getId()
                        );

        assertEquals(3, result.size());

        assertEquals(third.getCredentialId(), result.get(0).getCredentialId());
        assertEquals(second.getCredentialId(), result.get(1).getCredentialId());
        assertEquals(first.getCredentialId(), result.get(2).getCredentialId());

        assertTrue(
                result.get(0).getCreatedAt()
                        .isAfter(result.get(1).getCreatedAt())
        );

        assertTrue(
                result.get(1).getCreatedAt()
                        .isAfter(result.get(2).getCreatedAt())
        );
    }


    // ----------------------------------------------------
    // 10. MERCHANT ISOLATION
    // ----------------------------------------------------

    @Test
    void shouldReturnOnlyCredentialsBelongingToRequestedMerchant() {

        Merchant merchant1 = createMerchant(
                "MERCHANT_CRED_010",
                "merchantcred010@nexupay.test"
        );

        Merchant merchant2 = createMerchant(
                "MERCHANT_CRED_011",
                "merchantcred011@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant1,
                        "CRED_MERCHANT_001",
                        "Merchant One Credential",
                        "pk_test_merchant_001",
                        "hash_merchant_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant2,
                        "CRED_MERCHANT_002",
                        "Merchant Two Credential",
                        "pk_test_merchant_002",
                        "hash_merchant_002",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        List<ApiCredential> result =
                apiCredentialRepository
                        .findAllByMerchantIdOrderByCreatedAtDesc(
                                merchant1.getId()
                        );

        assertEquals(1, result.size());

        assertEquals(
                "CRED_MERCHANT_001",
                result.get(0).getCredentialId()
        );

        assertEquals(
                merchant1.getId(),
                result.get(0).getMerchant().getId()
        );
    }


    // ----------------------------------------------------
    // 11. MERCHANT WITHOUT CREDENTIALS
    // ----------------------------------------------------

    @Test
    void shouldReturnEmptyListWhenMerchantHasNoCredentials() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_012",
                "merchantcred012@nexupay.test"
        );

        List<ApiCredential> result =
                apiCredentialRepository
                        .findAllByMerchantIdOrderByCreatedAtDesc(
                                merchant.getId()
                        );

        assertTrue(result.isEmpty());
    }


    // ----------------------------------------------------
    // 12. DUPLICATE CREDENTIAL ID
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateCredentialId() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_013",
                "merchantcred013@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_DUPLICATE_ID",
                        "First Credential",
                        "pk_test_duplicate_001",
                        "hash_duplicate_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        ApiCredential duplicate = createCredential(
                merchant,
                "CRED_DUPLICATE_ID",
                "Second Credential",
                "pk_test_duplicate_002",
                "hash_duplicate_002",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 13. DUPLICATE API KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectDuplicateApiKey() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_014",
                "merchantcred014@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_API_DUPLICATE_001",
                        "First Credential",
                        "pk_test_duplicate_api",
                        "hash_api_001",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        ApiCredential duplicate = createCredential(
                merchant,
                "CRED_API_DUPLICATE_002",
                "Second Credential",
                "pk_test_duplicate_api",
                "hash_api_002",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(duplicate)
        );
    }


    // ----------------------------------------------------
    // 14. NONEXISTENT MERCHANT FOREIGN KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectCredentialWithNonExistentMerchant() {

        Merchant nonExistentMerchant = entityManager.getReference(
                Merchant.class,
                Long.MAX_VALUE
        );

        ApiCredential credential = createCredential(
                nonExistentMerchant,
                "CRED_INVALID_MERCHANT",
                "Invalid Merchant Credential",
                "pk_test_invalid_merchant",
                "hash_invalid_merchant",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(credential)
        );
    }


    // ----------------------------------------------------
    // 15. CREATION TIMESTAMPS
    // ----------------------------------------------------

    @Test
    void shouldPopulateCreatedAtAndUpdatedAtWhenCredentialIsSaved() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_015",
                "merchantcred015@nexupay.test"
        );

        ApiCredential credential = createCredential(
                merchant,
                "CRED_TIMESTAMP",
                "Timestamp Credential",
                "pk_test_timestamp",
                "hash_timestamp",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        ApiCredential savedCredential =
                apiCredentialRepository.saveAndFlush(credential);

        assertNotNull(savedCredential.getCreatedAt());
        assertNotNull(savedCredential.getUpdatedAt());
    }


    // ----------------------------------------------------
    // 16. UPDATE TIMESTAMP AFTER REVOCATION
    // ----------------------------------------------------

    @Test
    void shouldUpdateUpdatedAtWhenCredentialIsRevoked()
            throws InterruptedException {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_016",
                "merchantcred016@nexupay.test"
        );

        ApiCredential savedCredential =
                apiCredentialRepository.saveAndFlush(
                        createCredential(
                                merchant,
                                "CRED_REVOKE_TIMESTAMP",
                                "Credential To Revoke",
                                "pk_test_revoke_timestamp",
                                "hash_revoke_timestamp",
                                Environment.SANDBOX,
                                CredentialStatus.ACTIVE
                        )
                );

        LocalDateTime originalUpdatedAt =
                savedCredential.getUpdatedAt();

        Thread.sleep(30);

        savedCredential.revoke();

        apiCredentialRepository.flush();

        entityManager.clear();

        ApiCredential updatedCredential =
                apiCredentialRepository
                        .findById(savedCredential.getId())
                        .orElseThrow();

        assertEquals(
                CredentialStatus.REVOKED,
                updatedCredential.getStatus()
        );

        assertTrue(
                updatedCredential.getUpdatedAt()
                        .isAfter(originalUpdatedAt)
        );
    }


    // ----------------------------------------------------
    // 17. NULL CREDENTIAL NAME
    // ----------------------------------------------------

    @Test
    void shouldRejectCredentialWithNullName() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_017",
                "merchantcred017@nexupay.test"
        );

        ApiCredential credential = createCredential(
                merchant,
                "CRED_NULL_NAME",
                null,
                "pk_test_null_name",
                "hash_null_name",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(credential)
        );
    }


    // ----------------------------------------------------
    // 18. NULL API KEY
    // ----------------------------------------------------

    @Test
    void shouldRejectCredentialWithNullApiKey() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_018",
                "merchantcred018@nexupay.test"
        );

        ApiCredential credential = createCredential(
                merchant,
                "CRED_NULL_API_KEY",
                "Null API Key Credential",
                null,
                "hash_null_api_key",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(credential)
        );
    }


    // ----------------------------------------------------
    // 19. NULL SECRET KEY HASH
    // ----------------------------------------------------

    @Test
    void shouldRejectCredentialWithNullSecretKeyHash() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_019",
                "merchantcred019@nexupay.test"
        );

        ApiCredential credential = createCredential(
                merchant,
                "CRED_NULL_SECRET_HASH",
                "Null Secret Hash Credential",
                "pk_test_null_secret",
                null,
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> apiCredentialRepository.saveAndFlush(credential)
        );
    }


    // ----------------------------------------------------
    // 20. SANDBOX AND PRODUCTION ENVIRONMENT PERSISTENCE
    // ----------------------------------------------------

    @Test
    void shouldPersistSandboxAndProductionEnvironments() {

        Merchant merchant = createMerchant(
                "MERCHANT_CRED_020",
                "merchantcred020@nexupay.test"
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_SANDBOX",
                        "Sandbox Credential",
                        "pk_test_environment",
                        "hash_sandbox",
                        Environment.SANDBOX,
                        CredentialStatus.ACTIVE
                )
        );

        apiCredentialRepository.saveAndFlush(
                createCredential(
                        merchant,
                        "CRED_PRODUCTION",
                        "Production Credential",
                        "pk_live_environment",
                        "hash_production",
                        Environment.PRODUCTION,
                        CredentialStatus.ACTIVE
                )
        );

        entityManager.clear();

        ApiCredential sandboxCredential =
                apiCredentialRepository
                        .findByApiKey("pk_test_environment")
                        .orElseThrow();

        ApiCredential productionCredential =
                apiCredentialRepository
                        .findByApiKey("pk_live_environment")
                        .orElseThrow();

        assertEquals(
                Environment.SANDBOX,
                sandboxCredential.getEnvironment()
        );

        assertEquals(
                Environment.PRODUCTION,
                productionCredential.getEnvironment()
        );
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


    private ApiCredential createCredential(
            Merchant merchant,
            String credentialId,
            String name,
            String apiKey,
            String secretKeyHash,
            Environment environment,
            CredentialStatus status
    ) {

        return new ApiCredential(
                credentialId,
                name,
                merchant,
                apiKey,
                secretKeyHash,
                environment,
                status
        );
    }
}