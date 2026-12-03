package dev.rimaz.clientele.auth.choreo;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.List;

/**
 * Builds the decoder that checks Choreo access tokens: an RS256 or ES256
 * signature by one of the environment's published keys, then the expiry,
 * issuer and audience.
 */
public final class ChoreoJwtDecoders {

    // RFC 9068 names JWT access tokens "at+jwt" in the header. The JWT
    // processor accepts only "JWT" or no type by default, so it would reject
    // providers that follow the RFC.
    private static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");

    private ChoreoJwtDecoders() {
    }

    /**
     * A decoder that fetches the signing keys from the environment's JWKS
     * endpoint. Nothing is fetched until the first token arrives, so the API
     * starts even when Choreo cannot be reached.
     */
    public static JwtDecoder remote(ChoreoProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri())
                // The environment publishes an RSA and an EC signing key.
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .jwsAlgorithm(SignatureAlgorithm.ES256)
                .jwtProcessorCustomizer(ChoreoJwtDecoders::acceptAccessTokenType)
                .build();
        decoder.setJwtValidator(validator(properties));
        return decoder;
    }

    static void acceptAccessTokenType(ConfigurableJWTProcessor<SecurityContext> processor) {
        processor.setJWSTypeVerifier(
                new DefaultJOSEObjectTypeVerifier<>(ACCESS_TOKEN_TYPE, JOSEObjectType.JWT, null)
        );
    }

    /** Expiry and not-before (with Spring's default clock skew), issuer, and audience. */
    static OAuth2TokenValidator<Jwt> validator(ChoreoProperties properties) {
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                audience(properties.clientId())
        );
    }

    // A token issued to another application of the same organization must not
    // sign anyone in here, so the audience has to include our client ID.
    private static OAuth2TokenValidator<Jwt> audience(String clientId) {
        OAuth2Error wrongAudience = new OAuth2Error(
                "invalid_token", "The token was not issued for this application", null);
        return jwt -> {
            List<String> audience = jwt.getAudience();
            return audience != null && audience.contains(clientId)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(wrongAudience);
        };
    }
}
