# BGV application: structure and flow

This guide describes the code currently in this project, not features that may
have existed in an earlier version. For deployment steps, see
[final_handoff.md](final_handoff.md).

For the detailed system design, see [section 11](#11-system-design).

## 1. What the application does

The application tracks background-verification (BGV) requests:

1. A Super Admin signs in and creates administrator and PM accounts.
2. A PM signs in, submits requests, and monitors their own requests.
3. A PMO Admin reviews requests in their organization, updates them, and
   views their history. A Super Admin can access requests across organizations.
4. Every request creation, update, and bulk status update records a history
   snapshot in PostgreSQL.

The active user interfaces are PM, PMO Admin, and Super Admin. Other role
names appear in the code for compatibility, but this application does not
provide complete interfaces for all of them.

## 2. How the pieces connect

```text
Browser
  |
  | React screens and browser session
  v
Vercel: static frontend (frontend/)
  |
  | HTTPS JSON requests, with a bearer token after login
  v
Render: Spring Boot API (backend/)
  |
  | JDBC connection; Flyway migrations at startup
  v
Neon: PostgreSQL database
```

In local development, Vite serves the frontend on port 5173 and proxies
`/api` to the backend on port 8080. For deployment, `VITE_API_BASE` identifies
the Render HTTPS origin. Vite embeds that value when the frontend is built.
Render's `CORS_ALLOWED_ORIGINS` must include the exact frontend origin.

The code is configured for PostgreSQL, but the actual Neon connection and
hosted flow have not yet been verified.

## 3. Project structure and file purposes

Paths are relative to the project root. Every maintained source/configuration
file is listed; generated dependencies and build outputs are described
separately rather than listing thousands of generated files.

```text
.
|-- .gitignore                         # Excludes local data, dependencies, builds, and environment files.
|-- readme.md                          # Overview, local setup, deployment, and validation notes.
|-- final_handoff.md                   # Step-by-step deployment and release checklist.
|-- flow.md                            # This structure, application flow, and hosting-cost guide.
|-- render.yaml                        # Render Blueprint for the backend and its environment variables.
|-- images/                            # README screenshots, bgv-screenshot-01.jpeg through -13.jpeg.
|
|-- backend/
|   |-- .dockerignore                  # Excludes local/build files from the Docker build context.
|   |-- Dockerfile                     # Builds the Maven JAR and runs it using a Java 21 JRE.
|   |-- pom.xml                        # Java version, Spring Boot dependencies, tests, and build plugins.
|   |-- target/                        # Generated Maven classes, reports, and build output.
|   `-- src/
|       |-- main/java/com/bgv/application/
|       |   |-- BgvApplication.java    # Spring Boot entry point and MVC CORS configuration.
|       |   |-- config/
|       |   |   |-- DataSeeder.java    # Creates the initial organization and Super Admin on an empty database.
|       |   |   `-- ProductionConfigurationValidator.java # Rejects unsafe/incomplete hosted settings.
|       |   |-- controller/
|       |   |   |-- AuthController.java       # Login endpoint.
|       |   |   |-- BgvRequestController.java # Request, history, bulk update, and mapping endpoints.
|       |   |   |-- HealthController.java     # Process health endpoint.
|       |   |   `-- UserController.java       # Administrator-only user creation and listing.
|       |   |-- domain/
|       |   |   |-- entity/Organization.java   # Organization record and audit timestamps.
|       |   |   |-- entity/User.java           # Account, role, organization, PS number, and password hash.
|       |   |   |-- enums/UserRole.java        # Account role names, including legacy names.
|       |   |   |-- repository/OrganizationRepository.java # Organization database access.
|       |   |   `-- repository/UserRepository.java         # Account lookup and database access.
|       |   |-- dto/
|       |   |   |-- BgvRequestDTO.java         # Request input fields and validation.
|       |   |   |-- BulkStatusRequest.java     # Bulk update input and validation.
|       |   |   |-- auth/LoginRequest.java     # Login input.
|       |   |   |-- auth/AuthResponse.java     # Token and account details returned after login.
|       |   |   `-- auth/UserCreateRequest.java # New account input and validation.
|       |   |-- entity/
|       |   |   |-- BgvRequest.java            # Current request record and allowed field enums.
|       |   |   `-- BgvRequestHistory.java     # Historical snapshot of a request.
|       |   |-- exception/
|       |   |   `-- GlobalExceptionHandler.java # Maps errors into HTTP responses and logs unexpected errors.
|       |   |-- repository/
|       |   |   |-- BgvRequestRepository.java        # Queries current requests.
|       |   |   `-- BgvRequestHistoryRepository.java # Queries and searches history snapshots.
|       |   |-- security/
|       |   |   |-- CustomUserDetailsService.java # Loads a user for Spring Security.
|       |   |   |-- JwtAuthenticationFilter.java  # Validates bearer tokens and reloads the account.
|       |   |   |-- JwtService.java               # Creates and validates JWTs.
|       |   |   |-- SecurityConfig.java           # HTTP security, CORS, authentication, and password encoder.
|       |   |   `-- SecurityUser.java             # Account details used as the authenticated principal.
|       |   `-- service/
|       |       |-- AuthService.java           # Authenticates credentials and returns a token.
|       |       |-- BgvRequestService.java     # Request rules, authorization, updates, and history snapshots.
|       |       `-- ConfigurationService.java  # Reads the country-to-geo-region mapping.
|       |-- main/resources/
|       |   |-- application.properties        # PostgreSQL, Flyway, JWT, CORS, and application settings.
|       |   |-- application-prod.properties   # Hosted PostgreSQL connection settings.
|       |   `-- db/migration/
|       |       |-- postgresql/V1__init.sql   # Initial PostgreSQL request, history, and old upload tables.
|       |       |-- common/V2__portfolio_schema.sql # Organizations, users, and additional domain tables.
|       |       |-- common/V3__remove_excel_and_evidence.sql # Removes retired upload tables/evidence columns.
|       |       `-- common/V4__account_and_tenant_parity.sql # Tenant/actor fields and uniqueness indexes.
|       `-- test/java/com/bgv/application/
|           |-- AccessAndAuditTest.java        # PostgreSQL role, tenant, request, and audit integration tests.
|           |-- FailedMigrationRecoveryTest.java # PostgreSQL duplicate-data migration recovery test.
|           |-- PostgresBootstrapTest.java     # Containerized migration, bootstrap, and login test.
|           |-- PostgresExternalTest.java      # Opt-in test against a separate, empty disposable database.
|           |-- config/DataSeederTest.java     # Bootstrap account unit tests.
|           `-- config/DatabaseProfileConfigurationTest.java # PostgreSQL configuration/validator tests.
|
`-- frontend/
    |-- index.html                     # HTML page into which React mounts.
    |-- package.json                   # Frontend dependencies and npm commands.
    |-- package-lock.json              # Exact resolved npm dependency versions.
    |-- vite.config.js                 # Vite React plugin, development proxy, and Vercel API-origin check.
    |-- vercel.json                    # Vercel Vite build command and output directory.
    |-- node_modules/                  # Installed npm dependencies; generated locally, not source.
    |-- dist/                          # Generated frontend production build.
    `-- src/
        |-- main.jsx                   # Loads the React app and shared styles.
        |-- App.jsx                    # Login, hash navigation, role-based screens, theme, and footer.
        |-- components/
        |   |-- AdminForm.jsx          # PMO admin request table, editing, and bulk status controls.
        |   |-- History.jsx            # Searchable history page.
        |   |-- HistoryModal.jsx       # Request history dialog.
        |   |-- PmDashboard.jsx        # PM's own requests, search, filters, and details.
        |   |-- PmForm.jsx             # PM request form, validation, and submission.
        |   |-- SuperAdmin.jsx         # Cross-organization request dashboard and summary metrics.
        |   |-- ThemeToggleButton.jsx  # Switches the saved light/dark theme.
        |   `-- UserManagement.jsx     # Admin user listing and account creation.
        |-- services/
        |   |-- bgvService.js          # Axios API calls, token handling, and page collection.
        |   `-- bgvService.test.js     # Tests user-list pagination and incomplete responses.
        |-- styles/
        |   |-- admin-table.css        # Dashboard and table styles.
        |   |-- form.css               # Form, button, modal, and layout styles.
        |   |-- ltimindtree.css         # Application branding styles.
        |   `-- theme.css              # Light/dark theme variables.
        `-- utils/
            `-- requestDisplay.js      # Status labels and date-display helpers.
```

Do not include local database files, `backend/target/`, `frontend/node_modules/`,
or `frontend/dist/` in a source transfer or Git commit. The old local database
and trace file were removed at the owner's request, without migration to PostgreSQL.

## 4. Startup and first account

1. The Spring Boot application starts using PostgreSQL connection variables.
2. Flyway applies the PostgreSQL V1 and common V2-V4 migrations in order;
   Hibernate validates the entity schema.
3. During startup, the production validator checks the JWT secret, PostgreSQL
   URL, CORS origins, and bootstrap credential pairing. Outside the `test`
   profile, `DataSeeder` checks whether users exist. If
   the database is empty, both bootstrap credentials are required; it creates
   an organization named `Demo Corp` and one Super Admin. There are no
   automatically created public demo accounts. These startup checks do not
   run before Flyway's database migrations.
4. Existing users are not overwritten or reset by the seeder. After verifying
   the initial login, remove the bootstrap environment variables.

Some V2 tables describe other verification-domain concepts. They are schema
objects, not proof that candidate portals, assignments, document upload, or
verification-agent workflows are implemented. V3 explicitly removed old
Excel-upload tables and evidence columns.

## 5. Login, session, and access

1. The user enters an email and password on the React login page.
2. `POST /api/auth/login` looks up an enabled user and uses Spring Security
   with BCrypt password verification.
3. On success the API returns a JWT and account details. The frontend stores
   them in the browser's `sessionStorage` and routes the user by account role.
   The configured token lifetime is 24 hours.
4. Axios adds `Authorization: Bearer ...` to protected API requests. The
   server verifies the token and reloads the account, so disabling an account
   or changing its role affects subsequent requests.
5. On a 401 response, the frontend clears its session and returns to login.
   Logout clears the browser session; it does not provide server-side token
   revocation. Theme preference is stored separately in `localStorage`.

The frontend's route checks are navigation controls; authorization is also
enforced by the backend. `CLIENT_USER` is mapped to PM and `SYSTEM_ADMIN` to
Super Admin for compatibility with older accounts.

## 6. Roles and user provisioning

| Role | Current behavior |
| --- | --- |
| PM | Creates requests for their own numeric PS number and sees requests/history within their organization and PS number. |
| PMO Admin | Lists and updates requests within their organization, runs authorized bulk changes, and creates PM accounts for that organization. |
| Super Admin | Sees requests and user listings across organizations, can update requests and create PM, PMO Admin, or Super Admin accounts. Created accounts inherit the creator's organization. |

User creation checks the role, email uniqueness, password length (12-72 UTF-8
bytes), and, for PMs, a unique numeric PS number. Admin accounts must not
receive a PS number. The API returns account information without the password
hash. The current user screen creates and lists users; it does not provide a
password-reset or account-editing flow.

## 7. Request and history flow

### PM creates a request

1. The PM dashboard loads the signed-in PM's requests. The request form
   prefills the PM's PS number and loads the country/region mapping, with
   local defaults if the mapping request fails.
2. The PM supplies the requested-by name, RR number, employee and resource
   type, resource name, country, region, onboarding type, and other fields.
   A `YET_TO_JOIN` request requires a candidate ID; an `LTIM_ASSOCIATES`
   request requires a resource PS number. The UI applies additional checks.
3. The form sends `POST /api/bgv-requests`. The backend validates the payload,
   verifies that the actor is a PM with a matching PS number and organization,
   and checks identifier uniqueness.
4. The service records the organization, creator, timestamps, current request,
   and a `CREATE` history snapshot in one transaction. The new form starts
   with `PENDING` status.

### Admin reviews requests

1. The admin screen loads the records available to the account, then offers
   search, status filters, details, editing, and bulk status controls.
2. For a single update, `PUT /api/bgv-requests/{id}` checks the administrator's
   access. The original PM PS number and organization are retained; the
   update and an `UPDATE` snapshot are saved together.
3. Bulk status changes use `POST /api/bgv-requests/bulk-status`: IDs must be
   distinct and at most 200; every request must be accessible. A comment is
   appended and `ON_HOLD` requires a reason. The batch and `BULK_STATUS`
   snapshots share a transaction.
4. Existing incomplete identifiers can remain editable under the service's
   compatibility rule, but an existing valid required identifier cannot
   simply be removed.

| Stored status | Label shown in the UI |
| --- | --- |
| `PENDING` | BGV to be Initiated |
| `APPROVED` | BGV Initiated |
| `ON_HOLD` | BGV Stopped |
| `REJECTED` | BGV Cannot Be Initiated |

History search supports PM PS number, resource PS number, candidate ID, and
general text search. Results are filtered by the caller's role and scope.
Snapshots contain the actor and organization where available. Super Admin
dashboard counts and trends are calculated from current request data; the
trend is not a reconstruction of historical status changes.

## 8. API map

`/healthz` is public and checks the process, not database connectivity.
`/api/auth/login` is public; the remaining endpoints require authentication.
Authorization and organization scope are checked in the API.

| Method and path | Purpose |
| --- | --- |
| `POST /api/auth/login` | Authenticate and return a token and user details. |
| `GET /api/users` | List users visible to an administrator. |
| `POST /api/users` | Create an authorized user. |
| `POST /api/bgv-requests` | PM creates a request. |
| `GET /api/bgv-requests` | List requests visible to the caller. |
| `GET /api/bgv-requests/{id}` | Get an accessible request. |
| `PUT /api/bgv-requests/{id}` | Admin updates an accessible request. |
| `GET /api/bgv-requests/ps/{psNumber}` | List accessible requests for a PM PS number. |
| `POST /api/bgv-requests/bulk-status` | Admin updates a batch of request statuses. |
| `GET /api/bgv-requests/history/ps/{psNumber}` | History by PM PS number. |
| `GET /api/bgv-requests/history/resource-ps/{resourcePsNo}` | History by resource PS number. |
| `GET /api/bgv-requests/history/candidate/{candidateId}` | History by candidate ID. |
| `GET /api/bgv-requests/history/search/{term}` | Search history by PS number, resource name, candidate ID, or status. |
| `GET /api/bgv-requests/config/country-georegion-mapping` | Get the country/region mapping. |

List and history endpoints use `offset` and `limit`; the API allows a maximum
page size of 200. The server currently loads results before filtering or
slicing as applicable, and the frontend often fetches all pages. Large
datasets can therefore use
significant memory, database compute, and network transfer despite pagination.

## 9. Free hosting: what can and cannot be promised

**A small personal test deployment may fit the free tiers, but staying free
cannot be guaranteed.** Usage, existing services in the same account, plans,
data volume, build activity, provider terms, and future pricing all matter.
No hosted usage or memory-load test has been performed for this application.

The following published limits were checked on 20 December 2026:

| Service | Free-plan limits relevant here | What to watch |
| --- | --- | --- |
| Render Free web service | 750 free instance-hours per workspace per calendar month; 512 MB RAM. It sleeps after 15 minutes without inbound traffic and can take about a minute to wake. | A 31-day month has 744 hours for one continuously running instance, leaving only 6 hours of the shared allowance. Other free services also consume it. Exceeding instance-hours suspends free web services. Outbound bandwidth and builds have separate quotas and may incur charges if a payment method is present. The JVM's fit in 512 MB is untested. |
| Vercel Hobby | The plan lists 100 GB fast data transfer and 1 million CDN requests among its included usage. | Static frontend assets consume Vercel transfer/requests. Exceeding limits can pause a feature or team. Hobby terms permit personal or non-commercial use only; check eligibility for a business application. |
| Neon Free | 100 compute-unit (CU) hours/project/month, 1 GB database storage/project (20 GB account total), and 5 GB public network transfer/project. | At a constant 0.25 CU, 100 CU-hours is 400 active hours, not a full month. Larger compute or multiple computes use the allowance faster. Request history and indexes grow storage; database traffic consumes transfer. Free compute scales to zero after 5 minutes of inactivity. |

**Render Blueprint:** `render.yaml` specifies `plan: free` for the backend.
Verify the selected plan and final price in the Render dashboard before
confirming; the Blueprint has not been deployed or verified.

Do not keep the backend awake with scheduled requests just to avoid cold
starts: that increases instance-hours and may also increase database usage.
The backend uses a connection pool (default maximum 5); verify actual Neon
activity and scale-to-zero behavior in the dashboards rather than assuming it
will sleep. Set provider spending/usage controls where offered, avoid adding
paid resources unintentionally, and inspect usage and billing regularly.
Free service limits can cause suspension or downtime; they are not a
production availability guarantee.

Sources: [Render free instances](https://render.com/docs/free),
[Render Blueprint reference](https://render.com/docs/blueprint-spec),
[Render pricing](https://render.com/pricing),
[Vercel Hobby](https://vercel.com/docs/plans/hobby),
[Vercel terms, section 4](https://vercel.com/legal/terms),
[Neon plans](https://neon.com/docs/introduction/plans), and
[Neon scale to zero](https://neon.com/docs/introduction/scale-to-zero).
Check these again before deployment; plans and terms can change.

## 10. Current verification and release limits

- After H2 removal, `mvn clean test` passed 7 tests; 7 PostgreSQL integration
  tests were skipped without Docker or an opted-in disposable database.
- The frontend test and production build previously passed; see the handoff
  for the details and commands.
- PostgreSQL/Neon connectivity, deployed login, request flows, backups, and
  restoration remain unverified. Run the tests and hosted checks described in
  the handoff before relying on the application.
- BGV information is sensitive. Complete an independent security and privacy
  review and address the handoff's rate-limiting, MFA/SSO, password-reset,
  session, retention, and backup requirements before using real data.

## 11. System design

This section describes the **current implementation and intended deployment**.
It is not a claim that the hosted system has been deployed, load-tested, or
approved for production. The workflow and endpoint details are in sections
4-8 above; this section explains how the system is constructed and why those
details matter.

### 11.1 Application architecture

The application is a three-tier system: a React frontend, one Spring Boot
backend application, and one PostgreSQL database. The backend is a modular
application, not a collection of separately deployed microservices.

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart TD
    subgraph AClient["Client"]
        ABrowser["Browser with React interface"]
        ASession["Browser session storage"]
    end
    subgraph AFrontend["Frontend hosting - Vercel"]
        AAssets["Static HTML and JavaScript"]
    end
    subgraph ABackend["Backend hosting - Render"]
        ASecurity["Spring Security and JWT filter"]
        AApi["Spring MVC API"]
        ALogic["Business services and validation"]
        AData["Spring Data JPA and Flyway"]
    end
    subgraph ADatabase["Database hosting - Neon"]
        APostgres[("PostgreSQL")]
    end
    AAssets -->|"serves interface"| ABrowser
    ABrowser -->|"stores session"| ASession
    ABrowser -->|"HTTPS API requests"| ASecurity
    ASecurity -->|"passes authorized requests"| AApi
    AApi -->|"delegates rules"| ALogic
    ALogic -->|"reads and writes"| AData
    AData -->|"JDBC with TLS when configured"| APostgres
```

In the diagram, Vercel, Render, and Neon are the intended hosts. The browser
calls the backend directly; the database is not accessed directly by the
browser. In local development, Vite provides an `/api` proxy instead.

#### Technology stack summary

| Layer | Technology | Version/configuration | Purpose |
| --- | --- | --- | --- |
| Browser | React, React DOM, Axios | React 18; Axios 1.x | Screens, user interaction, API requests, and browser session. |
| Frontend build | Vite | 7.x | Builds static files; provides the local development proxy. |
| API | Java and Spring Boot MVC | Java 21; Spring Boot 4.2.1 | HTTP routing, validation, and application startup. |
| Security | Spring Security, BCrypt, JWT | Spring Security managed by Spring Boot; JJWT 0.11.5 | Credential verification, token authentication, and access checks. |
| Data access | Spring Data JPA, Hibernate, HikariCP | Managed by Spring Boot; pool maximum defaults to 5 | Persists data and manages database connections. |
| Schema | Flyway | Managed by Spring Boot | Applies versioned database migrations on startup. |
| Database | PostgreSQL, PostgreSQL JDBC driver | Driver 42.7.12; server version depends on the selected database | Stores accounts, organizations, requests, and request history. |
| Testing | JUnit, Spring test, Testcontainers, Node test runner | Testcontainers 1.21.4 | Unit and opt-in/disposable PostgreSQL integration tests. |
| Deployment | Docker, Vercel, Render, Neon | Intended configuration | Builds and serves the two applications and PostgreSQL. |

#### Data storage and external services

PostgreSQL is the application's only configured database. The current code
does not depend on a message queue, Redis cache, email service, or external
verification provider. The frontend and backend are deployed separately;
the browser's `sessionStorage` stores the login token and session details.
The deployment uses environment variables for connection and security
settings rather than hard-coding hosted credentials.

#### Key architectural decisions

- Controllers receive HTTP requests; services apply request and authorization
  rules; JPA repositories access PostgreSQL. User provisioning currently lives
  directly in `UserController` rather than a separate user service.
- Requests and their history snapshots are saved together in a transaction.
  PostgreSQL indexes help enforce unique identifiers.
- JWT authentication is stateless on the server, but each protected request
  reloads the account from PostgreSQL so current account status and role are
  applied.

### 11.2 Component relationships

Components are grouped by layer to show dependencies without drawing every
class. The full file-by-file inventory is in section 3.

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    subgraph CPresentation["Presentation"]
        CScreens["React screens and forms"]
        CClient["Axios API client"]
        CControllers["Spring REST controllers"]
    end
    subgraph CBusiness["Business logic"]
        CAuth["Authentication service"]
        CRequests["Request service"]
        CUsers["User provisioning rules"]
        CConfig["Country mapping service"]
    end
    subgraph CDataAccess["Data access"]
        CRepos["JPA repositories"]
        CEntities["JPA entities"]
    end
    subgraph CInfrastructure["Cross-cutting infrastructure"]
        CFilter["JWT and security filters"]
        CErrors["Exception handler"]
        CMigrations["Flyway migrations"]
    end
    CScreens -->|"calls"| CClient
    CClient -->|"HTTP JSON"| CControllers
    CControllers -->|"login"| CAuth
    CControllers -->|"request operations"| CRequests
    CControllers -->|"user operations"| CUsers
    CControllers -->|"country mapping"| CConfig
    CAuth -->|"account lookup"| CRepos
    CRequests -->|"queries and saves"| CRepos
    CUsers -->|"queries and saves"| CRepos
    CRepos -->|"maps"| CEntities
    CFilter -.->|"authenticates"| CControllers
    CFilter -.->|"loads account"| CRepos
    CErrors -.->|"maps errors"| CControllers
    CMigrations -.->|"defines database schema"| CEntities
```

#### Component inventory

| Component | Layer | Type | Responsibility |
| --- | --- | --- | --- |
| `App.jsx` and components | Presentation | React UI | Login, navigation, PM/admin screens, forms, and history. |
| `bgvService.js` | Presentation | API client | Adds bearer tokens, calls the API, handles 401 responses, and collects pages. |
| Controllers | API | REST controllers | Accept HTTP input, perform endpoint-level checks, and return JSON. |
| `AuthService` | Business logic | Service | Authenticates credentials and creates the login response. |
| `BgvRequestService` | Business logic | Service | Validates and scopes request operations; saves current records and history. |
| `UserController` | API/business logic | Controller | Validates and provisions users and scopes user listings. |
| `ConfigurationService` | Business logic | Service | Reads the configured country/geo-region mapping. |
| Repositories and entities | Data access | JPA | Query and map accounts, organizations, requests, and history. |
| Security classes | Infrastructure | Filters and services | Validate JWTs, reload users, enforce authenticated access, and hash passwords. |
| `GlobalExceptionHandler` | Infrastructure | Exception handler | Translates application errors to HTTP JSON responses. |
| Flyway | Infrastructure | Migration engine | Creates and evolves the PostgreSQL schema. |

### 11.3 Data model and relationships

The main implemented request flow uses four tables. Arrows below represent
the way the application relates data, not a claim that every link is enforced
by a database foreign key.

```text
organizations
  | 1 organization can have many users
  +---- users.organization_id                 [database foreign key]
  |
  +---- bgv_requests.organization_id          [logical reference]
           |
           +---- bgv_request_history.bgv_request_id  [logical reference]

users.id <- bgv_requests.created_by_user_id   [logical reference]
users.id <- bgv_request_history.actor_user_id [logical reference]
```

| Table | Important fields | Role in the current flow |
| --- | --- | --- |
| `organizations` | `id`, `name`, creation/update timestamps | Groups accounts and scopes PMO/PM request access. |
| `users` | `id`, `email`, `password_hash`, `role`, `organization_id`, `ps_number`, `enabled` | Stores login and authorization information. |
| `bgv_requests` | `id`, `organization_id`, `created_by_user_id`, `ps_number`, `candidate_id`, `resource_ps_no`, `status`, dates, comments | Holds the current version of each request. |
| `bgv_request_history` | `history_id`, `bgv_request_id`, `organization_id`, `actor_user_id`, `action`, `snapshot_at`, copied request fields | Holds snapshots from request creation, update, and bulk status changes. |

`users.organization_id` has a foreign-key constraint. The request/history
references shown above are nullable columns without corresponding foreign keys
in the current migrations. Legacy rows may lack organization information;
they are visible to Super Admin but are not automatically assigned to a
tenant. Application-generated UUID strings identify records.

V4 creates database-wide unique indexes for non-null user emails and PS
numbers, request candidate IDs, and resource PS numbers. These uniqueness
rules are **not per organization**. Search and organization indexes are also
defined in the migrations. Database constraints complement, but do not replace,
the service's validation.

The V2 migration also creates `candidates`, `verification_requests`,
`verification_checks`, `verification_assignments`, `documents`,
`verification_notes`, and `audit_logs`. They are schema objects; the active
BGV request workflow described here does not implement full screens and APIs
for those tables. Request snapshots are stored in `bgv_request_history`, not
in the separate `audit_logs` table.

### 11.4 Detailed request journey

**Example: a PM submits a request**

```text
1. PM form             -> Axios client: create request with session token
2. Axios client        -> Render API: POST JSON with bearer token
3. Security filter     -> PostgreSQL: reload the account and validate access
4. Controller          -> DTO validation: reject malformed or missing input
5. Request service     -> repositories: check PM scope and identifiers
6. Request service     -> PostgreSQL: save request and CREATE snapshot
7. PostgreSQL          -> service: commit the transaction
8. Controller          -> browser: return created request as JSON
```

The same security and data-access layers are involved in admin updates.
For a bulk update, the service first validates and authorizes the entire set,
then saves each change and snapshot in one transaction. If an operation
fails and the transaction rolls back, neither its request changes nor its
history snapshots should be committed.

**Example: login**

```text
Browser -> login endpoint -> AuthService -> account lookup
        -> Spring Security password check -> JWT creation -> browser session
```

The `JWT_SECRET` must remain stable across backend restarts if existing tokens
are expected to remain valid. Token expiry defaults to 24 hours. Logging out
clears the browser's copy; it does not revoke a previously issued token on
the server.

### 11.5 Deployment and configuration design

| Part | Build/deploy behavior | Configuration and dependency |
| --- | --- | --- |
| Frontend | Vercel runs the Vite build and serves `dist`. | `VITE_API_BASE` must be the backend HTTPS origin at build time. Rebuild the frontend after changing it. |
| Backend | Render uses the multi-stage Dockerfile: Maven builds a JAR, then Java 21 runs it. The Docker build skips tests. | `SPRING_PROFILES_ACTIVE=prod`, database variables, CORS origins, and a stable JWT secret are required. Bootstrap credentials are needed for a new empty database. |
| Database | Neon supplies PostgreSQL and persistent database storage. | The backend needs a JDBC URL, username, and password. Use the TLS configuration described in the handoff. Flyway applies migrations at backend startup. |

The backend's Docker filesystem is not the persistent application database.
Render's Free service may sleep and lose local filesystem changes, while Neon
stores the database separately. `/healthz` only indicates that the API
process responds; it does not prove that the database is reachable or that
login and request operations work.

The Render Blueprint specifies the free compute plan. See section 9 before
deployment, and verify the actual plan and price in the dashboard.
The free-tier setup, Neon connection, startup memory usage, and deployed
end-to-end flow have not been verified.

### 11.6 Security and trust boundaries

| Boundary | Current design | Important limitation |
| --- | --- | --- |
| Browser to frontend | Static files are served to the user; route checks select role-specific screens. | Browser checks are not authorization. A browser can be modified by its user. |
| Browser to API | Hosted requests use HTTPS; CORS allows configured frontend origins; JWT is sent in the authorization header. | CORS is not an authorization mechanism. Browser-accessible session storage requires careful protection against script injection. |
| API authentication | Passwords use BCrypt; JWTs are validated and accounts reloaded on protected requests. | There is no implemented MFA, password reset, server-side token revocation, or login rate limiting. |
| Authorization and tenants | Backend checks role, organization, and, for PMs, PS number. Super Admin has cross-organization visibility. | Tenant scope is primarily application-enforced; some organization/reference columns have no database foreign key. Independent authorization testing remains necessary. |
| API to database | PostgreSQL credentials are provided in environment variables; hosted TLS is configured through the JDBC URL. | Actual certificate trust, deployed secrets handling, backup access, and database connection have not been verified. |
| Audit history | Request writes create history snapshots with action and actor where available. | This is not a complete or tamper-proof audit system, and account changes are not comprehensively audited by this flow. |

Treat candidate information and request comments as sensitive. Before real
use, establish access controls, retention and deletion policies, backup and
restore procedures, incident response, and an independent privacy/security
review.

### 11.7 Reliability, scale, and operational behavior

| Concern | Current behavior | Implication |
| --- | --- | --- |
| Availability | One frontend, one API deployment, and one PostgreSQL service are intended. Free services can sleep or be suspended. | No high-availability, uptime, or recovery guarantee has been established. |
| Database connections | HikariCP defaults to a maximum of 5 connections per backend instance. | Multiple instances can use up to roughly instance count times pool size, plus other clients. Size against the actual database limit. |
| Read scale | Request, user, and history pagination happens after loading and/or filtering results; the frontend frequently collects all pages. | Larger datasets can increase database work, API memory, transfer, and browser memory. SQL-level scoped pagination is a future improvement, not a current feature. |
| Write consistency | Create, update, and bulk operations use database transactions with request history. | An error during a transaction can roll back the request and its snapshot together. |
| Concurrent edits | The current request entity has no version field or explicit optimistic-lock check. | Concurrent updates can overwrite one another; review before multi-user production use. |
| Retries and duplicates | There is no explicit idempotency-key mechanism for API writes. | If a response is lost, check the current record/history before retrying; a request may already have committed. |
| Recovery | Flyway runs migrations at startup; backup and restore depend on the database/operator setup. | Test restoration separately. Do not blindly repair Flyway or modify a production database after an error. |
| Observability | The process health endpoint and application logs are available. | Database readiness, business metrics, alerts, and end-to-end monitoring are not established by this code. Avoid logging sensitive data or credentials. |
| Errors | Validation and conflict errors are mapped to HTTP responses; unexpected exceptions are logged and returned as generic server errors. | Cold starts, network failures, and database failures still need real deployment testing and operational handling. |
| Testing | Unit tests run without PostgreSQL; integration tests use a disposable PostgreSQL container or the explicit external test. | PostgreSQL integration tests were skipped in the last local run. A passing unit suite is not proof of hosted readiness. |

There are no measured throughput, response-time, storage-growth, recovery-time,
or concurrent-user guarantees. Establish targets and measure with dummy data
before committing to a production workload. Keep the existing deployment and
security blockers in sections 9-10 visible when reviewing this design.
