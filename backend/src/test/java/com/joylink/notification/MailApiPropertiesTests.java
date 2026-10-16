package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class MailApiPropertiesTests {
    private final ApplicationContextRunner contexts = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class)).withUserConfiguration(PropertiesConfig.class);

    @Test void usesFiniteTimeoutsAndNoImplicitPlatformCredentials() {
        contexts.run(context -> {
            assertThat(context).hasNotFailed();
            var properties = context.getBean(MailApiProperties.class);
            assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(3));
            assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(10));
        });
        var defaults = new MailApiProperties();
        assertThat(defaults.getApiBase()).isEmpty();
        assertThat(defaults.getApiKey()).isEmpty();
    }

    @Test void bindsConfiguredTimeoutsAndEndpoint() {
        contexts.withPropertyValues("joylink.mail.api-base=http://127.0.0.1:12345/api",
                "joylink.mail.api-key=local-test-key", "joylink.mail.connect-timeout=750ms",
                "joylink.mail.read-timeout=4s").run(context -> {
            assertThat(context).hasNotFailed();
            var properties = context.getBean(MailApiProperties.class);
            assertThat(properties.getApiBase()).isEqualTo("http://127.0.0.1:12345/api");
            assertThat(properties.getApiKey()).isEqualTo("local-test-key");
            assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofMillis(750));
            assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(4));
        });
    }

    @Test void refusesZeroTimeoutInsteadOfWaitingForever() {
        contexts.withPropertyValues("joylink.mail.read-timeout=0ms").run(context -> assertThat(context).hasFailed());
        contexts.withPropertyValues("joylink.mail.connect-timeout=0ms").run(context -> assertThat(context).hasFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MailApiProperties.class)
    static class PropertiesConfig {}
}
