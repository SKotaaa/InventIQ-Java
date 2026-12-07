# InventIQ Java

[![InventIQ CI](https://github.com/SKotaaa/InventIQ-Java/actions/workflows/ci.yml/badge.svg)](https://github.com/SKotaaa/InventIQ-Java/actions/workflows/ci.yml)

InventIQ uses a React + TypeScript frontend with a Spring Boot 3 / Java 21 backend.

## Backend: development

Requirements: Java 21, Maven 3.9+, and MySQL 8.

Create the database and a dedicated least-privilege application user before starting the API. Create `backend\.env` using the placeholders in `backend\.env.example`, then replace them with local settings. Do not overwrite an existing `.env` file. Spring Boot reads process environment variables; it does not load `.env` files automatically. From the project root, load the file into the current PowerShell process and start the backend:

```powershell
Set-Location InventIQ-Java/backend
$envFile = Join-Path (Get-Location) '.env'
if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
    throw 'backend\.env was not found.'
}
Get-Content -LiteralPath $envFile | ForEach-Object {
    $line = $_.Trim()
    if (-not $line -or $line.StartsWith('#')) {
        return
    }
    $separator = $line.IndexOf('=')
    if ($separator -lt 1) {
        throw 'Invalid .env entry; expected KEY=VALUE.'
    }
    $name = $line.Substring(0, $separator).Trim()
    $value = $line.Substring($separator + 1).Trim()
    if ($name -notmatch '^[A-Za-z_][A-Za-z0-9_]*$') {
        throw 'Invalid environment variable name in .env.'
    }
    [Environment]::SetEnvironmentVariable($name, $value, 'Process')
}
mvn spring-boot:run
```

This loader expects one unquoted `KEY=VALUE` entry per line; blank lines and lines beginning with `#` are skipped. It loads entries without printing them and applies only to this PowerShell process and its child process. Close the shell to clear these process-scoped values. The backend configuration uses `SPRING_PROFILES_ACTIVE`, `SERVER_PORT`, `DB_URL`, `MYSQL_USERNAME`, `MYSQL_PASSWORD`, `DB_DRIVER`, `JWT_SECRET`, `JWT_EXPIRATION_MS`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL`, `UPLOAD_DIR`, `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_TIMEOUT_SECONDS`, `GEMINI_RATE_LIMIT_PER_MINUTE`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `RESET_EMAIL_FROM`, SMTP transport settings, `EXPOSE_RESET_TOKEN_IN_DEV`, and `OPENAPI_ENABLED`; several have safe defaults or are optional, depending on the active profile.

Never commit real credentials. Flyway applies `src/main/resources/db/migration`; Hibernate uses `ddl-auto: validate`. Development permits Flyway baseline-on-migrate for an existing local schema. Production disables auto-baselining.

## Backend: production configuration

Set these variables in the hosting platform’s secret manager and deploy with `SPRING_PROFILES_ACTIVE=prod`:

| Variable | Requirement |
|---|---|
| `DB_URL` | Required MySQL 8 JDBC URL, configured for the database provider’s TLS |
| `MYSQL_USERNAME` | Required dedicated application account |
| `MYSQL_PASSWORD` | Required secret |
| `JWT_SECRET` | Required random value of at least 32 bytes |
| `CORS_ALLOWED_ORIGINS` | Required exact HTTPS frontend origin(s), comma-separated |
| `FRONTEND_URL` | Required canonical HTTPS frontend URL |
| `UPLOAD_DIR` | Required path on a persistent volume for uploaded product images; use shared read/write storage before running multiple backend instances |
| `SERVER_PORT` | Optional; defaults to 8080 |
| `GEMINI_API_KEY` | Optional; without it, local prediction/insight fallback is used |
| `GEMINI_MODEL` | Optional; defaults to `gemini-3.8-flash`, listed as stable in Google's model documentation |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Optional; required only for Google OAuth. Keep the secret in the backend environment only |
| `GOOGLE_REDIRECT_URI` | OAuth redirect URI; local default is `http://localhost:8080/login/oauth2/code/google`. For production, set `https://<public-backend-origin>/login/oauth2/code/google` and register that exact URI in Google Cloud Console |

For local Google OAuth, configure the authorized JavaScript origin `http://localhost:5173` and redirect URI `http://localhost:8080/login/oauth2/code/google`. The frontend dev proxy sends `/oauth2/**` and `/login/oauth2/**` to the backend; the frontend receives the short-lived exchange code only after the backend callback. In production, either set `VITE_API_BASE_URL` to the full backend API URL or route `/api/**`, `/oauth2/**`, and `/login/oauth2/**` through the same-origin reverse proxy. Never put `GOOGLE_CLIENT_SECRET` in Vite variables or frontend configuration.
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `RESET_EMAIL_FROM` | Required to enable actual password-reset email delivery; use a verified sender and provider secrets |
| `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS_ENABLE` | Optional SMTP settings; default to authenticated SMTP with STARTTLS |
| `OPENAPI_ENABLED` | Optional; defaults to false in production |

Production defaults to the `prod` profile, requires explicit DB/CORS/frontend/upload settings, disables Flyway auto-baselining, and keeps API docs disabled unless explicitly enabled. Health and info are public; metrics and API docs require an ADMIN token. H2 is test-scope only and is not packaged into the production JAR. Password reset returns a service-unavailable response until SMTP host and verified sender are configured; it does not claim that an email was sent.

The frontend retains its current bearer-token/localStorage authentication contract. The production HTML adds a Content Security Policy that restricts scripts to the app origin and blocks plugins; this reduces common injected-script paths but does not make localStorage immune to same-origin XSS. A migration to HttpOnly cookies would need coordinated login, OAuth callback, logout, CSRF, refresh/expiry, and CORS changes, so it is not included here. Configure equivalent `X-Frame-Options: DENY` and other security headers at the static frontend host; Spring sets frame protection on backend responses.

New uploaded images are stored below a user-specific directory and served only to that authenticated owner. Existing root-level image URLs remain available only to an authenticated user whose product record references that URL. For deployment, mount `UPLOAD_DIR` on a durable volume (not the container filesystem). Until all instances share durable storage and OAuth authorization state is shared or session affinity is configured, run one backend instance. The current Gemini rate limiter is process-local and also needs a shared gateway/store before horizontal scaling.

### Deployment checklist

1. Provision MySQL 8, a dedicated least-privilege account, TLS, and verified backups.
2. Set the required variables above in the deployment secret manager; do not use placeholder credentials.
3. Take a verified backup, then review and apply the additive Flyway V3–V5 migrations. V3 creates the token-revocation table, V4 adds a defaulted token-version column, and V5 creates one-time OAuth-code storage; none deletes existing application records.
4. Configure SMTP before advertising password reset; validate the Google OAuth redirect URI at the provider. Confirm health, schema validation, and migration state. Ensure `UPLOAD_DIR` is durable across restarts.
5. Build and deploy the frontend with its production API URL, configure TLS/reverse proxy, and set `CORS_ALLOWED_ORIGINS` to the exact frontend origin. Set frontend response security headers at the static host.
6. Run authenticated MySQL-backed API and browser regression tests before release.

No hosting provider or deployment manifest is currently configured. A suitable deployment shape is a static React host, a Java 21 source/buildpack or application-container host, and a managed MySQL 8 service in the same region with TLS/private networking. Uploaded images require persistent storage; a stateless ephemeral backend filesystem is not sufficient.

Production build/start and health-check commands:

```powershell
Set-Location InventIQ-Java/backend
mvn clean package
java -jar .\target\inventiq-backend-1.0.0.jar --spring.profiles.active=prod
```

The host must inject the required backend variables from its secret/environment manager before starting the JAR. Flyway runs on startup, so confirm the hosted `DB_URL` and take a verified backup before starting it against that database. Configure the platform health check to `GET /actuator/health` on `SERVER_PORT` (default `8080`). For the frontend, set `VITE_API_BASE_URL` at build time, then run `npm ci`, `npm run lint`, and `npm run build`; publish `dist/` with SPA route fallback.

The local original `inventiq` database and a restored disposable clone are verified at V5; this is not a hosted production database. The pre-migration backup was verified at `C:\Users\spkot\InventIQBackups\inventiq-pre-v4-v5-20261207-231107180-116e2638.sql` (14,097 bytes, SHA-256 `D4BC07EDEC01A2FC1499F896B7077202EF2F52A9A3537F58446624C6B5E3FEC7`). The clone migration and MySQL-backed integration checks passed; no production deployment occurred. The final H2 suite also covers password-reset invalidation and OAuth code handling. See [`../JAVA_MIGRATION_STATUS.md`](../JAVA_MIGRATION_STATUS.md) for detailed results and remaining deployment blockers.

### Backup and recovery

Before any production migration, take a consistent database backup, store it encrypted outside the application host, and verify restoration to an isolated MySQL instance. Do not test restoration against the live database. These commands prompt for the MySQL password rather than placing it in command history; run them from Command Prompt with the MySQL `bin` directory on `PATH`:

```cmd
mysqldump --host=localhost --port=3306 --user=YOUR_MYSQL_USER --password --single-transaction --routines --triggers --events --databases inventiq --result-file=inventiq-backup.sql
```

Restore only to an isolated recovery server/database, then verify the schema, migration history, and application before any cutover:

```cmd
mysql --host=RECOVERY_HOST --port=3306 --user=RECOVERY_USER --password < inventiq-backup.sql
```

Protect backups as sensitive data, restrict access, and retain them according to the hosting provider's recovery policy. Do not restore this dump over an existing production database.

## Automated tests

The test profile uses H2 and does not substitute for MySQL verification:

```powershell
Set-Location InventIQ-Java/backend
mvn clean test
mvn package
```

The latest Maven run passed 34 tests with zero failures, errors, or skips; clean compile and package succeeded. The production JAR includes MySQL Connector/J and Flyway, excludes H2 and the test-profile configuration, does not include `.env`, and passed a targeted packaged-configuration secret scan. The latest run added checks for authenticated owner-only image retrieval and SMTP reset-email construction using a mocked mail sender; no real SMTP delivery was performed.

## Frontend

Requirements: Node.js 20+ and npm.

```powershell
Set-Location InventIQ-Java/frontend
npm install
npm run lint
npm run build
npm audit
npm run dev
```

The frontend defaults to `/api`; Vite proxies it to `http://localhost:8080` in development. For a separate production API origin, build with `VITE_API_BASE_URL=https://api.example.com/api`. `VITE_API_PROXY_TARGET` is development-only.

## API and optional integrations

Protected API endpoints require `Authorization: Bearer <JWT>`. API docs are available at `/v3/api-docs` and Swagger UI at `/swagger-ui.html` when enabled; they require an ADMIN token.

Gemini is optional. When `GEMINI_API_KEY` is absent, local deterministic prediction logic remains available. Google OAuth requires both Google credentials and now uses a short-lived, single-use code exchange rather than placing a JWT in the redirect URL. Password reset invalidates existing JWTs. SMTP delivery code is included, but reset email will not be sent until valid SMTP and sender settings are configured.

Sales records currently represent decimal monthly analytics values (for example, `Mar`); they do not represent itemized sales and do not deduct product stock. Any itemized workflow must be a separate feature.
