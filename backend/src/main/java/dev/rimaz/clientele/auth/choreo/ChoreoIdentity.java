package dev.rimaz.clientele.auth.choreo;

import java.util.Set;

/**
 * The user named by a verified Choreo access token.
 *
 * @param email the {@code email} claim, used to find the Clientele account
 * @param roles the {@code roles} claim; empty when the token has none
 */
public record ChoreoIdentity(String email, Set<String> roles) {

    public ChoreoIdentity {
        roles = Set.copyOf(roles);
    }
}
