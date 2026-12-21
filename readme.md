# BGV Request Management System

LINk::::::::::::::::::::::::::::::::::   https://bgv-application.vercel.app/

Background verification (BGV) request tracking application for PM, PMO Admin, and Super Admin roles.

## Stack

| Layer | Technology |
|-------|------------|
| Backend | Java 21, Spring Boot 4.2.1, Spring Security, JWT, JPA, Flyway |
| Database | PostgreSQL locally and Neon PostgreSQL for hosting |
| Frontend | React 18, Vite, Axios, hash-based routing |

## Application Preview

### Login Screen

![BGV Login Screen](images/bgv-screenshot-01.jpeg)

### Dashboard

![BGV Dashboard](images/bgv-screenshot-02.jpeg)

### Request Management

![BGV Request Management](images/bgv-screenshot-03.jpeg)

### Application Screens

![BGV Application Screenshot 4](images/bgv-screenshot-04.jpeg)

![BGV Application Screenshot 5](images/bgv-screenshot-05.jpeg)

![BGV Application Screenshot 6](images/bgv-screenshot-06.jpeg)

![BGV Application Screenshot 7](images/bgv-screenshot-07.jpeg)

![BGV Application Screenshot 8](images/bgv-screenshot-08.jpeg)

![BGV Application Screenshot 9](images/bgv-screenshot-09.jpeg)

![BGV Application Screenshot 10](images/bgv-screenshot-10.jpeg)

![BGV Application Screenshot 11](images/bgv-screenshot-11.jpeg)

![BGV Application Screenshot 12](images/bgv-screenshot-12.jpeg)

![BGV Application Screenshot 13](images/bgv-screenshot-13.jpeg)

## Run Locally

### Backend

Create a separate empty PostgreSQL database for local development. From
`backend` in PowerShell, set its connection details and initial administrator:

```powershell
$env:DATABASE_JDBC_URL = Read-Host 'PostgreSQL JDBC URL'
$env:DATABASE_USERNAME = Read-Host 'Database username'
$env:DATABASE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
$env:BOOTSTRAP_SUPER_ADMIN_EMAIL = Read-Host 'Initial administrator email'
$env:BOOTSTRAP_SUPER_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Initial administrator password' -AsSecureString)).Password
mvn spring-boot:run
```

For example, the URL for a local PostgreSQL database named `bgv` is
`jdbc:postgresql://localhost:5432/bgv`. For Neon, use the TLS URL described
below. The first administrator password must contain 12–72 UTF-8 bytes.
Once that account exists, the bootstrap variables can be removed. Do not
use a real-data database with development defaults; use the `prod` profile
and hosted settings for deployment.

- API: http://localhost:8080

### Frontend

```bash
cd frontend
npm install
npm run dev
```

Application: http://localhost:5173

## Login

Enter the email and password of an enabled account. Access is determined by the
server-side role and organization, not a role selected on the login screen.

An empty database requires the bootstrap administrator credentials described
above. Existing databases are not reseeded.

## Render, Neon and Vercel

The project contains a Render Blueprint (`render.yaml`) and a Java Dockerfile.
Use the folder containing this README as the repository root.

1. Create a Neon database and obtain its host, database name, user and password.
   The JDBC URL is
   `jdbc:postgresql://HOST:5432/DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`.
   The driver's Java SSL factory uses the JVM trust store; ensure it trusts
   Neon's certificate authority. Do not disable certificate or hostname checks.
   Do not paste credentials into source files or the URL. Pool connections are
   limited by `DB_POOL_SIZE` (default 5); size this against the Neon limit and
   the number of Render instances.
2. Deploy the Blueprint to Render. Set `DATABASE_JDBC_URL`, `DATABASE_USERNAME`,
   `DATABASE_PASSWORD`, `CORS_ALLOWED_ORIGINS`, `BOOTSTRAP_SUPER_ADMIN_EMAIL`,
   and `BOOTSTRAP_SUPER_ADMIN_PASSWORD` in Render's environment settings.
   `CORS_ALLOWED_ORIGINS` is a comma-separated list of exact HTTPS frontend
   origins, without trailing slashes. The initial password must be 12–72 UTF-8
   bytes. Render generates `JWT_SECRET`; preserve it across restarts. Never use
   the development default in staging or production.
3. In Vercel select `frontend` as the root directory, set `VITE_API_BASE` to the
   Render HTTPS origin (without `/api` or a trailing slash), and deploy.
   Add the resulting Vercel origin to Render's `CORS_ALLOWED_ORIGINS`.
4. Verify `/healthz`, sign in, and provision the remaining accounts. Remove
   both bootstrap variables after verifying access; they never reset existing
   accounts. `/healthz` checks the process, not database connectivity.

Demo users are never seeded. `prod` is the supported hosted
profile. The bootstrap creates an organization and initial Super Admin only if
the users table is empty; it will not change existing users. Each new user
inherits its administrator's organization. Existing requests without an
organization are only visible to a Super Admin until an administrator assigns
them through a reviewed database migration; no tenant ownership is guessed.

The Flyway PostgreSQL migrations create a fresh schema; they do not import old
local database files. If old data is needed, back up the source and destination
and plan and test a separate data transfer, including duplicate identifiers and
organization mapping. Confirm backup and restore procedures separately.

### Validation and release limitations

Run `mvn test` in `backend` and `npm ci`, `npm audit`, `npm test`, `npm run build` in
`frontend`. The access, migration-recovery and bootstrap PostgreSQL tests require
Docker and are skipped without it.
Docker is not required on your machine for Render hosting. Alternatively,
`PostgresExternalTest` can run without Docker against a **new disposable**
PostgreSQL database, including one on Neon:

1. Create a separate, empty database whose name begins with `bgv_test_`. Never
   use your existing application database or a database containing real data.
2. Set `BGV_TEST_DATABASE_DISPOSABLE=true`, `BGV_TEST_JDBC_URL`,
   `BGV_TEST_DATABASE_USERNAME`, and `BGV_TEST_DATABASE_PASSWORD` in your
   local environment. Use the TLS JDBC URL described above for Neon and keep
   credentials out of the URL, source files, and chat.
3. From `backend`, run `mvn test -Dtest=PostgresExternalTest`. The test checks
   the database name and empty current schema, then applies migrations, creates
   a test admin, and verifies login. It does not clean up the database; create
   another empty test database for each run. Remove the opt-in environment
   variables afterward.

These safeguards do not replace checking the target yourself. Neither test
verifies your actual deployed services. Independently validate the actual
Neon/Render/Vercel configuration, login, backups and restoration.

A prior selected-dependency scan reported Spring Framework 6.2 advisories
CVE-2026-47884, CVE-2026-47890 and CVE-2026-59281. The application has since
been upgraded to Framework 7.1.1. A subsequent scan of 19 selected backend
dependencies found no known CVEs; it was not a comprehensive backend dependency
scan. Rate limiting, MFA/SSO, password reset, session
security, retention, and an independent security/privacy review remain required
before handling real data.

## Project Layout

```text
BGV_Final_v24.0/
├── backend/       Spring Boot API
├── frontend/      React UI
├── images/        Application screenshots
├── .gitignore
└── README.md
```
