package dev.rimaz.clientele.auth.choreo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "An access token that Choreo issued to the Clientele web app")
public record ChoreoSignInRequest(
        @Schema(description = "The Choreo access token (a JWT)")
        @NotBlank(message = "Access token is required")
        String accessToken
) {
}
