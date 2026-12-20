# BGV application: deployment handoff

## Release status

**Ready for transfer and a test deployment; not yet approved for production
or real personal data.** PostgreSQL, Neon, Render, Vercel, and an end-to-end
hosted workflow have not been verified. Complete the checks below and the
security/privacy review before production use.

**Database decision:** PostgreSQL is the only supported database, both locally
and on Neon. See `readme.md` for local setup.

Local checks on 20 December 2026:

- Backend `mvn clean test` after removing H2: 7 tests passed; 7 PostgreSQL
  integration tests were skipped because Docker or a disposable database
  was unavailable.
- Frontend `npm test`: 1 test passed; Vercel-mode production build succeeded.
- Browser check with a mocked API: required-field validation, rejected login,
  PM login and empty dashboard, bearer token, logout, and footer passed. This
  did not test the backend or a real database.
- Frontend `npm audit --audit-level=moderate`: no vulnerabilities reported.
- A prior scan of 19 selected backend dependencies found no known CVEs; it
  was not a comprehensive backend scan or security audit.
- The previous local database and trace file were removed at the owner's
  request; their data was not migrated to PostgreSQL.

## 1. Prepare the project and GitHub

1. Use the folder containing this file, `render.yaml`, `backend`, and
   `frontend` as the repository root. This folder was not a Git repository at
   handoff time. Java 21, Maven, and Node.js 22.x are suitable for local checks.
2. Before sharing or pushing, review source, screenshots, and other files for
   real personal information and secrets. Never commit environment files,
   passwords, database files, or tokens. `.gitignore` excludes common local
   data, build output, and environment files, but is not a secrets audit.
3. Create a **private** empty repository in GitHub. From this folder in
   PowerShell, replacing the URL with your own repository URL:

   ```powershell
   git init
   git add .
   git status --short
   git diff --cached
   ```

4. Review the staged files and content. Remove any sensitive material from
   staging before continuing. Then run:

   ```powershell
   git commit -m "Initial application handoff"
   git branch -M main
   git remote add origin https://github.com/YOUR_USERNAME/YOUR_REPOSITORY.git
   git push -u origin main
   ```

   Authenticate using GitHub's supported sign-in method; do not put a token in
   the URL. If the folder is already a repository, inspect its existing
   remote and history instead of blindly running these initialization steps.

## 2. Verify PostgreSQL without Docker

The test changes its target database. Create a **separate, new, empty,
disposable** Neon database named, for example, `bgv_test_handoff`. Never use
the application database or a database containing real data.

1. Obtain its host, database name, username, and password in Neon. Use this
   JDBC URL format, replacing `HOST` and `DATABASE`:

   ```text
   jdbc:postgresql://HOST:5432/DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
   ```

   The JVM trust store must trust Neon's certificate authority. Keep the
   username and password out of the URL and do not disable TLS verification.
2. Open PowerShell in `backend` and supply the test settings locally. Do not
   paste credentials into chat or source files:

   ```powershell
   $env:BGV_TEST_DATABASE_DISPOSABLE = 'true'
   $env:BGV_TEST_JDBC_URL = Read-Host 'Disposable database JDBC URL'
   $env:BGV_TEST_DATABASE_USERNAME = Read-Host 'Disposable database username'
   $env:BGV_TEST_DATABASE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Disposable database password' -AsSecureString)).Password
   mvn test "-Dtest=PostgresExternalTest"
   ```

3. Confirm the test **passes**, rather than being skipped. It checks the
   database name and empty current schema, then runs migrations, creates a
   test administrator, and checks login. It does not remove test data; use
   another new test database for another run. Close the PowerShell window to
   remove these process environment variables.

Docker is not required on your machine for hosting. With Docker available,
`mvn test` also runs the PostgreSQL access, migration recovery, and bootstrap
tests in disposable containers.

## 3. Create the application database in Neon

1. Create a **different**, empty Neon database for the application. Record
   its host, database name, username, and password in a secure password
   manager. Use the same verified JDBC URL format shown above with this
   database's host and name.
