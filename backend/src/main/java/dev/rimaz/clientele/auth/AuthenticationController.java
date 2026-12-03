package dev.rimaz.clientele.auth;

import dev.rimaz.clientele.auth.choreo.ChoreoSignInRequest;
import dev.rimaz.clientele.auth.choreo.ChoreoSignInService;
import dev.rimaz.clientele.exception.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication", description = "Log in, with a password or with Choreo, to get a token")
@RestController
@RequestMapping("api/v1/auth")
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private final ChoreoSignInService choreoSignInService;

    public AuthenticationController(AuthenticationService authenticationService,
                                    ChoreoSignInService choreoSignInService) {
        this.authenticationService = authenticationService;
        this.choreoSignInService = choreoSignInService;
    }

    @Operation(summary = "Log in",
            description = "Checks the email and password and returns a JWT, in the body and in the "
                    + "Authorization header. Send it as `Authorization: Bearer <token>`.")
    @ApiResponse(responseCode = "200", description = "Logged in",
            headers = @Header(name = HttpHeaders.AUTHORIZATION,
                    description = "The same JWT as the `token` field",
                    schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "400",
            description = "The body is malformed, or the username or password is blank",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "401", description = "The email or password is wrong",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ApiError.class)))
    @SecurityRequirements
    @PostMapping("login")
    public ResponseEntity<AuthenticationResponse> login(@Valid @RequestBody AuthenticationRequest request) {
        return withTokenHeader(authenticationService.login(request));
    }

    @Operation(summary = "Sign in with Choreo",
            description = "Exchanges a Choreo access token for a Clientele JWT, returned like "
                    + "the password login. The token must be signed by the configured Choreo "
                    + "environment, issued to this app's client ID, unexpired, and carry an "
                    + "`email` claim that matches an existing account. Choreo's `roles` claim "
                    + "sets the role: the configured admin role makes the user an admin, "
                    + "otherwise a regular user.")
    @ApiResponse(responseCode = "200", description = "Signed in",
            headers = @Header(name = HttpHeaders.AUTHORIZATION,
                    description = "The same JWT as the `token` field",
                    schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "400", description = "The body is malformed, or the access token is blank",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "401",
            description = "The Choreo token is invalid, expired, for another app, or has no email",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404",
            description = "Sign-in with Choreo is not enabled, or no account uses the token's email",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = ApiError.class)))
    @SecurityRequirements
    @PostMapping("choreo")
    public ResponseEntity<AuthenticationResponse> signInWithChoreo(
            @Valid @RequestBody ChoreoSignInRequest request) {
        return withTokenHeader(choreoSignInService.signIn(request.accessToken()));
    }

    private static ResponseEntity<AuthenticationResponse> withTokenHeader(AuthenticationResponse response) {
        return ResponseEntity.ok()
                .header(HttpHeaders.AUTHORIZATION, response.token())
                .body(response);
    }

}
