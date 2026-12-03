package dev.rimaz.clientele.journey;

import dev.rimaz.clientele.auth.AuthenticationRequest;
import dev.rimaz.clientele.auth.AuthenticationResponse;
import dev.rimaz.clientele.auth.choreo.ChoreoSignInRequest;
import dev.rimaz.clientele.auth.choreo.ChoreoTestTokens;
import dev.rimaz.clientele.auth.choreo.ChoreoTokenVerifier;
import dev.rimaz.clientele.customer.CustomerRegistrationRequest;
import dev.rimaz.clientele.customer.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Signs in through the real endpoint with tokens signed by a test key, which
 * stands in for Choreo. Only the source of the public key differs from
 * production: the checks on the token are the same.
 */
@IntegrationTest
@Import(ChoreoSignInIT.TestChoreo.class)
class ChoreoSignInIT {

    private static final String CHOREO_SIGN_IN_PATH = "/api/v1/auth/choreo";
    private static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final String CUSTOMER_PATH = "/api/v1/customers";
    private static final String PASSWORD = "password";

    private static final ChoreoTestTokens CHOREO = new ChoreoTestTokens();

    @TestConfiguration
    static class TestChoreo {
        @Bean
        @Primary
        ChoreoTokenVerifier testChoreoTokenVerifier() {
            return new ChoreoTokenVerifier(CHOREO.decoder());
        }
    }

    @Autowired
    private WebTestClient webTestClient;

    private String email;

    @BeforeEach
    void signUp() {
        email = "choreo-" + UUID.randomUUID() + "@example.com";
        webTestClient.post()
                .uri(CUSTOMER_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new CustomerRegistrationRequest("Alex", email, PASSWORD, 30, Gender.FEMALE))
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void aChoreoTokenBuysAClienteleTokenThatOpensTheApi() {
        AuthenticationResponse response = signIn(CHOREO.accessToken(email));

        assertThat(response.customerDTO().email()).isEqualTo(email);
        assertThat(response.customerDTO().roles()).containsExactly("ROLE_USER");

        webTestClient.get()
                .uri(CUSTOMER_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + response.token())
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void theChoreoAdminRoleIsSavedAndKeptForPasswordLogins() {
        AuthenticationResponse response = signIn(CHOREO.accessToken(email, ChoreoTestTokens.ADMIN_ROLE));
        assertThat(response.customerDTO().roles()).containsExactly("ROLE_ADMIN");

        AuthenticationResponse passwordLogin = webTestClient.post()
                .uri(LOGIN_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new AuthenticationRequest(email, PASSWORD))
                .exchange()
                .expectStatus().isOk()
                .expectBody(AuthenticationResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(passwordLogin.customerDTO().roles()).isEqualTo(List.of("ROLE_ADMIN"));

        AuthenticationResponse withoutRole = signIn(CHOREO.accessToken(email));
        assertThat(withoutRole.customerDTO().roles()).containsExactly("ROLE_USER");
    }

    @Test
    void anEmailWithoutAnAccountIsNotFound() {
        postAccessToken(CHOREO.accessToken("nobody-" + UUID.randomUUID() + "@example.com"))
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.message").isEqualTo(
                        "No Clientele account uses this email. Sign up first, then sign in with Choreo");
    }

    @Test
    void aTokenFromSomeoneElseIsUnauthorized() {
        String foreignToken = new ChoreoTestTokens().accessToken(email);

        postAccessToken(foreignToken)
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.message").isEqualTo("The Choreo token is invalid or has expired");
    }

    @Test
    void aBlankAccessTokenIsABadRequest() {
        postAccessToken(" ")
                .expectStatus().isBadRequest();
    }

    private AuthenticationResponse signIn(String accessToken) {
        AuthenticationResponse response = postAccessToken(accessToken)
                .expectStatus().isOk()
                .expectBody(AuthenticationResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    private WebTestClient.ResponseSpec postAccessToken(String accessToken) {
        return webTestClient.post()
                .uri(CHOREO_SIGN_IN_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new ChoreoSignInRequest(accessToken))
                .exchange();
    }
}
