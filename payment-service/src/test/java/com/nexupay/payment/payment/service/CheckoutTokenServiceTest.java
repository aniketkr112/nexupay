package com.nexupay.payment.payment.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;


class CheckoutTokenServiceTest {

    @Test
    void shouldGenerateNonEmptyToken() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();
        String token = checkoutTokenService.generateToken();
        assertNotNull(token);
        assertFalse(token.isEmpty());
        assertEquals(43, token.length());
        assertTrue(token.matches("^[A-Za-z0-9_-]+$"));
    }

    @Test
    void shouldGenerateUniqueTokens() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        String firstToken = checkoutTokenService.generateToken();
        String secondToken = checkoutTokenService.generateToken();

        assertNotEquals(firstToken, secondToken);
    }

    @Test
    void shouldReturnSha256HashForValidToken() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        String hash = checkoutTokenService.hashToken("checkout-token-123");

        assertEquals(
                "db5d0c55f13fa0ce0f6563b91c12ff8b6b8f9dc90b1c4135ecdc4f54cc5d8f78",
                hash
        );
    }

    @Test
    void shouldReturnSameHashForSameToken() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        String firstHash = checkoutTokenService.hashToken("checkout-token-123");
        String secondHash = checkoutTokenService.hashToken("checkout-token-123");

        assertEquals(firstHash, secondHash);
    }

    @Test
    void shouldReturnDifferentHashesForDifferentTokens() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        String firstHash = checkoutTokenService.hashToken("checkout-token-123");
        String secondHash = checkoutTokenService.hashToken("checkout-token-456");

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldThrowExceptionWhenTokenIsNull() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        assertThrows(
                IllegalArgumentException.class,
                () -> checkoutTokenService.hashToken(null)
        );
    }

    @Test
    void shouldThrowExceptionWhenTokenIsBlank() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        assertThrows(
                IllegalArgumentException.class,
                () -> checkoutTokenService.hashToken("   ")
        );
    }

    @Test
    void shouldThrowExceptionWhenTokenIsEmpty() {
        CheckoutTokenService checkoutTokenService = new CheckoutTokenService();

        assertThrows(
                IllegalArgumentException.class,
                () -> checkoutTokenService.hashToken("")
        );
    }

}