# 0008. Sign in with Choreo

- **Status:** Accepted
- **Date:** 2026-12-03

## Context

Clientele only had its own email and password login. Real customer platforms usually let people sign in through an identity provider, so passwords, multi-factor authentication and account policies live in one place instead of in every app. Choreo Identity & Access Management is Choreo Labs' hosted OpenID Connect provider. Each project deploys its configuration to environments, and each environment has its own data plane URL, which is also the token issuer.

Some constraints shaped the design:

- The API trusts its own HS256 JWTs. `JWTAuthenticationFilter` loads the `Customer` by the token's email on every request, and controllers rely on a `Customer` principal (for example to send a new token after users change their own email).
- An invalid token leaves a request unauthenticated and protected endpoints answer `403`. Both frontends depend on that.
- A customer needs an age and a gender. Choreo user profiles do not have them.
- The change should be easy to explain, easy to remove, and must not affect anyone who does not configure it.

## Decision

- **Token exchange at one endpoint.** React runs the OpenID Connect Authorization Code flow with PKCE against the Choreo environment, using Choreo's `@thunderid/browser` SDK. It posts the resulting access token to `POST /api/v1/auth/choreo`. The API verifies it and answers with a normal Clientele JWT, the same response as the password login. The rest of the API is unchanged.
- **Verification with Spring Security.** `spring-security-oauth2-jose` provides `NimbusJwtDecoder`, configured with the environment's JWKS URI (`<issuer>/oauth2/jwks`). The environment publishes an RSA and an EC key, so RS256 and ES256 are both accepted. The decoder checks the signature, `exp` and `nbf`, the issuer, and that `aud` contains the application's client ID, so a token issued to another app of the same environment is refused. It accepts the `at+jwt` type from RFC 9068 as well as `JWT`. Keys are fetched on the first sign-in and cached, so the API starts even when Choreo is unreachable.
- **Configured by issuer, not by organization.** The API needs only `CLIENTELE_CHOREO_ISSUER` (the environment's Issuer URL) and `CLIENTELE_CHOREO_CLIENT_ID`. The issuer must be an `https` URL, checked at startup.
- **Accounts are linked by email, never created.** The account is the one whose email equals the token's `email` claim. Without one the API answers `404` with a "sign up first" message. Creating accounts would need placeholder ages and genders, or a profile-completion step.
- **Choreo decides the role.** On every Choreo sign-in, a user whose `roles` claim contains `clientele-admin` (configurable with `CLIENTELE_CHOREO_ADMIN_ROLE`) becomes `ADMIN` and anyone else `USER`, and the role is saved, because the API reads roles from the database. A token without a `roles` claim counts as having no roles, which is the safe default. The application must add `email` and `roles` to its access token attributes.
- **Off unless configured.** With either value empty, the endpoint answers `404`. Without the matching `VITE_` variables, React hides the button. Neither value is a secret; a single-page app is a public client with no client secret.
- **The access token, not the ID token.** The ID token is meant for the client app. The access token is the credential meant for APIs, and its audience and type can be checked.
- **Small browser footprint.** The SDK is loaded with a dynamic `import()` only when someone uses Choreo, and its session is cleared once the Clientele token is stored, so only one token is kept in the browser.
- **Local development at `clientele.localhost`.** Choreo's firewall answers `403` to authorize requests whose `redirect_uri` is exactly `localhost` or `127.0.0.1`. Browsers resolve every `*.localhost` name to the local machine, so the app runs at `http://clientele.localhost:5173` during development, with that origin registered as a redirect URI and as an allowed CORS origin.

## Consequences

- Choreo users get single sign-on and whatever Choreo adds (MFA, passkeys, social logins) without changes to Clientele.
- Email and password login keeps working, so the demo accounts and the Angular app are unaffected.
- Trust in an email comes from the Choreo environment. Whoever can create users in it, or self-register if it is turned on, can sign in as the Clientele account with that email. Keep self-registration off or require email verification.
- Choreo is the source of truth for roles of people who sign in with it. An admin who signs in through Choreo without the admin role becomes a regular user. `AdminBootstrap` promotes the configured admin again on the next start.
- A Clientele token lives as long as any other Clientele token (15 days by default), independent of the Choreo session. Signing out of Clientele does not sign the user out of Choreo.
- Users who change their email in Clientele must change it in Choreo too, or Choreo sign-in no longer finds them.
- Console changes take effect only after a deploy to the environment. CORS origins are an organization setting, separate from the application.
- The React app depends on `@thunderid/browser`, which adds a lazily loaded chunk of about 710 kB.

## Alternatives considered

- **Make the API an OAuth 2.0 resource server for Choreo tokens.** Every request would carry a Choreo token. That replaces the JWT filter, turns today's `403` for a bad token into `401`, removes the `Customer` principal the controllers use, and needs token refresh in React every hour. Much more change for the same result in this app.
- **Create accounts on first sign-in.** Needs an age and a gender that Choreo does not hold, so either fake values or a new "complete your profile" screen. Left out for now.
- **`@thunderid/react`.** Choreo's React SDK wraps the whole app in a provider with prebuilt UI. Clientele already has its own sign-in page and auth context, and needs the SDK only on two screens, so the framework-neutral browser SDK with a small wrapper is enough.
- **Classic Asgardeo.** Clientele was first built against Asgardeo (WSO2 Identity Platform). It no longer accepts new sign-ups, which now go to Choreo Cloud, so the integration moved to Choreo Identity & Access Management before release.
- **Ignore Choreo roles.** Simpler, but then roles could only be changed in the database or through the admin bootstrap.
