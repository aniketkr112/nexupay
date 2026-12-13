
package com.nexupay.payment.merchant.service;

import com.nexupay.payment.common.validation.WebhookUrlValidator;

import com.nexupay.payment.common.exception.MerchantNotFoundException;

import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.dto.request.UpdateWebhookRequest;
import com.nexupay.payment.merchant.dto.response.CreateMerchantResponse;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;

import com.nexupay.payment.security.auth.AuthenticatedMerchant;
import com.nexupay.payment.security.bloom.SharedApiKeySetService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantServiceTest {

    private static final Long MERCHANT_ID = 100L;

    private static final String WEBHOOK_URL =
            "https://merchant.example.com/webhook";

    private MerchantRepository merchantRepository;

    private MerchantCreationTransactionService merchantCreationService;

    private SharedApiKeySetService sharedApiKeySetService;

    private WebhookUrlValidator webhookUrlValidator;

    private MerchantService merchantService;

    @BeforeEach
    void setUp() {

        merchantRepository = mock(MerchantRepository.class);

        merchantCreationService =
                mock(MerchantCreationTransactionService.class);

        sharedApiKeySetService =
                mock(SharedApiKeySetService.class);

        webhookUrlValidator = mock(WebhookUrlValidator.class);

        merchantService = new MerchantService(
                merchantRepository,
                merchantCreationService,
                sharedApiKeySetService,
                webhookUrlValidator
        );
    }

    private CreateMerchantRequest createMerchantRequest() {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("Test Business");
        request.setEmail("merchant@example.com");
        request.setPhone("9876543210");

        return request;
    }

    private UpdateWebhookRequest createWebhookRequest(String url) {

        UpdateWebhookRequest request = new UpdateWebhookRequest();

        ReflectionTestUtils.setField(request, "webhookUrl", url);

        return request;
    }

    private AuthenticatedMerchant createAuthenticatedMerchant() {

        return new AuthenticatedMerchant(
                MERCHANT_ID,
                "MER_PUBLIC_100"
        );
    }

    @Test
    void shouldCreateMerchantAndRegisterApiKey() {

        CreateMerchantRequest request = createMerchantRequest();

        CreateMerchantResponse expectedResponse =
                new CreateMerchantResponse();

        expectedResponse.setMerchantId("MER_TEST_123");
        expectedResponse.setCredentialId("CRED_TEST_123");
        expectedResponse.setApiKey("pk_test_generated123");
        expectedResponse.setSecretKey("sk_test_generated123");

        when(merchantCreationService.createMerchant(request))
                .thenReturn(expectedResponse);

        CreateMerchantResponse actualResponse =
                merchantService.createMerchant(request);

        assertNotNull(actualResponse);

        assertSame(expectedResponse, actualResponse);

        assertEquals(
                "MER_TEST_123",
                actualResponse.getMerchantId()
        );

        assertEquals(
                "pk_test_generated123",
                actualResponse.getApiKey()
        );

        verify(merchantCreationService).createMerchant(request);

        verify(sharedApiKeySetService)
                .add("pk_test_generated123");
    }

    @Test
    void shouldNotRegisterApiKeyWhenMerchantCreationFails() {

        CreateMerchantRequest request = createMerchantRequest();

        when(merchantCreationService.createMerchant(request))
                .thenThrow(new IllegalStateException("Merchant creation failed"));

        assertThrows(
                IllegalStateException.class,
                () -> merchantService.createMerchant(request)
        );

        verify(merchantCreationService).createMerchant(request);

        verifyNoInteractions(sharedApiKeySetService);
    }

    @Test
    void shouldValidateAndUpdateMerchantWebhookUrl() {

        AuthenticatedMerchant authenticatedMerchant =
                createAuthenticatedMerchant();

        UpdateWebhookRequest request =
                createWebhookRequest(WEBHOOK_URL);

        Merchant merchant = Merchant.create(
                "MER_TEST_123",
                createMerchantRequest()
        );

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.of(merchant));

        merchantService.updateWebhookUrl(
                authenticatedMerchant,
                request
        );

        assertEquals(WEBHOOK_URL, merchant.getWebhookUrl());

        verify(webhookUrlValidator).validate(WEBHOOK_URL);

        verify(merchantRepository).findById(MERCHANT_ID);
    }

    @Test
    void shouldThrowMerchantNotFoundWhenUpdatingWebhookUrl() {

        AuthenticatedMerchant authenticatedMerchant =
                createAuthenticatedMerchant();

        UpdateWebhookRequest request =
                createWebhookRequest(WEBHOOK_URL);

        when(merchantRepository.findById(MERCHANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                MerchantNotFoundException.class,
                () -> merchantService.updateWebhookUrl(
                        authenticatedMerchant,
                        request
                )
        );

        verify(webhookUrlValidator).validate(WEBHOOK_URL);

        verify(merchantRepository).findById(MERCHANT_ID);
    }

    @Test
    void shouldRejectInvalidWebhookUrlBeforeRepositoryLookup() {

        AuthenticatedMerchant authenticatedMerchant =
                createAuthenticatedMerchant();

        UpdateWebhookRequest request =
                createWebhookRequest(WEBHOOK_URL);

        doThrow(new IllegalArgumentException("Invalid webhook URL"))
                .when(webhookUrlValidator)
                .validate(WEBHOOK_URL);

        assertThrows(
                IllegalArgumentException.class,
                () -> merchantService.updateWebhookUrl(
                        authenticatedMerchant,
                        request
                )
        );

        verify(webhookUrlValidator).validate(WEBHOOK_URL);

        verifyNoInteractions(merchantRepository);
    }
}
