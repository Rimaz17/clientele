<p align="center">
  <img src="frontend/react/public/favicon.svg" alt="Clientele logo" width="96" height="96">
</p>

<h1 align="center">Clientele</h1>

<p align="center">
  <strong>Customer management with role-based security, live analytics and a self-documenting REST API.</strong>
</p>

<p align="center">
  <a href="https://github.com/Rimaz17/clientele/actions/workflows/backend-ci.yml"><img src="https://github.com/Rimaz17/clientele/actions/workflows/backend-ci.yml/badge.svg" alt="Backend CI"></a>
  <a href="https://github.com/Rimaz17/clientele/actions/workflows/frontend-ci.yml"><img src="https://github.com/Rimaz17/clientele/actions/workflows/frontend-ci.yml/badge.svg" alt="Frontend CI"></a>
  <a href="https://github.com/Rimaz17/clientele/releases"><img src="https://img.shields.io/github/v/release/Rimaz17/clientele?label=release" alt="Latest release"></a>
  <br>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white" alt="Java 17">
  <img src="https://img.shields.io/badge/Spring_Boot-3.0-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 3.0">
  <img src="https://img.shields.io/badge/React-18-149ECA?logo=react&logoColor=white" alt="React 18">
  <img src="https://img.shields.io/badge/PostgreSQL-14-4169E1?logo=postgresql&logoColor=white" alt="PostgreSQL 14">
  <img src="https://img.shields.io/badge/OpenAPI-3-6BA539?logo=openapiinitiative&logoColor=white" alt="OpenAPI 3">
</p>

<p align="center">
  <a href="#try-it-in-five-minutes">Try it</a> ·
  <a href="#demo-accounts">Demo accounts</a> ·
  <a href="#api-documentation">API docs</a> ·
  <a href="docs/architecture.md">Architecture</a> ·
  <a href="docs/adr/">Design decisions</a>
</p>

![The Clientele dashboard: stat cards, monthly sign-ups, gender split and age distribution](docs/screenshots/dashboard.png)

Clientele is a full-stack platform for managing customer accounts. A stateless **Spring Boot 3** API, secured with JWTs and server-side ownership rules, serves a **React 18** app with a live analytics dashboard and a secondary **Angular 15** client. Profile pictures are stored in **Amazon S3** through the AWS SDK v2, with a local-disk fallback for development. Every endpoint is described in an **OpenAPI** contract you can try in the browser, every schema change is a versioned **Flyway** migration, and **more than 400 automated tests** cover it from the SQL up to full HTTP journeys against a real PostgreSQL in Docker.

## Highlights

