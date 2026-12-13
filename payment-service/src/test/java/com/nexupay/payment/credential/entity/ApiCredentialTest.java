
package com.nexupay.payment.credential.entity;

import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.merchant.entity.Merchant;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ApiCredentialTest {

    @Test
    void shouldCreateCredentialWithCorrectDetails() {

        Merchant merchant = mock(Merchant.class);

        ApiCredential credential = new ApiCredential(
                "CRED_TEST_123",
                "Payment API",
                merchant,
                "pk_test_generated123",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertEquals("CRED_TEST_123", credential.getCredentialId());
        assertEquals("Payment API", credential.getName());

        assertSame(merchant, credential.getMerchant());

        assertEquals("pk_test_generated123", credential.getApiKey());
        assertEquals("hashed_secret", credential.getSecretKeyHash());

        assertEquals(Environment.SANDBOX, credential.getEnvironment());
        assertEquals(CredentialStatus.ACTIVE, credential.getStatus());
    }

    @Test
    void shouldCreateInitialCredentialWithDefaultName() {

        Merchant merchant = mock(Merchant.class);

        ApiCredential credential = new ApiCredential(
                "CRED_INITIAL_123",
                merchant,
                "pk_test_generated123",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        assertEquals("CRED_INITIAL_123", credential.getCredentialId());

        assertEquals(
                "Initial credential",
                credential.getName()
        );

        assertSame(merchant, credential.getMerchant());

        assertEquals(Environment.SANDBOX, credential.getEnvironment());
        assertEquals(CredentialStatus.ACTIVE, credential.getStatus());
    }

    @Test
    void shouldRevokeActiveCredential() {

        Merchant merchant = mock(Merchant.class);

        ApiCredential credential = new ApiCredential(
                "CRED_TEST_123",
                "Payment API",
                merchant,
                "pk_test_generated123",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        credential.revoke();

        assertEquals(
                CredentialStatus.REVOKED,
                credential.getStatus()
        );
    }

    @Test
    void shouldInitializeTimestampsBeforePersistence() {

        Merchant merchant = mock(Merchant.class);

        ApiCredential credential = new ApiCredential(
                "CRED_TEST_123",
                merchant,
                "pk_test_generated123",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        credential.prePersist();

        assertNotNull(credential.getCreatedAt());
        assertNotNull(credential.getUpdatedAt());
    }

    @Test
    void shouldUpdateUpdatedAtWithoutChangingCreatedAt() {

        Merchant merchant = mock(Merchant.class);

        ApiCredential credential = new ApiCredential(
                "CRED_TEST_123",
                merchant,
                "pk_test_generated123",
                "hashed_secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );

        LocalDateTime originalCreatedAt =
                LocalDateTime.of(2026, 1, 1, 10, 0);

        LocalDateTime previousUpdatedAt =
                LocalDateTime.of(2026, 1, 1, 10, 0);

        credential.setCreatedAt(originalCreatedAt);
        credential.setUpdatedAt(previousUpdatedAt);

        credential.preUpdate();

        assertEquals(originalCreatedAt, credential.getCreatedAt());

        assertTrue(
                credential.getUpdatedAt().isAfter(previousUpdatedAt)
        );
    }
}
