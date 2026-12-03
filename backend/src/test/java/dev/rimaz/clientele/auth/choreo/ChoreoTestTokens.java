package dev.rimaz.clientele.auth.choreo;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Plays Choreo in tests: signs access tokens with its own RSA and EC keys and
 * builds a decoder that trusts those keys and applies the production checks.
 */
public final class ChoreoTestTokens {

    public static final String ISSUER = "https://clientele-test-iam.dp1.us.cloud.choreolabs.io";
    public static final String CLIENT_ID = "test-client-id";
    public static final String ADMIN_ROLE = "clientele-admin";

    public static final ChoreoProperties PROPERTIES = new ChoreoProperties(ISSUER, CLIENT_ID, ADMIN_ROLE);

    private final RSAKey rsaKey;
    private final ECKey ecKey;

    public ChoreoTestTokens() {
        try {
            this.rsaKey = new RSAKeyGenerator(2048).keyID("test-rsa-key").generate();
            this.ecKey = new ECKeyGenerator(Curve.P_256).keyID("test-ec-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A decoder like the production one, except that it trusts these keys
     * instead of fetching them from the JWKS endpoint.
     */
    public JwtDecoder decoder() {
        List<JWK> publicKeys = List.of(rsaKey.toPublicJWK(), ecKey.toPublicJWK());
        DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(
                Set.of(JWSAlgorithm.RS256, JWSAlgorithm.ES256),
                new ImmutableJWKSet<>(new JWKSet(publicKeys))));
        // As in NimbusJwtDecoder's own builders: Spring's validators check the claims.
        processor.setJWTClaimsSetVerifier((claims, context) -> {
        });
        ChoreoJwtDecoders.acceptAccessTokenType(processor);

        NimbusJwtDecoder decoder = new NimbusJwtDecoder(processor);
        decoder.setJwtValidator(ChoreoJwtDecoders.validator(PROPERTIES));
        return decoder;
    }

    /** A valid RS256 access token for the user with this email and these roles. */
    public String accessToken(String email, String... roles) {
        return sign(claims -> {
            claims.claim("email", email);
            if (roles.length > 0) {
                claims.claim("roles", roles);
            }
        });
    }

    /** A valid RS256 token whose claims the caller can change or add to. */
    public String sign(Consumer<JWTClaimsSet.Builder> customizer) {
        return sign(new JOSEObjectType("at+jwt"), customizer);
    }

    public String sign(JOSEObjectType type, Consumer<JWTClaimsSet.Builder> customizer) {
        try {
            return sign(JWSAlgorithm.RS256, rsaKey.getKeyID(), new RSASSASigner(rsaKey), type, customizer);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A valid token signed with the EC key (ES256). */
    public String signWithEcKey(Consumer<JWTClaimsSet.Builder> customizer) {
        try {
            return sign(JWSAlgorithm.ES256, ecKey.getKeyID(), new ECDSASigner(ecKey), JOSEObjectType.JWT, customizer);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sign(JWSAlgorithm algorithm,
                               String keyId,
                               JWSSigner signer,
                               JOSEObjectType type,
                               Consumer<JWTClaimsSet.Builder> customizer) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(CLIENT_ID)
                .subject("8d8b2c1a-0000-4000-8000-000000000001")
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofHours(1))));
        customizer.accept(claims);
        JWSHeader header = new JWSHeader.Builder(algorithm).type(type).keyID(keyId).build();
        SignedJWT jwt = new SignedJWT(header, claims.build());
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }
}
