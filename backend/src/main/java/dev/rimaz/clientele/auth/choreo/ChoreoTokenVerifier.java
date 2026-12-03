package dev.rimaz.clientele.auth.choreo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns a Choreo access token into the identity it vouches for, or rejects it.
 */
public class ChoreoTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(ChoreoTokenVerifier.class);

    static final String INVALID_TOKEN_MESSAGE = "The Choreo token is invalid or has expired";
    static final String MISSING_EMAIL_MESSAGE =
            "The Choreo token has no email. Add email to the access token attributes on the application's Advanced tab";

    // Null when sign-in with Choreo is switched off.
    private final JwtDecoder decoder;

    public ChoreoTokenVerifier(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    public static ChoreoTokenVerifier disabled() {
        return new ChoreoTokenVerifier(null);
    }

    public boolean isEnabled() {
        return decoder != null;
    }

    /**
     * Checks the token and reads the user's email and roles from it.
     *
     * @throws BadCredentialsException if the token is not a valid Choreo
     *         token for this application, or carries no email
     * @throws IllegalStateException if sign-in with Choreo is switched off
     */
    public ChoreoIdentity verify(String accessToken) {
        if (!isEnabled()) {
            throw new IllegalStateException("Sign-in with Choreo is not enabled");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(accessToken);
        } catch (JwtException e) {
            // The message can describe the token; only the type is logged.
            log.debug("Rejected Choreo token: {}", e.getClass().getSimpleName());
            throw new BadCredentialsException(INVALID_TOKEN_MESSAGE);
        }
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new BadCredentialsException(MISSING_EMAIL_MESSAGE);
        }
        return new ChoreoIdentity(email, roles(jwt.getClaims().get("roles")));
    }

    // Choreo sends several roles as a JSON array. A single role may arrive as
    // a plain string, and a comma-separated string is accepted for the same reason.
    private static Set<String> roles(Object claim) {
        Stream<String> values;
        if (claim instanceof Collection<?> collection) {
            values = collection.stream().map(String::valueOf);
        } else if (claim instanceof String text) {
            values = Arrays.stream(text.split(","));
        } else {
            values = Stream.empty();
        }
        return values.map(String::trim)
                .filter(role -> !role.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
