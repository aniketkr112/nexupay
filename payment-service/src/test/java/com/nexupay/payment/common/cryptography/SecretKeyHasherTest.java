package com.nexupay.payment.common.cryptography;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class SecretKeyHasherTest {

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    private final SecretKeyHasher secretKeyHasher =
            new SecretKeyHasher(passwordEncoder);


    @Test
    void shouldGenerateHashForSecretKey() {

        String secretKey = "nexupay-test-secret-key-123";

        String hashedSecretKey = secretKeyHasher.hash(secretKey);

        assertNotNull(hashedSecretKey);
        assertFalse(hashedSecretKey.isBlank());
        assertNotEquals(secretKey, hashedSecretKey);
    }

    @Test
    void shouldMatchCorrectSecretKey() {

        String secretKey = "nexupay-test-secret-key-123";

        String hashedSecretKey = secretKeyHasher.hash(secretKey);

        boolean result = secretKeyHasher.match(
                secretKey,
                hashedSecretKey
        );

        assertTrue(result);
    }

    @Test
    void shouldRejectIncorrectSecretKey() {

        String secretKey = "nexupay-test-secret-key-123";
        String incorrectSecretKey = "wrong-secret-key";

        String hashedSecretKey = secretKeyHasher.hash(secretKey);

        boolean result = secretKeyHasher.match(
                incorrectSecretKey,
                hashedSecretKey
        );

        assertFalse(result);
    }
}