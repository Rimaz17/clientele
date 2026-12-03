package dev.rimaz.clientele.auth.choreo;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * "Sign in with Choreo" settings bound from {@code clientele.choreo.*}.
 * <p>
 * The feature is off until both the issuer and the client ID are set, for
 * example with {@code CLIENTELE_CHOREO_ISSUER} and {@code CLIENTELE_CHOREO_CLIENT_ID}.
 * The issuer is the environment's data plane URL in Choreo Identity & Access
 * Management. Neither value is a secret: the React app is a public client and
 * Choreo issues it no client secret.
 *
 * @param issuer    the {@code iss} claim of tokens from the environment
 * @param clientId  the Clientele application's client ID, expected in {@code aud}
 * @param adminRole the Choreo role that makes a user an admin in Clientele
 */
@Validated
@ConfigurationProperties(prefix = "clientele.choreo")
public record ChoreoProperties(
        String issuer,

        String clientId,

        @NotBlank
        String adminRole
) {

    public boolean isEnabled() {
        return issuer != null && !issuer.isBlank()
                && clientId != null && !clientId.isBlank();
    }

    /** Where the environment publishes the public keys that sign its tokens. */
    public String jwksUri() {
        String withoutTrailingSlash = issuer.endsWith("/") ? issuer.substring(0, issuer.length() - 1) : issuer;
        return withoutTrailingSlash + "/oauth2/jwks";
    }

    // The issuer ends up in the JWKS URL, so it must be an absolute HTTPS URL.
    @AssertTrue(message = "clientele.choreo.issuer must be an https URL, such as https://<id>.cloud.choreolabs.io")
    public boolean isIssuerAnHttpsUrl() {
        if (issuer == null || issuer.isBlank()) {
            return true;
        }
        try {
            URI uri = URI.create(issuer);
            return "https".equals(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
