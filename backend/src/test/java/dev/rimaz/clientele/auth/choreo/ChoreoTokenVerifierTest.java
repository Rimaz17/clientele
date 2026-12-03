package dev.rimaz.clientele.auth.choreo;

import com.nimbusds.jose.JOSEObjectType;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChoreoTokenVerifierTest {

    private static final String EMAIL = "alex@example.com";

    private final ChoreoTestTokens choreo = new ChoreoTestTokens();
    private final ChoreoTokenVerifier underTest = new ChoreoTokenVerifier(choreo.decoder());

    @Test
    void readsTheEmailAndRolesOfAValidToken() {
        ChoreoIdentity identity = underTest.verify(choreo.accessToken(EMAIL, "clientele-admin", "auditor"));

        assertThat(identity.email()).isEqualTo(EMAIL);
        assertThat(identity.roles()).containsExactlyInAnyOrder("clientele-admin", "auditor");
    }

    @Test
    void aTokenWithoutRolesHasNoRoles() {
        ChoreoIdentity identity = underTest.verify(choreo.accessToken(EMAIL));

        assertThat(identity.roles()).isEmpty();
    }

    @Test
    void acceptsRolesSentAsOneCommaSeparatedString() {
        String token = choreo.sign(claims -> claims
                .claim("email", EMAIL)
                .claim("roles", "clientele-admin, auditor"));

        assertThat(underTest.verify(token).roles()).containsExactlyInAnyOrder("clientele-admin", "auditor");
    }

    @Test
    void acceptsTokensTypedAsPlainJwt() {
        String token = choreo.sign(JOSEObjectType.JWT, claims -> claims.claim("email", EMAIL));

        assertThat(underTest.verify(token).email()).isEqualTo(EMAIL);
    }

    @Test
    void acceptsTokensSignedWithTheEcKey() {
        String token = choreo.signWithEcKey(claims -> claims.claim("email", EMAIL));

        assertThat(underTest.verify(token).email()).isEqualTo(EMAIL);
    }

    @Test
    void rejectsTokensOfAnotherType() {
        String token = choreo.sign(new JOSEObjectType("logout+jwt"), claims -> claims.claim("email", EMAIL));

        assertRejected(token);
    }

    @Test
    void rejectsATokenFromAnotherEnvironment() {
        String token = choreo.sign(claims -> claims
                .claim("email", EMAIL)
                .issuer("https://someone-else-iam.dp1.us.cloud.choreolabs.io"));

        assertRejected(token);
    }

    @Test
    void rejectsATokenIssuedToAnotherApplication() {
        String token = choreo.sign(claims -> claims
                .claim("email", EMAIL)
                .audience(List.of("another-client-id")));

        assertRejected(token);
    }

    @Test
    void rejectsAnExpiredToken() {
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        String token = choreo.sign(claims -> claims
                .claim("email", EMAIL)
                .issueTime(Date.from(twoHoursAgo))
                .notBeforeTime(Date.from(twoHoursAgo))
                .expirationTime(Date.from(twoHoursAgo.plus(Duration.ofHours(1)))));

        assertRejected(token);
    }

    @Test
    void rejectsATokenSignedWithAnotherKey() {
        String token = new ChoreoTestTokens().accessToken(EMAIL);

        assertRejected(token);
    }

    @Test
    void rejectsSomethingThatIsNotAJwt() {
        assertRejected("not-a-jwt");
    }

    @Test
    void rejectsATokenWithoutAnEmail() {
        String token = choreo.sign(claims -> claims.claim("roles", List.of("clientele-admin")));

        assertThatThrownBy(() -> underTest.verify(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(ChoreoTokenVerifier.MISSING_EMAIL_MESSAGE);
    }

    @Test
    void aDisabledVerifierRefusesToVerify() {
        ChoreoTokenVerifier disabled = ChoreoTokenVerifier.disabled();

        assertThat(disabled.isEnabled()).isFalse();
        assertThatThrownBy(() -> disabled.verify(choreo.accessToken(EMAIL)))
                .isInstanceOf(IllegalStateException.class);
    }

    private void assertRejected(String token) {
        assertThatThrownBy(() -> underTest.verify(token))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(ChoreoTokenVerifier.INVALID_TOKEN_MESSAGE);
    }
}