- **Authorization enforced on the server, not just hidden in the UI.** Accounts are `USER` or `ADMIN`. A method-level `@PreAuthorize` rule lets users change only their own account while admins can change any; everything else gets a `403`. Request bodies have no `role` or `id` fields, so sign-up can never grant privileges.
- **Analytics computed in SQL.** The dashboard's numbers come from four aggregate queries in one read-only `REPEATABLE READ` transaction, so no customer rows reach the application and the totals always agree.
- **Query design that holds up past a demo.** The customer list is paginated, searchable across name and email, filterable by gender and age, and sortable through a column whitelist. The React app keeps all of it in the URL, so refresh, the back button and shared links work.
- **Errors that mean something.** One exception handler maps domain errors to `400`, `401`, `403`, `404`, `409`, `413` and more, with a consistent JSON body. Validation failures list every bad field, and the React forms show them under the matching inputs.
- **A contract that cannot drift.** Swagger UI documents every endpoint with examples and a one-click JWT login, and an integration test fails the build if an endpoint ships without a summary.
- **Single sign-on with Choreo.** Alongside email and password, users can sign in through [Choreo Identity & Access Management](https://choreolabs.com/documentation/identity-and-access-management/cloud/) with the Authorization Code flow and PKCE. The API verifies the Choreo access token against the environment's published keys, issuer, audience and expiry, links it to the account with the same email, and lets a Choreo role decide who is an admin.
- **No secrets in the code.** The JWT signing key comes from the environment, and outside local development the API refuses to start without one of at least 32 bytes.
- **Accessible by default.** The React app targets WCAG 2.2 AA: announced form errors, visible focus, AA contrast, and charts with screen reader summaries and table views.

## Screenshots

| Customers: search, filters, sorting and pagination | Editing a customer |
|---|---|
| ![Customer list filtered by gender and age, sorted by name, with page controls](docs/screenshots/customers.png) | ![Update drawer with profile picture dropzone and validated fields](docs/screenshots/update-customer.png) |
| **Sign in** | **Interactive API docs (Swagger UI)** |
| ![Sign-in page with the Clientele brand panel](docs/screenshots/sign-in.png) | ![Swagger UI listing the Clientele endpoints](docs/screenshots/swagger-ui.png) |

## Try it in five minutes

You need **Java 17**, **Maven 3.9**, **Node 20** and **Docker Desktop** (running). The commands work in bash and in PowerShell.

```bash
git clone https://github.com/Rimaz17/clientele.git
cd clientele
docker compose up -d db
```

In a second terminal, start the API on `http://localhost:8080`. Flyway creates the schema, and no environment variables are needed locally:

```bash
cd backend
mvn spring-boot:run
```

In a third terminal, start the React app:

```bash
cd frontend/react
cp .env.example .env
npm ci
npm run dev
```

Open **http://localhost:5173** and sign in with a demo account below. The optional Angular app runs the same way from `frontend/angular` with `npm ci` and `npm start`, on port 4200.

### Demo accounts

Locally the API uses the `dev` profile, which creates an admin and 50 demo customers with a year of sign-up history.

| Sign in as | Email | Password | What to try |
|---|---|---|---|
| **Admin** | `admin@clientele.dev` | `admin-password` | Edit, delete or change the picture of any customer. Open the dashboard. |
| **Regular user** | any email from the customer list | `password` | Update and Delete appear only on your own card. Try changing someone else through Swagger UI and the API answers `403`. |
| **New user** | sign up on the sign-up page | your choice (4 to 15 characters) | Sign-up always creates a regular user. |

These accounts exist only in the local `dev` profile and are never valid anywhere else.

### Sign in with Choreo (optional)

The sign-in page can also offer **Sign in with Choreo**, backed by [Choreo Identity & Access Management](https://choreolabs.com/documentation/identity-and-access-management/cloud/). The button appears only when the React app has the Choreo settings, and the API accepts Choreo tokens only when it has them too, so nothing changes until you set them. Choreo signs people in; it does not create Clientele accounts. Someone signing in with Choreo needs a Clientele account with the same email.

**1. Set up Choreo** at [console.cloud.choreolabs.com](https://console.cloud.choreolabs.com) and open **Identity & Access Management**.

1. Go to **Applications**, click **Add application**, choose **React** and name it `Clientele`. Keep **Username & password** as the sign-in method and click through to **Configuration**.
2. Under **Authorized redirect URIs** add `http://clientele.localhost:5173/auth/choreo/callback`, then click **Finish**.
3. Copy the **Client ID** from the application's page.
4. On the application's **Advanced** tab, under **Token attributes & response > Access token**, click **email** and **roles** to add them, then **Save**.
5. Go to **Roles**, click **Add role**, name it `clientele-admin`, skip the permissions and finish.
6. Go to **Users**, click **Add user**, and create a user whose **Email** matches a Clientele account, for example `admin@clientele.dev`. Note the **Username** you give it; that is what you sign in with.
7. To make that user an admin in Clientele, open the `clientele-admin` role, go to **Assignments**, click **Add**, tick the user and click **Add selected**.
8. Switch to the organization view (click the organization name in the header), open **Configurations**, and on the **CORS** tab add `http://clientele.localhost:5173` as an allowed origin. Click **Save changes**.
9. Go to **Deployment pipeline** and deploy the latest version to **Development**. Saved changes take effect only after a deploy.
10. On the **Development** environment page, copy the **Issuer** URL, for example `https://<id>-iam.dp1.us.cloud.choreolabs.io`.

Why `clientele.localhost` and not `localhost`: Choreo's firewall answers `403 Forbidden` to sign-in requests whose redirect URL is exactly `localhost` or `127.0.0.1`. Browsers send every `*.localhost` name to your own machine, so `http://clientele.localhost:5173` is the same Vite dev server under a name the firewall accepts.

**2. Give Clientele the values.** In the terminal that runs the API (PowerShell shown; in bash use `export NAME=value`):

```powershell
$env:CLIENTELE_CHOREO_ISSUER = "https://your-environment-id-iam.dp1.us.cloud.choreolabs.io"
$env:CLIENTELE_CHOREO_CLIENT_ID = "your-client-id"
mvn spring-boot:run
```

Add the same two values to `frontend/react/.env`, then restart `npm run dev`:

```
VITE_CHOREO_BASE_URL=https://your-environment-id-iam.dp1.us.cloud.choreolabs.io
VITE_CHOREO_CLIENT_ID=your-client-id
```

**3. Try it.** Open **http://clientele.localhost:5173**, click **Sign in with Choreo** and sign in with the Choreo user's username and password. You land on the customer list as the Clientele account with that email, as an admin if the user has the `clientele-admin` role.

| 1. Clientele's sign-in page | 2. Choreo's hosted sign-in page | 3. Back in Clientele as the admin |
|---|---|---|
| ![Clientele sign-in page with the Sign in with Choreo button under the password form](docs/screenshots/sign-in-with-choreo.png) | ![The Choreo Identity & Access Management sign-in page asking for a username and password](docs/screenshots/choreo-hosted-sign-in.png) | ![Clientele customer list signed in as admin@clientele.dev with the Admin role](docs/screenshots/signed-in-with-choreo.png) |

How it works:

1. React sends the browser to Choreo with a PKCE code challenge, using Choreo's [`@thunderid/browser`](https://www.npmjs.com/package/@thunderid/browser) SDK. The SDK loads only when someone clicks the button.
2. Choreo signs the user in and redirects back to `/auth/choreo/callback` with an authorization code, which the SDK exchanges, together with the code verifier, for an access token.
3. React posts the access token to `POST /api/v1/auth/choreo`.
4. The API checks the token's RS256 or ES256 signature against the environment's JWKS (`<issuer>/oauth2/jwks`), then the issuer, the audience (the client ID) and the expiry. It finds the account with the token's `email`, sets the role from the `roles` claim (`clientele-admin` means `ADMIN`, anything else `USER`), and returns a normal Clientele token. Every other request works exactly as after a password login.

Signing out of Clientele does not end the Choreo session, so the next **Sign in with Choreo** may go through without asking for a password. [ADR 0008](docs/adr/0008-sign-in-with-choreo.md) explains the design and the alternatives.

## Tech stack

| Area | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.0, Spring Security 6, JWT (jjwt), Bean Validation |
| Data | PostgreSQL 14, Flyway, Spring JDBC (`JdbcTemplate`), Spring Data JPA |
| Files | AWS SDK v2 for S3, with a local-disk fake for development |
| API docs | springdoc-openapi, Swagger UI |
| React app | React 18, Vite 4, Chakra UI, Recharts, Formik + Yup, Axios, React Router 6 |
| Angular app | Angular 15, PrimeNG |
| Tests | JUnit 5, Mockito, AssertJ, Testcontainers, WebTestClient, Vitest, React Testing Library |
| Delivery | Docker, docker-compose, Jib, GitHub Actions |

## Architecture

<p align="center">
  <img src="docs/architecture.png" width="640" alt="Clientele architecture: React and Angular frontends call the Spring Boot API over JWT-secured REST; the API stores data in PostgreSQL with Flyway and profile pictures in Amazon S3, with testing and CI/CD layers below">
</p>

The API is organised by feature and layered strictly: controllers handle HTTP, services own business rules and authorization, and DAOs own SQL. The [architecture overview](docs/architecture.md) has the authentication and dashboard sequence diagrams.

## API documentation

With the API running, open Swagger UI at [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html). The raw OpenAPI document is at `/v3/api-docs`. Neither needs a token.

To call a protected endpoint, sign in with `POST /api/v1/auth/login` (for example as the [demo admin](#demo-accounts)), copy the `token` from the response, and paste it into **Authorize** at the top of the page.

All endpoints live under `/api/v1`. The customer list takes query parameters for paging, sorting and filtering:

```
GET /api/v1/customers?page=0&size=20&sort=name,asc&search=ali&gender=FEMALE&minAge=18&maxAge=40
```

## Configuration

The `dev` profile needs no configuration. Any other profile, including the docker-compose API container, needs at least a JWT secret:

| Variable | Purpose |
|---|---|
| `CLIENTELE_JWT_SECRET` | Signs and verifies JWTs; at least 32 bytes (`openssl rand -base64 48`) |
| `CLIENTELE_BOOTSTRAP_ADMIN_EMAIL`, `CLIENTELE_BOOTSTRAP_ADMIN_PASSWORD` | Admin account created, or promoted, on startup |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Database connection |
| `CLIENTELE_CHOREO_ISSUER`, `CLIENTELE_CHOREO_CLIENT_ID` | Turn on [Sign in with Choreo](#sign-in-with-choreo-optional); off when either is empty |
| `CLIENTELE_CHOREO_ADMIN_ROLE` | Choreo role that makes a user an admin; `clientele-admin` by default |
| `VITE_API_BASE_URL` | Base URL of the API for the React app |
| `VITE_CHOREO_BASE_URL`, `VITE_CHOREO_CLIENT_ID` | Show the Sign in with Choreo button in the React app |

[`backend/.env.example`](backend/.env.example) lists every API variable with a placeholder. Copy it to `.env` next to `docker-compose.yml` and never commit `.env`.

## Running the tests

From the repository root, run each suite in its own terminal:

| Suite | Directory | Commands |
|---|---|---|
| API: unit, Testcontainers and integration tests (Docker must be running) | `backend` | `mvn -ntp verify` |
| React: lint, tests and build | `frontend/react` | `npm ci`, `npm run lint`, `npm test`, `npm run build` |
| Angular: build | `frontend/angular` | `npm ci`, `npm run build` |

GitHub Actions runs every suite on each pull request and on every merge to `main`.

## More documentation

- [Architecture overview](docs/architecture.md)
- [Architecture decision records](docs/adr/)
- [Changelog](CHANGELOG.md)
