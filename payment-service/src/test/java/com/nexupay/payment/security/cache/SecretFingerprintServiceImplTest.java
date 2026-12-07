package com.nexupay.payment.security.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SecretFingerprintServiceImplTest {

    @Test
    void shouldGenerateCorrectHmacFingerprint() {
        SecretFingerprintServiceImpl service =
                new SecretFingerprintServiceImpl("nexupay-test-signing-key");

        String fingerprint = service.generate("api-secret-123");

        assertEquals(
                "2c47ba3ad7dbbb232f049277536820ff5cabc1d08aad19a825bc43fd172e2c85",
                fingerprint
        );
    }

    @Test
    void shouldReturnSameFingerprintForSameInputAndKey() {
        SecretFingerprintServiceImpl service =
                new SecretFingerprintServiceImpl("nexupay-test-signing-key");

        String firstFingerprint = service.generate("api-secret-123");
        String secondFingerprint = service.generate("api-secret-123");

        assertEquals(firstFingerprint, secondFingerprint);
    }

    @Test
    void shouldReturnDifferentFingerprintsForDifferentInputs() {
        SecretFingerprintServiceImpl service =
                new SecretFingerprintServiceImpl("nexupay-test-signing-key");

        String firstFingerprint = service.generate("api-secret-123");
        String secondFingerprint = service.generate("api-secret-456");

        assertNotEquals(firstFingerprint, secondFingerprint);
    }

    @Test
    void shouldReturnDifferentFingerprintsForDifferentSigningKeys() {
        SecretFingerprintServiceImpl firstService =
                new SecretFingerprintServiceImpl("first-test-signing-key");

        SecretFingerprintServiceImpl secondService =
                new SecretFingerprintServiceImpl("second-test-signing-key");

        String firstFingerprint = firstService.generate("api-secret-123");
        String secondFingerprint = secondService.generate("api-secret-123");

        assertNotEquals(firstFingerprint, secondFingerprint);
    }

    @Test
    void shouldGenerateFingerprintWithCorrectLengthAndFormat() {
        SecretFingerprintServiceImpl service =
                new SecretFingerprintServiceImpl("nexupay-test-signing-key");

        String fingerprint = service.generate("api-secret-123");

        assertEquals(64, fingerprint.length());
        assertTrue(fingerprint.matches("^[0-9a-f]{64}$"));
    }
}
