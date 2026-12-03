package dev.rimaz.clientele.auth.choreo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loads the real application.yml to prove the feature is off by default and
 * how the JWKS URL is built from the issuer.
 */
class ChoreoPropertiesTest {

    private static final String ISSUER = "https://abc123-iam.dp1.us.cloud.choreolabs.io";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(ChoreoPropertiesConfiguration.class, ChoreoConfig.class);

    @Test
    void isOffByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ChoreoProperties.class).isEnabled()).isFalse();
            assertThat(context.getBean(ChoreoTokenVerifier.class).isEnabled()).isFalse();
        });
    }

    @Test
    void isOnWhenTheIssuerAndClientIdAreSet() {
        contextRunner
                .withPropertyValues(
                        "clientele.choreo.issuer=" + ISSUER,
                        "clientele.choreo.client-id=client-123")
                .run(context -> {
                    ChoreoProperties properties = context.getBean(ChoreoProperties.class);
                    assertThat(properties.isEnabled()).isTrue();
                    assertThat(properties.adminRole()).isEqualTo("clientele-admin");
                    assertThat(properties.jwksUri()).isEqualTo(ISSUER + "/oauth2/jwks");
                    assertThat(context.getBean(ChoreoTokenVerifier.class).isEnabled()).isTrue();
                });
    }

    @Test
    void staysOffWithOnlyTheIssuer() {
        contextRunner
                .withPropertyValues("clientele.choreo.issuer=" + ISSUER)
                .run(context -> assertThat(context.getBean(ChoreoProperties.class).isEnabled()).isFalse());
    }

    @Test
    void aTrailingSlashOnTheIssuerIsIgnoredForTheJwksUrl() {
        ChoreoProperties properties = new ChoreoProperties(ISSUER + "/", "client-123", "clientele-admin");

        assertThat(properties.jwksUri()).isEqualTo(ISSUER + "/oauth2/jwks");
    }

    @Test
    void startupFailsWhenTheIssuerIsNotAnHttpsUrl() {
        contextRunner
                .withPropertyValues(
                        "clientele.choreo.issuer=http://abc123-iam.dp1.us.cloud.choreolabs.io",
                        "clientele.choreo.client-id=client-123")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(BindValidationException.class)
                            .rootCause()
                            .hasMessageContaining("clientele.choreo.issuer");
                });
    }

    @EnableConfigurationProperties(ChoreoProperties.class)
    static class ChoreoPropertiesConfiguration {
    }
}
