
package com.nexupay.payment.common.validation;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;

@Component
public class WebhookUrlValidator {

    public void validate(String webhookUrl) {

        try {
            URI uri = URI.create(webhookUrl);

            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                throw new IllegalArgumentException("Only HTTPS URLs are allowed");
            }

            String host = uri.getHost();

            if (host == null || host.isBlank()) {
                throw new IllegalArgumentException("Invalid webhook host");
            }

            if (uri.getUserInfo() != null) {
                throw new IllegalArgumentException("URL credentials are not allowed");
            }

            if (host.equalsIgnoreCase("localhost")
                    || host.endsWith(".localhost")) {
                throw new IllegalArgumentException("Localhost is not allowed");
            }

            InetAddress[] addresses = InetAddress.getAllByName(host);

            if (addresses.length == 0) {
                throw new IllegalArgumentException("Host could not be resolved");
            }

            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {

                    throw new IllegalArgumentException(
                            "Webhook URL points to a restricted address"
                    );
                }
            }

        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    "Invalid or unsafe webhook URL",
                    ex
            );
        }
    }
}
