
package com.nexupay.payment.security.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RedisAuthenticationLockServiceTest {

    private RedisTemplate<String, String> redisTemplate;
    private ValueOperations<String, String> valueOperations;

    private RedisAuthenticationLockService lockService;

    @BeforeEach
    void setUp() {

        redisTemplate = mock(RedisTemplate.class);

        valueOperations = mock(ValueOperations.class);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        lockService = new RedisAuthenticationLockService(redisTemplate);
    }

    @Test
    void shouldReturnTrueWhenLockIsSuccessfullyAcquired() {

        String lockKey = "nexupay:auth:lock:pk_test_123";
        String lockValue = "unique-token-123";
        Duration ttl = Duration.ofSeconds(5);

        when(valueOperations.setIfAbsent(
                lockKey,
                lockValue,
                ttl
        )).thenReturn(true);

        boolean result = lockService.acquireLock(
                lockKey,
                lockValue,
                ttl
        );

        assertTrue(result);

        verify(valueOperations).setIfAbsent(
                lockKey,
                lockValue,
                ttl
        );
    }

    @Test
    void shouldReturnFalseWhenLockIsAlreadyAcquired() {

        String lockKey = "nexupay:auth:lock:pk_test_123";
        String lockValue = "unique-token-123";
        Duration ttl = Duration.ofSeconds(5);

        when(valueOperations.setIfAbsent(
                lockKey,
                lockValue,
                ttl
        )).thenReturn(false);

        boolean result = lockService.acquireLock(
                lockKey,
                lockValue,
                ttl
        );

        assertFalse(result);

        verify(valueOperations).setIfAbsent(
                lockKey,
                lockValue,
                ttl
        );
    }

    @Test
    void shouldReturnFalseWhenRedisReturnsNullWhileAcquiringLock() {

        String lockKey = "nexupay:auth:lock:pk_test_123";
        String lockValue = "unique-token-123";
        Duration ttl = Duration.ofSeconds(5);

        when(valueOperations.setIfAbsent(
                lockKey,
                lockValue,
                ttl
        )).thenReturn(null);

        boolean result = lockService.acquireLock(
                lockKey,
                lockValue,
                ttl
        );

        assertFalse(result);

        verify(valueOperations).setIfAbsent(
                lockKey,
                lockValue,
                ttl
        );
    }

    @Test
    void shouldReleaseLockUsingOwnerVerificationScript() {

        String lockKey = "nexupay:auth:lock:pk_test_123";
        String lockValue = "unique-token-123";

        lockService.releaseLock(lockKey, lockValue);

        verify(redisTemplate).execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(lockKey)),
                eq(lockValue)
        );
    }
}
