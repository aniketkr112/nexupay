package com.nexupay.payment.common.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class WebhookUrlValidatorTest {

    @Test
    void shouldRejectHttpUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("http://example.com/webhook")
        );
    }

    @Test
    void shouldRejectUrlContainingCredentials() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(
                        "https://user:password@example.com/webhook"
                )
        );
    }

    @Test
    void shouldRejectLocalhostUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://localhost/webhook")
        );
    }

    @Test
    void shouldRejectLocalhostSubdomain() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://api.localhost/webhook")
        );
    }

    @Test
    void shouldRejectLoopbackIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://127.0.0.1/webhook")
        );
    }

    @Test
    void shouldRejectPrivateIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://192.168.1.10/webhook")
        );
    }

    @Test
    void shouldRejectAnyLocalIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://0.0.0.0/webhook")
        );
    }

    @Test
    void shouldRejectLinkLocalIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://169.254.0.1/webhook")
        );
    }

    @Test
    void shouldRejectMulticastIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://224.0.0.1/webhook")
        );
    }

    @Test
    void shouldRejectUrlWithoutHost() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https:///webhook")
        );
    }

    @Test
    void shouldRejectMalformedUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("https://exa mple.com/webhook")
        );
    }

    @Test
    void shouldAcceptPublicIpAddress() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertDoesNotThrow(
                () -> validator.validate("https://8.8.8.8/webhook")
        );
    }

    @Test
    void shouldAcceptUppercaseHttpsScheme() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertDoesNotThrow(
                () -> validator.validate("HTTPS://8.8.8.8/webhook")
        );
    }

    @Test
    void shouldRejectUnsupportedScheme() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("ftp://8.8.8.8/webhook")
        );
    }

    @Test
    void shouldRejectEmptyUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("")
        );
    }

    @Test
    void shouldRejectBlankUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate("   ")
        );
    }

    @Test
    void shouldRejectNullUrl() {
        WebhookUrlValidator validator = new WebhookUrlValidator();

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(null)
        );
    }
}
