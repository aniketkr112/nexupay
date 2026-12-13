
package com.nexupay.payment.security.bloom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SharedApiKeySetServiceTest {

    private static final String REDIS_KEY = "nexupay:api-keys:known";
    private static final String API_KEY = "pk_test_123456789";

    private StringRedisTemplate stringRedisTemplate;
    private SetOperations<String, String> setOperations;

    private SharedApiKeySetService sharedApiKeySetService;

    @BeforeEach
    void setUp() {

        stringRedisTemplate = mock(StringRedisTemplate.class);

        setOperations = mock(SetOperations.class);

        when(stringRedisTemplate.opsForSet())
                .thenReturn(setOperations);

        sharedApiKeySetService =
                new SharedApiKeySetService(stringRedisTemplate);
    }

    // =========================================================
    // ADD API KEY
    // =========================================================

    @Test
    void shouldAddApiKeySuccessfully() {

        when(setOperations.add(REDIS_KEY, API_KEY))
                .thenReturn(1L);

        assertDoesNotThrow(
                () -> sharedApiKeySetService.add(API_KEY)
        );

        verify(setOperations).add(REDIS_KEY, API_KEY);
    }

    @Test
    void shouldNotRetryWhenApiKeyAlreadyExists() {

        when(setOperations.add(REDIS_KEY, API_KEY))
                .thenReturn(0L);

        assertDoesNotThrow(
                () -> sharedApiKeySetService.add(API_KEY)
        );

        verify(setOperations, times(1))
                .add(REDIS_KEY, API_KEY);
    }

    @Test
    void shouldRetryWhenRedisAddInitiallyFails() {

        when(setOperations.add(REDIS_KEY, API_KEY))
                .thenThrow(new RuntimeException("Redis unavailable"))
                .thenReturn(1L);

        assertDoesNotThrow(
                () -> sharedApiKeySetService.add(API_KEY)
        );

        verify(setOperations, times(2))
                .add(REDIS_KEY, API_KEY);
    }

    @Test
    void shouldThrowExceptionAfterAllRedisAddAttemptsFail() {

        RuntimeException finalFailure =
                new RuntimeException("Redis unavailable");

        when(setOperations.add(REDIS_KEY, API_KEY))
                .thenThrow(new RuntimeException("First failure"))
                .thenThrow(new RuntimeException("Second failure"))
                .thenThrow(finalFailure);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> sharedApiKeySetService.add(API_KEY)
        );

        assertEquals(
                "Failed to register API key in Redis after 3 attempts",
                exception.getMessage()
        );

        assertSame(finalFailure, exception.getCause());

        verify(setOperations, times(3))
                .add(REDIS_KEY, API_KEY);
    }

    // =========================================================
    // CHECK API KEY
    // =========================================================

    @Test
    void shouldReturnTrueWhenApiKeyExists() {

        when(setOperations.isMember(REDIS_KEY, API_KEY))
                .thenReturn(true);

        boolean result =
                sharedApiKeySetService.contains(API_KEY);

        assertTrue(result);

        verify(setOperations).isMember(REDIS_KEY, API_KEY);
    }

    @Test
    void shouldReturnFalseWhenApiKeyDoesNotExist() {

        when(setOperations.isMember(REDIS_KEY, API_KEY))
                .thenReturn(false);

        boolean result =
                sharedApiKeySetService.contains(API_KEY);

        assertFalse(result);

        verify(setOperations).isMember(REDIS_KEY, API_KEY);
    }

    @Test
    void shouldThrowExceptionWhenRedisReturnsNullForMembershipCheck() {

        when(setOperations.isMember(REDIS_KEY, API_KEY))
                .thenReturn(null);

        assertThrows(
                IllegalStateException.class,
                () -> sharedApiKeySetService.contains(API_KEY)
        );

        verify(setOperations).isMember(REDIS_KEY, API_KEY);
    }
}
