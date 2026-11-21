package com.AbsoluteValue.RESTful;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.AbsoluteValue.RESTful.common.auth.properties.JwtProperties;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.validation.FieldError;

class JwtPropertiesBindingTests {

    private static final String[] VALID_PROPERTIES = {
            "jwt.private-key-location=classpath:private.pem",
            "jwt.public-key-locations=classpath:public.pem",
            "jwt.public-key-ids=key-1",
            "jwt.key-id=key-1",
            "jwt.issuer=issuer",
            "jwt.audience=audience",
            "jwt.access-token-expiration=15m",
            "jwt.refresh-token-expiration=14d"
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfiguration.class);
    private final ApplicationContextRunner context = runner.withPropertyValues(VALID_PROPERTIES);

    @Test
    void bindsValidPropertiesAndProtectsKeyLists() {
        context.run(result -> {
            assertThat(result).hasNotFailed();
            JwtProperties properties = result.getBean(JwtProperties.class);
            assertThat(properties.publicKeyIds()).containsExactly("key-1");
            assertThat(properties.accessTokenExpiration()).isEqualTo(Duration.ofMinutes(15));
            assertThrows(UnsupportedOperationException.class, () -> properties.publicKeyIds().add("key-2"));
            assertThrows(UnsupportedOperationException.class, () -> properties.publicKeyLocations().clear());
        });
    }

    @Test
    void rejectsMissingOrEmptyRequiredProperties() {
        assertMissing("private-key-location", "privateKeyLocation", "NotNull");
        assertMissing("public-key-locations", "publicKeyLocations", "NotEmpty");
        assertMissing("public-key-ids", "publicKeyIds", "NotEmpty");
        assertMissing("key-id", "keyId", "NotBlank");
        assertMissing("issuer", "issuer", "NotBlank");
        assertMissing("audience", "audience", "NotBlank");
        assertMissing("access-token-expiration", "accessTokenExpiration", "NotNull");
        assertMissing("refresh-token-expiration", "refreshTokenExpiration", "NotNull");
        assertValidationFailure(context.withPropertyValues("jwt.issuer= "), "issuer", "NotBlank");
        assertValidationFailure(context.withPropertyValues("jwt.audience= "), "audience", "NotBlank");
        assertInvalid("jwt.public-key-locations=", "JWT public key locations and key IDs must have the same size");
        assertInvalid("jwt.public-key-ids=", "JWT public key locations and key IDs must have the same size");
    }

    @Test
    void rejectsMismatchedKeysAndInvalidDurations() {
        assertInvalid("jwt.public-key-ids=key-1,key-2",
                "JWT public key locations and key IDs must have the same size");
        assertInvalid("jwt.key-id=missing", "JWT signing key ID must be included in the public key IDs");
        assertInvalid("jwt.access-token-expiration=0s", "Access token expiration must be positive");
        assertInvalid("jwt.access-token-expiration=-1s", "Access token expiration must be positive");
        assertInvalid("jwt.refresh-token-expiration=0s", "Refresh token expiration must be positive");
        assertInvalid("jwt.refresh-token-expiration=-1s", "Refresh token expiration must be positive");
    }

    private void assertMissing(String property, String field, String constraint) {
        String[] remaining = Arrays.stream(VALID_PROPERTIES)
                .filter(value -> !value.startsWith("jwt." + property + "="))
                .toArray(String[]::new);
        assertValidationFailure(runner.withPropertyValues(remaining), field, constraint);
    }

    private void assertValidationFailure(ApplicationContextRunner runner, String field, String constraint) {
        runner.run(result -> {
            assertThat(result).hasFailed();
            assertThat(NestedExceptionUtils.getMostSpecificCause(result.getStartupFailure()))
                    .isInstanceOfSatisfying(BindValidationException.class, failure ->
                            assertThat(failure.getValidationErrors().getAllErrors())
                                    .filteredOn(FieldError.class::isInstance)
                                    .map(FieldError.class::cast)
                                    .anySatisfy(error -> {
                                        assertThat(error.getField()).isEqualTo(field);
                                        assertThat(error.getCode()).isEqualTo(constraint);
                                    }));
        });
    }

    private void assertInvalid(String property, String message) {
        context.withPropertyValues(property).run(result -> {
            assertThat(result).hasFailed();
            assertThat(NestedExceptionUtils.getMostSpecificCause(result.getStartupFailure()))
                    .isExactlyInstanceOf(IllegalArgumentException.class)
                    .hasMessage(message);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(JwtProperties.class)
    static class PropertiesConfiguration {
    }
}
