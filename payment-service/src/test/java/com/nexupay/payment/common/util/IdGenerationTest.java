package com.nexupay.payment.common.util;

import com.nexupay.payment.common.enums.Environment;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class IdGenerationTest {

    private final IdGeneration idGeneration = new IdGeneration();

    @Test
    void shouldGenerateMerchantIdWithCorrectPrefix() {

        String id = idGeneration.generateMerchantId();

        assertTrue(id.startsWith("MER_"));
        assertTrue(id.length() > 4);
    }

    @Test
    void shouldGenerateSandboxApiKeyWithCorrectPrefix() {

        String apiKey = idGeneration.generateApiKey(Environment.SANDBOX);

        assertTrue(apiKey.startsWith("pk_test_"));
        assertTrue(apiKey.length() > "pk_test_".length());
    }

    @Test
    void shouldGenerateProductionApiKeyWithCorrectPrefix() {

        String apiKey = idGeneration.generateApiKey(Environment.PRODUCTION);

        assertTrue(apiKey.startsWith("pk_live_"));
        assertTrue(apiKey.length() > "pk_live_".length());
    }

    @Test
    void shouldGenerateSandboxSecretKeyWithCorrectPrefix() {

        String secretKey = idGeneration.generateSecretKey(Environment.SANDBOX);

        assertTrue(secretKey.startsWith("sk_test_"));
        assertTrue(secretKey.length() > "sk_test_".length());
    }

    @Test
    void shouldGenerateProductionSecretKeyWithCorrectPrefix() {

        String secretKey = idGeneration.generateSecretKey(Environment.PRODUCTION);

        assertTrue(secretKey.startsWith("sk_live_"));
        assertTrue(secretKey.length() > "sk_live_".length());
    }

    @Test
    void shouldGenerateCredentialIdWithCorrectPrefix() {

        String id = idGeneration.generateCredentialId();

        assertTrue(id.startsWith("CRED_"));
        assertTrue(id.length() > 5);
    }

    @Test
    void shouldGeneratePaymentIdWithCorrectPrefix() {

        String id = idGeneration.generatePaymentId();

        assertTrue(id.startsWith("PAY_"));
        assertTrue(id.length() > 4);
    }

    @Test
    void shouldGeneratePaymentAttemptIdWithCorrectPrefix() {

        String id = idGeneration.generatePaymentAttemptId();

        assertTrue(id.startsWith("ATT_"));
        assertTrue(id.length() > 4);
    }

    @Test
    void shouldGenerateBankReferenceIdWithCorrectPrefix() {

        String id = idGeneration.generateBankReferenceId();

        assertTrue(id.startsWith("BANK_"));
        assertTrue(id.length() > 5);
    }

    @Test
    void shouldGenerateRefundIdWithCorrectPrefix() {

        String id = idGeneration.generateRefundId();

        assertTrue(id.startsWith("REFU_"));
        assertTrue(id.length() > 5);
    }
}