2. Configure and test backups and restoration according to your Neon plan.
   Consider the connection limit when setting the Render pool size and number
   of instances.

Migrations create a fresh schema; they **do not transfer old local data**.
The old local database was removed without migration. If another copy exists
and its data is needed, plan a separately reviewed and tested migration,
including duplicate identifiers and organization ownership.

## 4. Deploy the backend to Render

1. In Render, create a **Blueprint** from the GitHub repository. The root
   `render.yaml` selects the `backend` directory and its Dockerfile. Render
   builds the container; you do not need Docker installed locally. The
   Blueprint specifies the Free compute plan; verify the selected plan and
   price before confirming. See `flow.md` for free-tier limitations.
2. Supply these environment variables in Render, not in Git:

   | Variable | Value |
   | --- | --- |
   | `SPRING_PROFILES_ACTIVE` | `prod` (set by the Blueprint) |
   | `DATABASE_JDBC_URL` | Application Neon JDBC URL from step 3 |
   | `DATABASE_USERNAME` | Application database username |
   | `DATABASE_PASSWORD` | Application database password |
   | `CORS_ALLOWED_ORIGINS` | Exact Vercel HTTPS origin, no trailing slash; until known, use `https://placeholder.example` |
   | `BOOTSTRAP_SUPER_ADMIN_EMAIL` | Email for the first administrator |
   | `BOOTSTRAP_SUPER_ADMIN_PASSWORD` | Unique strong password, 12–72 UTF-8 bytes |
   | `JWT_SECRET` | Generated by the Blueprint; keep stable across restarts |
   | `DB_POOL_SIZE` | Optional; defaults to `5` per backend instance |

3. Deploy. Check Render logs for successful Flyway migrations and startup.
   Visit `https://YOUR-RENDER-ORIGIN/healthz`; expect `{"status":"ok"}`.
   This endpoint checks the process only, not database connectivity.
4. Record the Render HTTPS origin without a trailing slash. If startup fails,
   inspect the logs and configuration; do not blindly run Flyway repair or
   delete the database.

The bootstrap administrator is created only when the users table is empty;
bootstrap variables do not reset existing users. Demo accounts are not seeded.

## 5. Deploy the frontend to Vercel

1. Import the same GitHub repository into Vercel. Set the **Root Directory**
   to `frontend` and choose Node.js 22.x.
2. Set `VITE_API_BASE` to the Render HTTPS origin, for example
   `https://your-service.onrender.com`, with no `/api` path or trailing slash.
   Deploy using the existing Vite configuration and `dist` output directory.
3. Copy the resulting Vercel HTTPS origin. In Render, replace the placeholder
   `CORS_ALLOWED_ORIGINS` value with this exact origin and redeploy or restart.
   Multiple origins can be comma-separated, with no trailing slashes.
4. If `VITE_API_BASE` changes later, redeploy the frontend: Vite embeds the
   value at build time.

## 6. Verify before use

Use only dummy data for these checks:

1. Open Vercel, sign in with the bootstrap administrator, and verify that the
   API requests succeed without CORS errors.
2. Create a PM account with a unique numeric PS number. Sign in as that PM,
   create a request, and confirm it appears on the dashboard.
3. Sign back in as an administrator, update the request, and verify its
   history. Confirm another account cannot access data outside its scope.
4. Restart or redeploy the backend and confirm the test request and login
   still work. Verify Neon backup and restore on a separate test database.
5. After confirming administrator access, remove both bootstrap variables from
   Render and redeploy. Keep `JWT_SECRET` stable. Secure administrator
   credentials and replace any temporary credentials.

Before handling real BGV data, complete an independent security and privacy
review and address rate limiting, MFA/SSO, password reset and session security,
data retention, and backup/restore requirements. Request/history pagination
currently loads scoped records into memory before slicing, so evaluate scaling
with expected data volumes. Repeat dependency and security checks at release.
