
package com.nexupay.payment.merchant.entity;

import com.nexupay.payment.common.enums.MerchantStatus;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MerchantTest {

    private CreateMerchantRequest createRequest() {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("Test Business");
        request.setEmail("merchant@example.com");
        request.setPhone("9876543210");

        return request;
    }

    @Test
    void shouldCreateMerchantWithCorrectDetails() {

        Merchant merchant = Merchant.create(
                "MER_TEST_123",
                createRequest()
        );

        assertEquals("MER_TEST_123", merchant.getMerchantId());
        assertEquals("Test Business", merchant.getBusinessName());
        assertEquals("merchant@example.com", merchant.getEmail());
        assertEquals("9876543210", merchant.getPhone());

        assertEquals(MerchantStatus.ACTIVE, merchant.getStatus());

        assertNull(merchant.getWebhookUrl());
    }

    @Test
    void shouldUpdateMerchantWebhookUrl() {

        Merchant merchant = Merchant.create(
                "MER_TEST_123",
                createRequest()
        );

        String webhookUrl = "https://merchant.example.com/webhook";

        merchant.updateWebhookUrl(webhookUrl);

        assertEquals(webhookUrl, merchant.getWebhookUrl());
    }

    @Test
    void shouldInitializeTimestampsBeforePersistence() {

        Merchant merchant = Merchant.create(
                "MER_TEST_123",
                createRequest()
        );

        merchant.prePersist();

        assertNotNull(merchant.getCreatedAt());
        assertNotNull(merchant.getUpdatedAt());
    }

    @Test
    void shouldInitializeUpdatedAtBeforeUpdate() {

        Merchant merchant = Merchant.create(
                "MER_TEST_123",
                createRequest()
        );

        merchant.preUpdate();

        assertNotNull(merchant.getUpdatedAt());
    }
}
