package dev.rimaz.clientele.auth.choreo;

import dev.rimaz.clientele.auth.AuthenticationResponse;
import dev.rimaz.clientele.customer.Customer;
import dev.rimaz.clientele.customer.CustomerDTO;
import dev.rimaz.clientele.customer.CustomerDTOMapper;
import dev.rimaz.clientele.customer.CustomerDao;
import dev.rimaz.clientele.customer.Role;
import dev.rimaz.clientele.exception.ResourceNotFoundException;
import dev.rimaz.clientele.jwt.JWTUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Signs users in with a Choreo access token instead of a password.
 * <p>
 * Choreo proves who the user is. The Clientele account is the one with the
 * same email; Choreo sign-in never creates accounts, because a customer needs
 * an age and a gender that Choreo does not hold. The user then gets an
 * ordinary Clientele token, so the rest of the API works as with a password login.
 */
@Service
public class ChoreoSignInService {

    private static final Logger log = LoggerFactory.getLogger(ChoreoSignInService.class);

    static final String NOT_ENABLED_MESSAGE = "Sign-in with Choreo is not enabled on this server";
    static final String NO_ACCOUNT_MESSAGE =
            "No Clientele account uses this email. Sign up first, then sign in with Choreo";

    private final ChoreoTokenVerifier tokenVerifier;
    private final ChoreoProperties properties;
    private final CustomerDao customerDao;
    private final CustomerDTOMapper customerDTOMapper;
    private final JWTUtil jwtUtil;

    public ChoreoSignInService(ChoreoTokenVerifier tokenVerifier,
                               ChoreoProperties properties,
                               @Qualifier("jpa") CustomerDao customerDao,
                               CustomerDTOMapper customerDTOMapper,
                               JWTUtil jwtUtil) {
        this.tokenVerifier = tokenVerifier;
        this.properties = properties;
        this.customerDao = customerDao;
        this.customerDTOMapper = customerDTOMapper;
        this.jwtUtil = jwtUtil;
    }

    /**
     * Verifies the Choreo access token and returns a Clientele token for the
     * account with the token's email.
     * <p>
     * Choreo decides the role: users with the configured admin role
     * ({@code clientele.choreo.admin-role}) become admins and everyone else
     * becomes a regular user. The new role is saved, because the API reads the
     * role from the database on every request.
     *
     * @throws ResourceNotFoundException if the feature is off, or no account
     *         uses the token's email
     * @throws org.springframework.security.authentication.BadCredentialsException
     *         if the token is not accepted
     */
    public AuthenticationResponse signIn(String accessToken) {
        if (!tokenVerifier.isEnabled()) {
            throw new ResourceNotFoundException(NOT_ENABLED_MESSAGE);
        }
        ChoreoIdentity identity = tokenVerifier.verify(accessToken);
        Customer customer = customerDao.selectUserByEmail(identity.email())
                .orElseThrow(() -> new ResourceNotFoundException(NO_ACCOUNT_MESSAGE));

        Role role = identity.roles().contains(properties.adminRole()) ? Role.ADMIN : Role.USER;
        if (customer.getRole() != role) {
            customer.setRole(role);
            customerDao.updateCustomer(customer);
            log.info("Choreo set the role of customer {} to {}", customer.getId(), role);
        }

        CustomerDTO customerDTO = customerDTOMapper.apply(customer);
        String token = jwtUtil.issueToken(customerDTO.username(), customerDTO.roles());
        return new AuthenticationResponse(token, customerDTO);
    }
}
