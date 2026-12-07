package com.nexupay.payment.merchant.service;
import com.nexupay.payment.common.exception.MerchantNotFoundException;
import com.nexupay.payment.common.validation.WebhookUrlValidator;
import com.nexupay.payment.merchant.dto.request.CreateMerchantRequest;
import com.nexupay.payment.merchant.dto.request.UpdateWebhookRequest;
import com.nexupay.payment.merchant.dto.response.CreateMerchantResponse;
import com.nexupay.payment.merchant.entity.Merchant;
import com.nexupay.payment.merchant.repository.MerchantRepository;
import com.nexupay.payment.security.auth.AuthenticatedMerchant;
import com.nexupay.payment.security.bloom.SharedApiKeySetService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;



@Service
@RequiredArgsConstructor
public class MerchantService {

    private final MerchantRepository merchantRepository;
    private final MerchantCreationTransactionService merchantCreationTransactionService;
    private final SharedApiKeySetService sharedApiKeySetService;
    private final WebhookUrlValidator webhookUrlValidator;


    @Transactional
    public CreateMerchantResponse createMerchant(CreateMerchantRequest request){
        // The database transaction commits before this returns.
        CreateMerchantResponse response =
                merchantCreationTransactionService.createMerchant(request);

        // Register the key before exposing credentials to the merchant.
        sharedApiKeySetService.add(response.getApiKey());

        return response;
    }

    @Transactional
    public void updateWebhookUrl(
            AuthenticatedMerchant authenticatedMerchant,
            UpdateWebhookRequest request) {

        webhookUrlValidator.validate(request.getWebhookUrl());

        Merchant merchant = merchantRepository
                .findById(authenticatedMerchant.getId())
                .orElseThrow(() ->
                        new MerchantNotFoundException(
                                authenticatedMerchant.getId()
                        )
                );

        merchant.updateWebhookUrl(request.getWebhookUrl());
    }
}
