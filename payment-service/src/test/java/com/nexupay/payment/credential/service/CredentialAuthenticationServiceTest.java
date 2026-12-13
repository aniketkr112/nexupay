
package com.nexupay.payment.credential.service;

import com.nexupay.payment.common.cryptography.SecretKeyHasher;
import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.common.exception.AuthenticationServiceException;

import com.nexupay.payment.credential.entity.ApiCredential;
import com.nexupay.payment.credential.repository.ApiCredentialRepository;

import com.nexupay.payment.merchant.entity.Merchant;

import com.nexupay.payment.security.auth.AuthenticatedMerchant;
import com.nexupay.payment.security.bloom.ApiKeyBloomFilterService;
import com.nexupay.payment.security.bloom.SharedApiKeySetService;
import com.nexupay.payment.security.cache.AuthenticationCacheService;
import com.nexupay.payment.security.cache.AuthenticationLockService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CredentialAuthenticationServiceTest {

    private static final String API_KEY = "pk_test_123456789";
    private static final String SECRET_KEY = "sk_test_123456789";
    private static final String HASHED_SECRET = "stored-secret-hash";

    private static final String LOCK_KEY =
            "nexupay:auth:lock:" + API_KEY;

    private ApiCredentialRepository apiCredentialRepository;
    private SecretKeyHasher secretKeyHasher;
    private AuthenticationCacheService authenticationCacheService;
    private AuthenticationLockService authenticationLockService;
    private ApiKeyBloomFilterService apiKeyBloomFilterService;
    private SharedApiKeySetService sharedApiKeySetService;

    private CredentialAuthenticationService authenticationService;

    @BeforeEach
    void setUp() {

        apiCredentialRepository = mock(ApiCredentialRepository.class);
        secretKeyHasher = mock(SecretKeyHasher.class);
        authenticationCacheService = mock(AuthenticationCacheService.class);
        authenticationLockService = mock(AuthenticationLockService.class);
        apiKeyBloomFilterService = mock(ApiKeyBloomFilterService.class);
        sharedApiKeySetService = mock(SharedApiKeySetService.class);

        authenticationService = new CredentialAuthenticationService(
                apiCredentialRepository,
                secretKeyHasher,
                authenticationCacheService,
                authenticationLockService,
                apiKeyBloomFilterService,
                sharedApiKeySetService
        );
    }

    private Merchant createMerchant() {

        Merchant merchant = mock(Merchant.class);

        when(merchant.getId()).thenReturn(100L);
        when(merchant.getMerchantId()).thenReturn("MER_PUBLIC_100");

        return merchant;
    }

    private ApiCredential createCredential(CredentialStatus status) {

        Merchant merchant = createMerchant();

        return new ApiCredential(
                "CRED_TEST_123",
                merchant,
                API_KEY,
                HASHED_SECRET,
                Environment.SANDBOX,
                status
        );
    }

    private AuthenticatedMerchant createAuthenticatedMerchant() {

        return new AuthenticatedMerchant(
                100L,
                "MER_PUBLIC_100"
        );
    }

    private void givenBloomFilterContainsApiKey() {

        when(apiKeyBloomFilterService.mightContains(API_KEY))
                .thenReturn(true);
    }

    private void givenLockAcquired() {

        when(authenticationLockService.acquireLock(
                eq(LOCK_KEY),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(true);
    }

    // =========================================================
    // BLOOM FILTER AND SHARED REDIS SET
    // =========================================================

    @Test
    void shouldReturnNullWhenApiKeyDoesNotExistAnywhere() {

        when(apiKeyBloomFilterService.mightContains(API_KEY))
                .thenReturn(false);

        when(sharedApiKeySetService.contains(API_KEY))
                .thenReturn(false);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(apiKeyBloomFilterService).mightContains(API_KEY);
        verify(sharedApiKeySetService).contains(API_KEY);

        verifyNoInteractions(
                authenticationCacheService,
                authenticationLockService,
                apiCredentialRepository,
                secretKeyHasher
        );
    }

    @Test
    void shouldThrowExceptionWhenSharedApiKeyLookupFails() {

        when(apiKeyBloomFilterService.mightContains(API_KEY))
                .thenReturn(false);

        when(sharedApiKeySetService.contains(API_KEY))
                .thenThrow(new RuntimeException("Redis unavailable"));

        assertThrows(
                AuthenticationServiceException.class,
                () -> authenticationService.authenticate(API_KEY, SECRET_KEY)
        );

        verifyNoInteractions(
                authenticationCacheService,
                authenticationLockService,
                apiCredentialRepository,
                secretKeyHasher
        );
    }

    // =========================================================
    // AUTHENTICATION CACHE
    // =========================================================

    @Test
    void shouldReturnCachedMerchantWithoutDatabaseLookup() {

        givenBloomFilterContainsApiKey();

        AuthenticatedMerchant cachedMerchant =
                createAuthenticatedMerchant();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(cachedMerchant);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertSame(cachedMerchant, result);

        verify(authenticationCacheService).get(API_KEY, SECRET_KEY);

        verifyNoInteractions(
                authenticationLockService,
                apiCredentialRepository,
                secretKeyHasher
        );
    }

    @Test
    void shouldReturnMerchantFromDoubleCheckedCacheAndReleaseLock() {

        givenBloomFilterContainsApiKey();

        AuthenticatedMerchant cachedMerchant =
                createAuthenticatedMerchant();

        // First cache lookup misses.
        // Another request populates the cache before our double-check.
        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null)
                .thenReturn(cachedMerchant);

        givenLockAcquired();

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertSame(cachedMerchant, result);

        verify(authenticationCacheService, times(2))
                .get(API_KEY, SECRET_KEY);

        verify(authenticationLockService)
                .releaseLock(eq(LOCK_KEY), anyString());

        verifyNoInteractions(
                apiCredentialRepository,
                secretKeyHasher
        );
    }

    // =========================================================
    // DATABASE + SECRET VALIDATION
    // =========================================================

    @Test
    void shouldAuthenticateValidCredentialAndPopulateCache() {

        // Exercise the shared Redis fallback:
        // Bloom filter says possibly absent, shared set confirms it exists.
        when(apiKeyBloomFilterService.mightContains(API_KEY))
                .thenReturn(false);

        when(sharedApiKeySetService.contains(API_KEY))
                .thenReturn(true);

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null);

        givenLockAcquired();

        ApiCredential credential =
                createCredential(CredentialStatus.ACTIVE);

        when(apiCredentialRepository.findByApiKey(API_KEY))
                .thenReturn(Optional.of(credential));

        when(secretKeyHasher.match(SECRET_KEY, HASHED_SECRET))
                .thenReturn(true);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertNotNull(result);

        assertEquals(100L, result.getId());
        assertEquals("MER_PUBLIC_100", result.getMerchantPublicId());

        verify(secretKeyHasher).match(SECRET_KEY, HASHED_SECRET);

        verify(authenticationCacheService).put(
                API_KEY,
                SECRET_KEY,
                result
        );

        verify(authenticationLockService)
                .releaseLock(eq(LOCK_KEY), anyString());
    }

    @Test
    void shouldReturnNullWhenApiCredentialDoesNotExist() {

        givenBloomFilterContainsApiKey();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null);

        givenLockAcquired();

        when(apiCredentialRepository.findByApiKey(API_KEY))
                .thenReturn(Optional.empty());

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(apiCredentialRepository).findByApiKey(API_KEY);

        verify(authenticationLockService)
                .releaseLock(eq(LOCK_KEY), anyString());

        verifyNoInteractions(secretKeyHasher);

        verify(authenticationCacheService, never())
                .put(anyString(), anyString(), any(AuthenticatedMerchant.class));
    }

    @Test
    void shouldReturnNullWhenSecretKeyIsIncorrect() {

        givenBloomFilterContainsApiKey();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null);

        givenLockAcquired();

        ApiCredential credential =
                createCredential(CredentialStatus.ACTIVE);

        when(apiCredentialRepository.findByApiKey(API_KEY))
                .thenReturn(Optional.of(credential));

        when(secretKeyHasher.match(SECRET_KEY, HASHED_SECRET))
                .thenReturn(false);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(secretKeyHasher).match(SECRET_KEY, HASHED_SECRET);

        verify(authenticationCacheService, never())
                .put(anyString(), anyString(), any(AuthenticatedMerchant.class));

        verify(authenticationLockService)
                .releaseLock(eq(LOCK_KEY), anyString());
    }

    @Test
    void shouldReturnNullWhenCredentialIsRevoked() {

        givenBloomFilterContainsApiKey();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null);

        givenLockAcquired();

        ApiCredential credential =
                createCredential(CredentialStatus.REVOKED);

        when(apiCredentialRepository.findByApiKey(API_KEY))
                .thenReturn(Optional.of(credential));

        when(secretKeyHasher.match(SECRET_KEY, HASHED_SECRET))
                .thenReturn(true);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(secretKeyHasher).match(SECRET_KEY, HASHED_SECRET);

        verify(authenticationCacheService, never())
                .put(anyString(), anyString(), any(AuthenticatedMerchant.class));

        verify(authenticationLockService)
                .releaseLock(eq(LOCK_KEY), anyString());
    }

    // =========================================================
    // DISTRIBUTED LOCK CONTENTION
    // =========================================================

    @Test
    void shouldReturnCachedMerchantWhenAnotherRequestPopulatesCache() {

        givenBloomFilterContainsApiKey();

        AuthenticatedMerchant cachedMerchant =
                createAuthenticatedMerchant();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null)
                .thenReturn(cachedMerchant);

        when(authenticationLockService.acquireLock(
                eq(LOCK_KEY),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(false);

        AuthenticatedMerchant result =
                authenticationService.authenticate(API_KEY, SECRET_KEY);

        assertSame(cachedMerchant, result);

        verify(authenticationCacheService, times(2))
                .get(API_KEY, SECRET_KEY);

        verify(authenticationLockService, never())
                .releaseLock(anyString(), anyString());

        verifyNoInteractions(
                apiCredentialRepository,
                secretKeyHasher
        );
    }

    @Test
    void shouldThrowExceptionWhenLockRemainsUnavailableAndCacheIsEmpty() {

        givenBloomFilterContainsApiKey();

        when(authenticationCacheService.get(API_KEY, SECRET_KEY))
                .thenReturn(null);

        when(authenticationLockService.acquireLock(
                eq(LOCK_KEY),
                anyString(),
                eq(Duration.ofSeconds(5))
        )).thenReturn(false);

        assertThrows(
                AuthenticationServiceException.class,
                () -> authenticationService.authenticate(API_KEY, SECRET_KEY)
        );

        verify(authenticationLockService)
                .acquireLock(
                        eq(LOCK_KEY),
                        anyString(),
                        eq(Duration.ofSeconds(5))
                );

        verifyNoInteractions(
                apiCredentialRepository,
                secretKeyHasher
        );
    }
}
