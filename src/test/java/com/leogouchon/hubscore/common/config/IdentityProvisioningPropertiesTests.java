package com.leogouchon.hubscore.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityProvisioningPropertiesTests {
    private static final String WEAK_SECRET = "hubscore-secret";
    private static final String EXPECTED_MESSAGE =
            "identity.provisioning-secret (BACKEND_PROVISIONING_SECRET) must be set to at least 32 characters";

    @Test
    void should_reject_secret_when_secret_is_null() {
        assertThatThrownBy(() -> new IdentityProvisioningProperties(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(EXPECTED_MESSAGE);
    }

    @Test
    void should_reject_secret_when_secret_is_empty() {
        assertThatThrownBy(() -> new IdentityProvisioningProperties(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(EXPECTED_MESSAGE);
    }

    @Test
    void should_reject_secret_when_secret_is_blank() {
        assertThatThrownBy(() -> new IdentityProvisioningProperties(" ".repeat(32)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(EXPECTED_MESSAGE);
    }

    @Test
    void should_reject_secret_when_secret_has_31_characters() {
        assertThatThrownBy(() -> new IdentityProvisioningProperties("a".repeat(31)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(EXPECTED_MESSAGE);
    }

    @Test
    void should_reject_secret_without_value_in_message_when_secret_is_former_default() {
        assertThatThrownBy(() -> new IdentityProvisioningProperties(WEAK_SECRET))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(EXPECTED_MESSAGE)
                .message().doesNotContain(WEAK_SECRET);
    }

    @Test
    void should_accept_secret_when_secret_has_32_characters() {
        String secret = "a".repeat(32);

        IdentityProvisioningProperties properties = new IdentityProvisioningProperties(secret);

        assertThat(properties.provisioningSecret()).isEqualTo(secret);
        assertThat(properties.toString()).doesNotContain(secret);
    }

    @Test
    void should_fail_startup_without_secret_value_in_message_when_secret_is_weak() {
        new ApplicationContextRunner()
                .withUserConfiguration(PropertiesConfiguration.class)
                .withPropertyValues("identity.provisioning-secret=" + WEAK_SECRET)
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable failure = context.getStartupFailure();
                    assertThat(failure).hasRootCauseInstanceOf(IllegalArgumentException.class)
                            .hasRootCauseMessage(EXPECTED_MESSAGE);
                    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                        assertThat(String.valueOf(cause.getMessage())).doesNotContain(WEAK_SECRET);
                        assertThat(cause.toString()).doesNotContain(WEAK_SECRET);
                        // Spring Boot's failure report prints the bound property of a BindException
                        if (cause instanceof BindException bindException && bindException.getProperty() != null) {
                            assertThat(String.valueOf(bindException.getProperty().getValue())).doesNotContain(WEAK_SECRET);
                        }
                    }
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(IdentityProvisioningProperties.class)
    static class PropertiesConfiguration {
    }
}
