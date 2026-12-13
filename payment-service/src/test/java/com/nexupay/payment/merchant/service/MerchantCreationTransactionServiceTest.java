
package com.nexupay.payment.merchant.service;

import com.nexupay.payment.common.cryptography.SecretKeyHasher;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.common.exception.MerchantAlreadyExistsException;
import com.nexupay.payment.common.util.IdGeneration;

import com.nexupay.payment.credential.repository.ApiCredentialRepository;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.dto.response.CreateMerchantResponse;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.outbox.repository.OutboxEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantCreationTransactionServiceTest {

    private MerchantRepository merchantRepository;
    private ApiCredentialRepository apiCredentialRepository;
    private IdGeneration idGeneration;
    private SecretKeyHasher secretKeyHasher;
    private OutboxEventRepository outboxEventRepository;

    private MerchantCreationTransactionService service;

    @BeforeEach
    void setUp() {

        merchantRepository = mock(MerchantRepository.class);
        apiCredentialRepository = mock(ApiCredentialRepository.class);
        idGeneration = mock(IdGeneration.class);
        secretKeyHasher = mock(SecretKeyHasher.class);
        outboxEventRepository = mock(OutboxEventRepository.class);

        service = new MerchantCreationTransactionService(
                merchantRepository,
                apiCredentialRepository,
                idGeneration,
                secretKeyHasher,
                outboxEventRepository
        );
    }

    private CreateMerchantRequest createRequest() {

        CreateMerchantRequest request = new CreateMerchantRequest();

        request.setBusinessName("Test Business");
        request.setEmail("merchant@example.com");
        request.setPhone("9876543210");

        return request;
    }

    @Test
    void shouldCreateMerchantWithInitialCredentialAndOutboxEvent() {

        CreateMerchantRequest request = createRequest();

        when(merchantRepository.findByEmail(request.getEmail()))
                .thenReturn(Optional.empty());

        when(idGeneration.generateMerchantId())
                .thenReturn("MER_TEST_123");

        when(idGeneration.generateApiKey(Environment.SANDBOX))
                .thenReturn("pk_test_generated123");

        when(idGeneration.generateSecretKey(Environment.SANDBOX))
                .thenReturn("sk_test_generated123");

        when(idGeneration.generateCredentialId())
                .thenReturn("CRED_TEST_123");

        when(secretKeyHasher.hash("sk_test_generated123"))
                .thenReturn("bcrypt_hashed_secret");

        Merchant savedMerchant = Merchant.create(
                "MER_TEST_123",
                request
        );

        when(merchantRepository.save(any(Merchant.class)))
                .thenReturn(savedMerchant);

        CreateMerchantResponse response =
                service.createMerchant(request);

        assertNotNull(response);

        assertEquals("MER_TEST_123", response.getMerchantId());
        assertEquals("CRED_TEST_123", response.getCredentialId());
        assertEquals("pk_test_generated123", response.getApiKey());
        assertEquals("sk_test_generated123", response.getSecretKey());

        verify(merchantRepository).findByEmail("merchant@example.com");

        verify(merchantRepository).save(any(Merchant.class));

        verify(secretKeyHasher).hash("sk_test_generated123");

        verify(apiCredentialRepository).save(
                any(com.nexupay.payment.credential.entity.ApiCredential.class)
        );

        verify(outboxEventRepository).save(
                any(com.nexupay.payment.outbox.entity.OutboxEvent.class)
        );
    }

    @Test
    void shouldThrowExceptionWhenMerchantEmailAlreadyExists() {

        CreateMerchantRequest request = createRequest();

        Merchant existingMerchant = Merchant.create(
                "MER_EXISTING_123",
                request
        );

        when(merchantRepository.findByEmail(request.getEmail()))
                .thenReturn(Optional.of(existingMerchant));

        assertThrows(
                MerchantAlreadyExistsException.class,
                () -> service.createMerchant(request)
        );

        verify(merchantRepository).findByEmail("merchant@example.com");

        verify(merchantRepository, never())
                .save(any(Merchant.class));

        verifyNoInteractions(
                apiCredentialRepository,
                idGeneration,
                secretKeyHasher,
                outboxEventRepository
        );
    }
}
