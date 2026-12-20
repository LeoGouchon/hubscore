package com.leogouchon.hubscore.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Checked here rather than with Jakarta Validation: Spring Boot's failure report would print the rejected value.
@ConfigurationProperties("identity")
public record IdentityProvisioningProperties(String provisioningSecret) {
    private static final int MIN_SECRET_LENGTH = 32;

    public IdentityProvisioningProperties {
        if (provisioningSecret == null || provisioningSecret.isBlank() || provisioningSecret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalArgumentException(
                    "identity.provisioning-secret (BACKEND_PROVISIONING_SECRET) must be set to at least 32 characters");
        }
    }

    // Never print the secret.
    @Override
    public String toString() {
        return "IdentityProvisioningProperties[provisioningSecret=***]";
    }
}
