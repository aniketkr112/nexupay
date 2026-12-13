
package com.nexupay.payment.security.bloom;

import com.nexupay.payment.common.enums.CredentialStatus;
import com.nexupay.payment.common.enums.Environment;
import com.nexupay.payment.credential.entity.ApiCredential;
import com.nexupay.payment.credential.repository.ApiCredentialRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApiKeyBloomFilterServiceImplTest {

    private ApiCredentialRepository apiCredentialRepository;
    private ApiKeyBloomFilterServiceImpl bloomFilterService;

    @BeforeEach
    void setUp() {

        apiCredentialRepository =
                mock(ApiCredentialRepository.class);

        bloomFilterService =
                new ApiKeyBloomFilterServiceImpl(
                        apiCredentialRepository
                );
    }

    private ApiCredential createCredential(
            String credentialId,
            String apiKey
    ) {

        return new ApiCredential(
                credentialId,
                "Test Credential",
                null,
                apiKey,
                "hashed-secret",
                Environment.SANDBOX,
                CredentialStatus.ACTIVE
        );
    }

    // =========================================================
    // ADD API KEY
    // =========================================================

    @Test
    void shouldRecognizeApiKeyAfterAddingIt() {

        String apiKey = "pk_test_new_123";

        bloomFilterService.add(apiKey);

        assertTrue(
                bloomFilterService.mightContains(apiKey)
        );
    }

    // =========================================================
    // REBUILD BLOOM FILTER
    // =========================================================

    @Test
    void shouldLoadActiveApiKeysDuringRebuild() {

        ApiCredential firstCredential = createCredential(
                "CRED_101",
                "pk_test_existing_101"
        );

        ApiCredential secondCredential = createCredential(
                "CRED_102",
                "pk_live_existing_102"
        );

        when(apiCredentialRepository.findAllByStatus(
                CredentialStatus.ACTIVE
        )).thenReturn(
                List.of(firstCredential, secondCredential)
        );

        bloomFilterService.rebuild();

        assertTrue(
                bloomFilterService.mightContains(
                        "pk_test_existing_101"
                )
        );

        assertTrue(
                bloomFilterService.mightContains(
                        "pk_live_existing_102"
                )
        );

        verify(apiCredentialRepository)
                .findAllByStatus(CredentialStatus.ACTIVE);
    }

    // =========================================================
    // INITIALIZATION
    // =========================================================

    @Test
    void shouldInitializeBloomFilterFromDatabase() {

        ApiCredential credential = createCredential(
                "CRED_103",
                "pk_test_initial_103"
        );

        when(apiCredentialRepository.findAllByStatus(
                CredentialStatus.ACTIVE
        )).thenReturn(List.of(credential));

        bloomFilterService.initialize();

        assertTrue(
                bloomFilterService.mightContains(
                        "pk_test_initial_103"
                )
        );

        verify(apiCredentialRepository)
                .findAllByStatus(CredentialStatus.ACTIVE);
    }

    // =========================================================
    // EMPTY DATABASE
    // =========================================================

    @Test
    void shouldHandleEmptyActiveCredentialListDuringRebuild() {

        when(apiCredentialRepository.findAllByStatus(
                CredentialStatus.ACTIVE
        )).thenReturn(List.of());

        assertDoesNotThrow(
                () -> bloomFilterService.rebuild()
        );

        verify(apiCredentialRepository)
                .findAllByStatus(CredentialStatus.ACTIVE);
    }
}
