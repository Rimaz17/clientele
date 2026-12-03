# Architecture

Clientele is a single Spring Boot REST API with two browser clients. The API is stateless: every protected request carries a JWT in the `Authorization` header.

## System overview

```mermaid
flowchart LR
    subgraph Clients
        React["React app<br/>(Vite, Chakra UI)"]
        Angular["Angular app<br/>(PrimeNG)"]
    end

    subgraph API["Spring Boot API"]
        Filter["JWT authentication filter<br/>(Spring Security)"]
        Controllers["Controllers<br/>auth, customers, stats, ping"]
        Services["Services<br/>AuthenticationService, CustomerService,<br/>CustomerStatsService, S3Service"]
        DAO["CustomerDao (JDBC and JPA)<br/>CustomerStatsDao (JDBC)"]
    end

    DB[("PostgreSQL<br/>schema managed by Flyway")]
    S3[("Amazon S3<br/>or FakeS3 on local disk")]

    React -- "HTTPS + JWT" --> Filter
    Angular -- "HTTPS + JWT" --> Filter
    Filter --> Controllers
    Controllers --> Services
    Services --> DAO
    DAO --> DB
    Services -- "profile images" --> S3
```

## Layers

The backend is an N-tier application, organised by feature package (`auth`, `bootstrap`, `customer`, `exception`, `jwt`, `openapi`, `s3`, `security`, `stats`).

| Layer | Responsibility |
|---|---|
| Security filter chain | `JWTAuthenticationFilter` validates the bearer token and sets the authenticated user. Public endpoints are registration, login, `/ping`, profile-image downloads, actuator health and the API docs (`/v3/api-docs`, Swagger UI). |
| Controllers | HTTP only: request mapping, status codes and response headers. |
| Services | Business rules, such as duplicate email checks and update validation, and authorization: `@PreAuthorize` rules on `CustomerService` (see below). |
| DAO | `CustomerDao` hides persistence. `CustomerService` uses the JDBC implementation (`JdbcTemplate`); authentication uses the JPA implementation (Spring Data `CustomerRepository`). |
| Database | PostgreSQL. Flyway owns the schema, and Hibernate only validates it. |
| File storage | `S3Service` stores profile images in S3. When `aws.s3.mock` is `true`, `FakeS3` writes them to the local disk instead. |

Errors are thrown as domain exceptions and turned into `ApiError` responses in one place, `DefaultExceptionHandler`.

## API documentation

springdoc-openapi builds the OpenAPI document (`/v3/api-docs`) from the controllers at startup and serves Swagger UI (`/swagger-ui/index.html`). `OpenApiConfig` sets the title and description and declares the JWT bearer scheme as the default requirement for every operation; public operations override it with an empty `@SecurityRequirements`, and the actuator endpoints are marked public by a customizer. Each operation declares only the status codes it can return, with the `ApiError` schema for errors (`springdoc.override-with-generic-response` is off), and the request and response records carry `@Schema` descriptions and examples. `ApiDocsIT` fails the build when an operation has no tag or summary.

## Authentication flow

```mermaid
sequenceDiagram
    participant UI as React or Angular
    participant API as Spring Boot API
    participant DB as PostgreSQL

    UI->>API: POST /api/v1/auth/login (email, password)
    API->>DB: load customer by email
    API-->>UI: 200, JWT in the Authorization header
    UI->>API: GET /api/v1/customers (Authorization: Bearer JWT)
    API->>API: JWT filter validates the token
    API->>DB: query customers
    API-->>UI: 200, customer list
```

Tokens are signed with HS256 using the secret in `clientele.jwt.secret` and carry the configured issuer and expiry (`JwtProperties`). The `dev` profile, active by default, supplies a development-only secret; every other environment sets `CLIENTELE_JWT_SECRET` or the API does not start. An invalid, expired or foreign token leaves the request unauthenticated, so protected endpoints answer 403.

### Sign in with Choreo

When the Choreo settings are present, the React app can also sign users in through Choreo Identity & Access Management. The API trades a verified Choreo access token for its own JWT, so everything after sign-in is the same as above.

