
package com.nexupay.payment.security.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisRateLimitServiceTest {

    private RedisTemplate<String, String> redisTemplate;
    private RateLimitProperties rateLimitProperties;

    private RedisRateLimitService redisRateLimitService;

    @BeforeEach
    void setUp() {

        redisTemplate = mock(RedisTemplate.class);

        rateLimitProperties = new RateLimitProperties();

        rateLimitProperties.setCapacity(10);
        rateLimitProperties.setRefillRate(2);

        redisRateLimitService = new RedisRateLimitService(
                redisTemplate,
                rateLimitProperties
        );
    }

    @Test
    void shouldAllowRequestWhenRedisReturnsOne() {

        Long merchantId = 100L;

        String expectedRedisKey =
                "nexupay:rate-limit:merchant:100";

        when(redisTemplate.execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        )).thenReturn(1L);

        boolean result = redisRateLimitService.tryAcquire(merchantId);

        assertTrue(result);

        verify(redisTemplate).execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        );
    }

    @Test
    void shouldRejectRequestWhenRedisReturnsZero() {

        Long merchantId = 100L;

        String expectedRedisKey =
                "nexupay:rate-limit:merchant:100";

        when(redisTemplate.execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        )).thenReturn(0L);

        boolean result = redisRateLimitService.tryAcquire(merchantId);

        assertFalse(result);

        verify(redisTemplate).execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        );
    }

    @Test
    void shouldRejectRequestWhenRedisReturnsNull() {

        Long merchantId = 100L;

        String expectedRedisKey =
                "nexupay:rate-limit:merchant:100";

        when(redisTemplate.execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        )).thenReturn(null);

        boolean result = redisRateLimitService.tryAcquire(merchantId);

        assertFalse(result);

        verify(redisTemplate).execute(
                any(DefaultRedisScript.class),
                eq(Collections.singletonList(expectedRedisKey)),
                any(Object[].class)
        );
    }
}
