
package com.nexupay.payment.credential.service;

import com.nexupay.payment.common.cryptography.SecretKeyHasher;
import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.common.exception.MerchantNotFoundException;
import com.nexupay.payment.common.util.IdGeneration;

import com.nexupay.payment.credential.dto.request.CreateCredentialRequest;
import com.nexupay.payment.credential.dto.response.CreateCredentialResponse;
import com.nexupay.payment.credential.dto.response.CredentialSummaryResponse;
import com.nexupay.payment.credential.entity.ApiCredential;
import com.nexupay.payment.credential.repository.ApiCredentialRepository;

import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;

import com.nexupay.payment.outbox.entity.OutboxEvent;
import com.nexupay.payment.outbox.repository.OutboxEventRepository;

import com.nexupay.payment.security.auth.AuthenticatedMerchant;
import com.nexupay.payment.security.bloom.SharedApiKeySetService;
import com.nexupay.payment.security.cache.AuthenticationCacheService;
import com.nexupay.payment.security.cache.AuthenticationLockService;

import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.exception.AuthenticationServiceException;
import com.nexupay.payment.common.exception.CredentialNotFoundException;
import com.nexupay.payment.credential.entity.ApiCredential;
import com.nexupay.payment.merchant.entity.Merchant;

import org.junit.jupiter.api.AfterEach;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CredentialManagementServiceTest {

    private static final Long MERCHANT_ID = 100L;

    private MerchantRepository merchantRepository;
    private ApiCredentialRepository apiCredentialRepository;
    private IdGeneration idGeneration;
    private SecretKeyHasher secretKeyHasher;
    private OutboxEventRepository outboxEventRepository;
    private AuthenticationCacheService authenticationCacheService;
    private SharedApiKeySetService sharedApiKeySetService;
    private AuthenticationLockService authenticationLockService;

    private CredentialManagementService credentialManagementService;

    @BeforeEach
    void setUp() {

        merchantRepository = mock(MerchantRepository.class);
        apiCredentialRepository = mock(ApiCredentialRepository.class);
        idGeneration = mock(IdGeneration.class);
        secretKeyHasher = mock(SecretKeyHasher.class);
        outboxEventRepository = mock(OutboxEventRepository.class);
        authenticationCacheService = mock(AuthenticationCacheService.class);
        sharedApiKeySetService = mock(SharedApiKeySetService.class);
        authenticationLockService = mock(AuthenticationLockService.class);

        credentialManagementService = new CredentialManagementService(
                merchantRepository,
                apiCredentialRepository,
                idGeneration,
                secretKeyHasher,
                outboxEventRepository,
                authenticationCacheService,
                sharedApiKeySetService,
                authenticationLockService
        );
    }

    private AuthenticatedMerchant createAuthenticatedMerchant() {

        return new AuthenticatedMerchant(
                MERCHANT_ID,
                "MER_PUBLIC_100"
        );
    }

    private Merchant createMerchant() {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("Test Business");
        request.setEmail("merchant@example.com");
        request.setPhone("9876543210");

        return Merchant.create("MER_TEST_123", request);
    }

    private CreateCredentialRequest createRequest(String environment) {

        CreateCredentialRequest request = new CreateCredentialRequest();

        request.setName("Payment API");
        request.setEnvironment(environment);

        return request;
    }

    private void stubCredentialCreation(Environment environment) {

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.of(createMerchant()));

        when(idGeneration.generateCredentialId())
                .thenReturn("CRED_TEST_123");

        when(idGeneration.generateApiKey(environment))
                .thenReturn(environment == Environment.SANDBOX
                        ? "pk_test_generated123"
                        : "pk_live_generated123");

        when(idGeneration.generateSecretKey(environment))
                .thenReturn(environment == Environment.SANDBOX
                        ? "sk_test_generated123"
                        : "sk_live_generated123");

        when(secretKeyHasher.hash(
                environment == Environment.SANDBOX
                        ? "sk_test_generated123"
                        : "sk_live_generated123"
        )).thenReturn("bcrypt_hashed_secret");

        when(apiCredentialRepository.save(any(ApiCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldCreateTestCredentialSuccessfully() {

        stubCredentialCreation(Environment.SANDBOX);

        CreateCredentialResponse response =
                credentialManagementService.createCredential(
                        createAuthenticatedMerchant(),
                        createRequest("TEST")
                );

        assertNotNull(response);

        assertEquals("CRED_TEST_123", response.getCredentialId());
        assertEquals("Payment API", response.getName());
        assertEquals("pk_test_generated123", response.getApiKey());
        assertEquals("sk_test_generated123", response.getSecretKey());
        assertEquals("TEST", response.getEnvironment());
        assertEquals("ACTIVE", response.getStatus());

        verify(secretKeyHasher).hash("sk_test_generated123");

        verify(outboxEventRepository).save(any(OutboxEvent.class));

        verify(sharedApiKeySetService)
                .add("pk_test_generated123");

        verify(apiCredentialRepository).save(any(ApiCredential.class));
    }

    @Test
    void shouldCreateLiveCredentialSuccessfully() {

        stubCredentialCreation(Environment.PRODUCTION);

        CreateCredentialResponse response =
                credentialManagementService.createCredential(
                        createAuthenticatedMerchant(),
                        createRequest("LIVE")
                );

        assertNotNull(response);

        assertEquals("CRED_TEST_123", response.getCredentialId());
        assertEquals("pk_live_generated123", response.getApiKey());
        assertEquals("sk_live_generated123", response.getSecretKey());
        assertEquals("LIVE", response.getEnvironment());
        assertEquals("ACTIVE", response.getStatus());

        verify(idGeneration).generateApiKey(Environment.PRODUCTION);

        verify(idGeneration).generateSecretKey(Environment.PRODUCTION);

        verify(sharedApiKeySetService)
                .add("pk_live_generated123");
    }

    @Test
    void shouldThrowMerchantNotFoundWhenCreatingCredential() {

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                MerchantNotFoundException.class,
                () -> credentialManagementService.createCredential(
                        createAuthenticatedMerchant(),
                        createRequest("TEST")
                )
        );

        verify(merchantRepository).findById(MERCHANT_ID);

        verifyNoInteractions(
                apiCredentialRepository,
                idGeneration,
                secretKeyHasher,
                outboxEventRepository,
                sharedApiKeySetService
        );
    }

    @Test
    void shouldReturnMaskedCredentialDetailsForMerchant() {

        Merchant merchant = mock(Merchant.class);

        LocalDateTime createdAt =
                LocalDateTime.of(2026, 12, 10, 14, 0);

        ApiCredential sandboxCredential = new ApiCredential(
                "CRED_TEST_1",
                "Sandbox API",
                merchant,
                "pk_test_1234567890123456",
                "sandbox_hash",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        sandboxCredential.setCreatedAt(createdAt);

        ApiCredential liveCredential = new ApiCredential(
                "CRED_TEST_2",
                "Production API",
                merchant,
                "pk_live_abcdefghijklmno",
                "production_hash",
                Environment.PRODUCTION,
                CredentialStatus.REVOKED
        );

        liveCredential.setCreatedAt(createdAt);

        when(apiCredentialRepository
                .findAllByMerchantIdOrderByCreatedAtDesc(MERCHANT_ID))
                .thenReturn(List.of(sandboxCredential, liveCredential));

        List<CredentialSummaryResponse> responses =
                credentialManagementService.listCredentials(
                        createAuthenticatedMerchant()
                );

        assertEquals(2, responses.size());

        assertEquals("CRED_TEST_1", responses.get(0).getCredentialId());
        assertEquals("Sandbox API", responses.get(0).getName());
        assertEquals("pk_test_12345678...", responses.get(0).getApiKeyPrefix());
        assertEquals("TEST", responses.get(0).getEnvironment());
        assertEquals("ACTIVE", responses.get(0).getStatus());

        assertEquals("CRED_TEST_2", responses.get(1).getCredentialId());
        assertEquals("Production API", responses.get(1).getName());
        assertEquals("pk_live_abcdefgh...", responses.get(1).getApiKeyPrefix());
        assertEquals("LIVE", responses.get(1).getEnvironment());
        assertEquals("REVOKED", responses.get(1).getStatus());

        assertEquals(createdAt, responses.get(0).getCreatedAt());

        verify(apiCredentialRepository)
                .findAllByMerchantIdOrderByCreatedAtDesc(MERCHANT_ID);
    }

    @Test
    void shouldReturnEmptyListWhenMerchantHasNoCredentials() {

        when(apiCredentialRepository
                .findAllByMerchantIdOrderByCreatedAtDesc(MERCHANT_ID))
                .thenReturn(List.of());

        List<CredentialSummaryResponse> responses =
                credentialManagementService.listCredentials(
                        createAuthenticatedMerchant()
                );

        assertNotNull(responses);
        assertTrue(responses.isEmpty());

        verify(apiCredentialRepository)
                .findAllByMerchantIdOrderByCreatedAtDesc(MERCHANT_ID);
    }

    @AfterEach
    void clearTransactionSynchronization() {
        TransactionSynchronizationManager.clear();
    }

    private ApiCredential createCredentialForRevocation() {

        Merchant merchant = mock(Merchant.class);

        return new ApiCredential(
                "CRED_TEST_123",
                "Payment API",
                merchant,
                "pk_test_123456789",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );
    }

    @Test
    void shouldThrowExceptionWhenCredentialDoesNotExist() {

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.empty());

        assertThrows(
                CredentialNotFoundException.class,
                () -> credentialManagementService.revokeCredential(
                        "CRED_TEST_123",
                        merchant
                )
        );

        verifyNoInteractions(
                authenticationLockService,
                authenticationCacheService
        );
    }

    @Test
    void shouldThrowExceptionWhenAuthenticationLockCannotBeAcquired() {

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        ApiCredential credential = createCredentialForRevocation();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.of(credential));

        when(authenticationLockService.acquireLock(
                anyString(),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(false);

        assertThrows(
                AuthenticationServiceException.class,
                () -> credentialManagementService.revokeCredential(
                        "CRED_TEST_123",
                        merchant
                )
        );

        assertEquals(CredentialStatus.ACTIVE, credential.getStatus());

        verifyNoInteractions(authenticationCacheService);

        verify(authenticationLockService, never())
                .releaseLock(anyString(), anyString());
    }

    @Test
    void shouldRevokeCredentialAndReleaseLockAfterTransactionCommits() {

        TransactionSynchronizationManager.initSynchronization();

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        ApiCredential credential = createCredentialForRevocation();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.of(credential));

        when(authenticationLockService.acquireLock(
                anyString(),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(true);

        credentialManagementService.revokeCredential(
                "CRED_TEST_123",
                merchant
        );

        assertEquals(CredentialStatus.REVOKED, credential.getStatus());

        verify(authenticationCacheService)
                .evict("pk_test_123456789");

        // Lock must not be released before transaction completion.
        verify(authenticationLockService, never())
                .releaseLock(anyString(), anyString());

        var synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        assertEquals(1, synchronizations.size());

        // Simulate successful transaction completion.
        synchronizations.get(0).afterCompletion(
                TransactionSynchronization.STATUS_COMMITTED
        );

        verify(authenticationLockService)
                .releaseLock(
                        startsWith("nexupay:auth:lock:"),
                        anyString()
                );
    }

    @Test
    void shouldReleaseLockAfterTransactionRollsBack() {

        TransactionSynchronizationManager.initSynchronization();

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        ApiCredential credential = createCredentialForRevocation();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.of(credential));

        when(authenticationLockService.acquireLock(
                anyString(),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(true);

        credentialManagementService.revokeCredential(
                "CRED_TEST_123",
                merchant
        );

        var synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        synchronizations.get(0).afterCompletion(
                TransactionSynchronization.STATUS_ROLLED_BACK
        );

        verify(authenticationLockService)
                .releaseLock(
                        startsWith("nexupay:auth:lock:"),
                        anyString()
                );
    }

    @Test
    void shouldReleaseLockWhenTransactionSynchronizationRegistrationFails() {

        // Do not initialize transaction synchronization in this test.

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        ApiCredential credential = createCredentialForRevocation();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.of(credential));

        when(authenticationLockService.acquireLock(
                anyString(),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> credentialManagementService.revokeCredential(
                        "CRED_TEST_123",
                        merchant
                )
        );

        assertEquals(CredentialStatus.ACTIVE, credential.getStatus());

        verify(authenticationLockService)
                .releaseLock(
                        startsWith("nexupay:auth:lock:"),
                        anyString()
                );

        verifyNoInteractions(authenticationCacheService);
    }

    @Test
    void shouldKeepCredentialRevokedWhenRevocationIsRepeated() {

        TransactionSynchronizationManager.initSynchronization();

        AuthenticatedMerchant merchant = createAuthenticatedMerchant();

        ApiCredential credential = createCredentialForRevocation();

        credential.revoke();

        when(apiCredentialRepository.findByCredentialIdAndMerchantId(
                "CRED_TEST_123",
                MERCHANT_ID
        )).thenReturn(Optional.of(credential));

        when(authenticationLockService.acquireLock(
                anyString(),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(true);

        assertDoesNotThrow(
                () -> credentialManagementService.revokeCredential(
                        "CRED_TEST_123",
                        merchant
                )
        );

        assertEquals(CredentialStatus.REVOKED, credential.getStatus());

        verify(authenticationCacheService)
                .evict("pk_test_123456789");

        var synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        synchronizations.get(0).afterCompletion(
                TransactionSynchronization.STATUS_COMMITTED
        );
    }
}
