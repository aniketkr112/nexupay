
package com.nexupay.payment.security.cache;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nexupay.payment.security.auth.AuthenticatedMerchant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RedisAuthenticationCacheServiceTest {

    private static final String API_KEY = "pk_test_123456789";
    private static final String SECRET_KEY = "sk_test_123456789";
    private static final String CACHE_KEY = "nexupay:auth:" + API_KEY;
    private static final String FINGERPRINT = "fingerprint-123";
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ObjectMapper objectMapper;
    private SecretFingerprintService secretFingerprintService;

    private RedisAuthenticationCacheService cacheService;

    /*
     * AuthenticatedMerchant has a parameterized constructor
     * but no default constructor.
     *
     * This Jackson mixin tells ObjectMapper how to reconstruct it
     * when reading the cached JSON.
     */
    private abstract static class AuthenticatedMerchantMixin {

        @JsonCreator
        AuthenticatedMerchantMixin(
                @JsonProperty("id") Long id,
                @JsonProperty("merchantPublicId") String merchantPublicId
        ) {
        }
    }

    @BeforeEach
    void setUp() {

        redisTemplate = mock(StringRedisTemplate.class);

        valueOperations = mock(ValueOperations.class);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        objectMapper = new ObjectMapper();

        objectMapper.addMixIn(
                AuthenticatedMerchant.class,
                AuthenticatedMerchantMixin.class
        );

        secretFingerprintService =
                mock(SecretFingerprintService.class);

        cacheService = new RedisAuthenticationCacheService(
                redisTemplate,
                objectMapper,
                secretFingerprintService,
                CACHE_TTL
        );
    }

    private AuthenticatedMerchant createMerchant() {

        return new AuthenticatedMerchant(
                100L,
                "MER_PUBLIC_100"
        );
    }

    private String createCacheJson() {

        return """
                {
                    "secretFingerprint": "fingerprint-123",
                    "authenticatedMerchant": {
                        "id": 100,
                        "merchantPublicId": "MER_PUBLIC_100"
                    }
                }
                """;
    }

    // =========================================================
    // GET AUTHENTICATION CACHE
    // =========================================================

    @Test
    void shouldReturnNullWhenAuthenticationCacheMisses() {

        when(valueOperations.get(CACHE_KEY))
                .thenReturn(null);

        AuthenticatedMerchant result =
                cacheService.get(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(valueOperations).get(CACHE_KEY);

        verifyNoInteractions(secretFingerprintService);
    }

    @Test
    void shouldReturnMerchantWhenCachedFingerprintMatches() {

        when(valueOperations.get(CACHE_KEY))
                .thenReturn(createCacheJson());

        when(secretFingerprintService.generate(SECRET_KEY))
                .thenReturn(FINGERPRINT);

        AuthenticatedMerchant result =
                cacheService.get(API_KEY, SECRET_KEY);

        assertNotNull(result);

        assertEquals(100L, result.getId());

        assertEquals(
                "MER_PUBLIC_100",
                result.getMerchantPublicId()
        );

        verify(secretFingerprintService).generate(SECRET_KEY);
    }

    @Test
    void shouldReturnNullWhenSuppliedSecretFingerprintDoesNotMatch() {

        when(valueOperations.get(CACHE_KEY))
                .thenReturn(createCacheJson());

        when(secretFingerprintService.generate(SECRET_KEY))
                .thenReturn("different-fingerprint");

        AuthenticatedMerchant result =
                cacheService.get(API_KEY, SECRET_KEY);

        assertNull(result);

        // A fingerprint mismatch is a cache miss.
        // The entry is not deleted by this implementation.
        verify(redisTemplate, never()).delete(CACHE_KEY);
    }

    @Test
    void shouldDeleteInvalidCacheEntryWhenJsonCannotBeDeserialized() {

        when(valueOperations.get(CACHE_KEY))
                .thenReturn("{ invalid json");

        AuthenticatedMerchant result =
                cacheService.get(API_KEY, SECRET_KEY);

        assertNull(result);

        verify(redisTemplate).delete(CACHE_KEY);

        verifyNoInteractions(secretFingerprintService);
    }

    // =========================================================
    // PUT AUTHENTICATION CACHE
    // =========================================================

    @Test
    void shouldSerializeAndStoreAuthenticationWithConfiguredTtl()
            throws Exception {

        AuthenticatedMerchant merchant = createMerchant();

        when(secretFingerprintService.generate(SECRET_KEY))
                .thenReturn(FINGERPRINT);

        cacheService.put(API_KEY, SECRET_KEY, merchant);

        verify(secretFingerprintService).generate(SECRET_KEY);

        verify(valueOperations).set(
                eq(CACHE_KEY),
                anyString(),
                eq(CACHE_TTL)
        );

        // Verify that the serialized cache data contains
        // the fingerprint and merchant, but not the plaintext secret.
        var jsonCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);

        verify(valueOperations).set(
                eq(CACHE_KEY),
                jsonCaptor.capture(),
                eq(CACHE_TTL)
        );

        String storedJson = jsonCaptor.getValue();

        assertTrue(storedJson.contains(FINGERPRINT));
        assertTrue(storedJson.contains("MER_PUBLIC_100"));

        assertFalse(storedJson.contains(SECRET_KEY));
    }

    @Test
    void shouldThrowExceptionWhenCacheSerializationFails()
            throws Exception {

        // A valid fingerprint is generated, but Jackson serialization fails.
        ObjectMapper failingObjectMapper = mock(ObjectMapper.class);

        RedisAuthenticationCacheService service =
                new RedisAuthenticationCacheService(
                        redisTemplate,
                        failingObjectMapper,
                        secretFingerprintService,
                        CACHE_TTL
                );

        when(secretFingerprintService.generate(SECRET_KEY))
                .thenReturn(FINGERPRINT);

        when(failingObjectMapper.writeValueAsString(any()))
                .thenThrow(
                        new JsonProcessingException(
                                "Serialization failed"
                        ) {
                        }
                );

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.put(API_KEY, SECRET_KEY, createMerchant())
        );

        assertEquals(
                "Failed to serialize authentication cache entry",
                exception.getMessage()
        );

        verifyNoInteractions(valueOperations);
    }

    // =========================================================
    // EVICT AUTHENTICATION CACHE
    // =========================================================

    @Test
    void shouldDeleteAuthenticationCacheEntry() {

        cacheService.evict(API_KEY);

        verify(redisTemplate).delete(CACHE_KEY);
    }
}
