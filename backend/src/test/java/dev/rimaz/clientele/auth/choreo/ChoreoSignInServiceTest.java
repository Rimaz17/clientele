package dev.rimaz.clientele.auth.choreo;

import dev.rimaz.clientele.auth.AuthenticationResponse;
import dev.rimaz.clientele.customer.Customer;
import dev.rimaz.clientele.customer.CustomerDTOMapper;
import dev.rimaz.clientele.customer.CustomerDao;
import dev.rimaz.clientele.customer.Gender;
import dev.rimaz.clientele.customer.Role;
import dev.rimaz.clientele.exception.ResourceNotFoundException;
import dev.rimaz.clientele.jwt.JWTUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChoreoSignInServiceTest {

    private static final String EMAIL = "alex@example.com";

    @Mock
    private CustomerDao customerDao;
    @Mock
    private JWTUtil jwtUtil;

    private final ChoreoTestTokens choreo = new ChoreoTestTokens();
    private ChoreoSignInService underTest;

    @BeforeEach
    void setUp() {
        underTest = service(new ChoreoTokenVerifier(choreo.decoder()));
    }

    @Test
    void signsInTheAccountWithTheTokensEmail() {
        Customer customer = customer(Role.USER);
        when(customerDao.selectUserByEmail(EMAIL)).thenReturn(Optional.of(customer));
        when(jwtUtil.issueToken(EMAIL, List.of("ROLE_USER"))).thenReturn("clientele-token");

        AuthenticationResponse response = underTest.signIn(choreo.accessToken(EMAIL));

        assertThat(response.token()).isEqualTo("clientele-token");
        assertThat(response.customerDTO().email()).isEqualTo(EMAIL);
        assertThat(response.customerDTO().roles()).containsExactly("ROLE_USER");
        verify(customerDao, never()).updateCustomer(any());
    }

    @Test
    void theChoreoAdminRoleMakesTheUserAnAdmin() {
        Customer customer = customer(Role.USER);
        when(customerDao.selectUserByEmail(EMAIL)).thenReturn(Optional.of(customer));
        when(jwtUtil.issueToken(EMAIL, List.of("ROLE_ADMIN"))).thenReturn("admin-token");

        AuthenticationResponse response = underTest.signIn(
                choreo.accessToken(EMAIL, ChoreoTestTokens.ADMIN_ROLE));

        assertThat(response.customerDTO().roles()).containsExactly("ROLE_ADMIN");
        assertThat(customer.getRole()).isEqualTo(Role.ADMIN);
        verify(customerDao).updateCustomer(customer);
    }

    @Test
    void anAdminWithoutTheChoreoAdminRoleBecomesARegularUser() {
        Customer customer = customer(Role.ADMIN);
        when(customerDao.selectUserByEmail(EMAIL)).thenReturn(Optional.of(customer));
        when(jwtUtil.issueToken(EMAIL, List.of("ROLE_USER"))).thenReturn("user-token");

        AuthenticationResponse response = underTest.signIn(choreo.accessToken(EMAIL, "some-other-role"));

        assertThat(response.customerDTO().roles()).containsExactly("ROLE_USER");
        assertThat(customer.getRole()).isEqualTo(Role.USER);
        verify(customerDao).updateCustomer(customer);
    }

    @Test
    void anAdminWhoKeepsTheChoreoAdminRoleIsNotUpdated() {
        Customer customer = customer(Role.ADMIN);
        when(customerDao.selectUserByEmail(EMAIL)).thenReturn(Optional.of(customer));
        when(jwtUtil.issueToken(EMAIL, List.of("ROLE_ADMIN"))).thenReturn("admin-token");

        underTest.signIn(choreo.accessToken(EMAIL, ChoreoTestTokens.ADMIN_ROLE));

        verify(customerDao, never()).updateCustomer(any());
    }

    @Test
    void anEmailWithoutAnAccountIsNotFound() {
        when(customerDao.selectUserByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.signIn(choreo.accessToken(EMAIL)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(ChoreoSignInService.NO_ACCOUNT_MESSAGE);
        verify(customerDao, never()).updateCustomer(any());
    }

    @Test
    void anInvalidTokenIsRejectedBeforeAnyAccountIsLookedUp() {
        String foreignToken = new ChoreoTestTokens().accessToken(EMAIL);

        assertThatThrownBy(() -> underTest.signIn(foreignToken))
                .isInstanceOf(BadCredentialsException.class);
        verify(customerDao, never()).selectUserByEmail(any());
    }

    @Test
    void isNotFoundWhenTheFeatureIsOff() {
        ChoreoSignInService disabled = service(ChoreoTokenVerifier.disabled());

        assertThatThrownBy(() -> disabled.signIn(choreo.accessToken(EMAIL)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(ChoreoSignInService.NOT_ENABLED_MESSAGE);
    }

    private ChoreoSignInService service(ChoreoTokenVerifier verifier) {
        return new ChoreoSignInService(
                verifier, ChoreoTestTokens.PROPERTIES, customerDao, new CustomerDTOMapper(), jwtUtil);
    }

    private static Customer customer(Role role) {
        return new Customer(1, "Alex", EMAIL, "password-hash", 30, Gender.FEMALE, null, role);
    }
}