```mermaid
sequenceDiagram
    participant UI as React
    participant CH as Choreo (data plane)
    participant API as Spring Boot API
    participant DB as PostgreSQL

    UI->>CH: /oauth2/authorize (code challenge, PKCE)
    CH-->>UI: redirect to /auth/choreo/callback with a code
    UI->>CH: /oauth2/token (code, code verifier)
    CH-->>UI: access token (JWT)
    UI->>API: POST /api/v1/auth/choreo (access token)
    API->>CH: GET /oauth2/jwks (first time, then cached)
    API->>API: check signature, issuer, audience, expiry
    API->>DB: load customer by email, save role from the roles claim
    API-->>UI: 200, Clientele JWT in the Authorization header
```

`ChoreoTokenVerifier` uses Spring Security's `NimbusJwtDecoder` with the environment's JWKS URI, accepts RS256 and ES256 signatures, and accepts the `at+jwt` token type from RFC 9068 as well as plain `JWT`. An invalid token is answered with 401, an email without an account with 404. See [ADR 0008](adr/0008-sign-in-with-choreo.md).

## Authorization

Every account has a role, `USER` or `ADMIN`, stored in the `customer.role` column and exposed as the `ROLE_USER` or `ROLE_ADMIN` authority and in the JWT `scopes` claim.

| Action | Who may do it |
|---|---|
| List and view customers | Any signed-in user |
| Download a profile image | Anyone (public, because `<img>` tags cannot send a token) |
| Update, delete, upload a profile image | Admins, or the customer themselves |

`CustomerService` enforces the last row with `@PreAuthorize("hasRole('ADMIN') or @customerAccess.isSelf(#customerId, authentication)")`. A denied call is answered with a `403` `ApiError`. When users change their own email, the `PUT` response carries a new token, because the old one names the old email. On startup, `AdminBootstrap` creates or promotes the configured admin, and in the `dev` profile `DevDataSeeder` adds demo customers. See [ADR 0005](adr/0005-role-based-access-and-ownership.md).

## Customer list queries

`GET /api/v1/customers` binds its query string to a validated `CustomerQuery` (page, size, sort, search, gender, age range) and returns a `PageResponse`. The JDBC DAO builds the `WHERE` clause from named parameters, orders by a column from the `CustomerSortField` whitelist with an `id` tie-breaker, and runs a matching `COUNT(*)`. The JPA DAO does the same with specifications and a `Pageable`. Search text is escaped so `%` and `_` match literally. The default sort is `createdAt,desc`, newest sign-ups first. See [ADR 0006](adr/0006-offset-pagination-and-search.md).

## Dashboard statistics

```mermaid
sequenceDiagram
    participant UI as React dashboard
    participant API as CustomerStatsController
    participant S as CustomerStatsService
    participant DB as PostgreSQL

    UI->>API: GET /api/v1/customers/stats (Bearer JWT)
    API->>S: getCustomerStats()
    Note over S,DB: one read-only REPEATABLE READ transaction
    S->>DB: totals: count, new since now - 30 days, round(avg(age), 1)
    S->>DB: count per gender
    S->>DB: count per age range (CASE buckets)
    S->>DB: count per UTC month since the first of 11 months ago
    S->>S: fill empty genders, ranges and months with 0
    API-->>UI: 200, CustomerStats
```

`GET /api/v1/customers/stats` returns aggregates only: `totalCustomers`, `newLast30Days`, `averageAge`, `genderSplit`, `ageDistribution` (16–24 to 65+) and `signupsByMonth` (the last 12 UTC months, oldest first). The JDBC-only `CustomerStatsDao` computes each with one aggregate query, so no customer rows reach the application. Sign-up dates come from the `customer.created_at` column (migration `V4`), which the database sets on insert. See [ADR 0007](adr/0007-dashboard-aggregations.md).

## Deployment

The backend image is built with Jib and the React image with its Dockerfile. `docker-compose.yml` runs PostgreSQL, the API and the React app together. `Dockerrun.aws.json` describes an Elastic Beanstalk deployment; the deployment workflow only runs when triggered manually.
