# InventIQ — Inventory Intelligence Platform

[![InventIQ CI](https://github.com/SKotaaa/InventIQ-Java/actions/workflows/ci.yml/badge.svg)](https://github.com/SKotaaa/InventIQ-Java/actions/workflows/ci.yml)

> ## [🚀 LIVE DEMO — Try InventIQ](https://inventiq-java.pages.dev)

- **Live Application:** [inventiq-java.pages.dev](https://inventiq-java.pages.dev)
- **GitHub Source Code:** [SKotaaa/InventIQ-Java](https://github.com/SKotaaa/InventIQ-Java)

## Overview

InventIQ is a full-stack inventory management application for organizing products and stock, importing inventory and historical data, reviewing inventory analytics, and exploring demand estimates. It combines a React web interface with a Java API and a MySQL-compatible database.

## Features

- Create and manage products, update stock, and review per-product stock history.
- Import inventory and historical data from CSV or Excel files; export inventory as CSV or Excel.
- Review inventory summaries, stock health, analytics, and activity history.
- Generate demand estimates from available inventory or historical data. Optional Gemini-backed predictions and inventory insights are available when configured; deterministic local estimates are used when the integration is unavailable.
- Download inventory, stock-status, low-stock, sales, analytics, and forecast reports as PDF; export forecast data as CSV.
- Create accounts and sign in with email and password or Google OAuth2; password-reset email requires backend mail delivery to be configured.

## Technology stack

| Area | Technologies |
|---|---|
| Frontend | React, TypeScript, Vite |
| Backend | Java 21, Spring Boot 3.4.3, Spring Security, Spring Data JPA |
| Database | TiDB Cloud (MySQL-compatible), MySQL Connector/J |
| Schema migrations | Flyway |
| Authentication | Email/password and Google OAuth2; JWT-protected API access |
| Frontend hosting | Cloudflare Pages |
| Backend hosting | Render |

## Deployment architecture

```text
User's browser
    │
    ▼
Cloudflare Pages — React and TypeScript frontend
    │ HTTPS API requests
    ▼
Render — Spring Boot backend
    │ MySQL-compatible connection
    ▼
TiDB Cloud — application database
```

The frontend sends API requests to the backend using `VITE_API_BASE_URL`. Google sign-in redirects through the backend OAuth2 callback before returning to the frontend.

## Run locally

### Prerequisites

- Java 21 and Maven
- Node.js and npm
- A reachable MySQL-compatible database

### Configure the backend

Create a local database, then configure the backend environment variables listed in [Configuration](#configuration). You can use [`backend/.env.example`](backend/.env.example) as a reference for variable names. Spring Boot does **not** load `.env` files automatically; provide the variables through your shell, IDE run configuration, or a local environment manager. Do not commit local environment files or credentials.

Select the development profile with `SPRING_PROFILES_ACTIVE`. Flyway applies the database migrations when the backend starts.

From the repository root, start the backend:

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

The backend listens on port `8080` by default.

### Configure and start the frontend

The Vite development server proxies API and OAuth requests to the backend. Its default backend target is `http://localhost:8080`; set `VITE_API_PROXY_TARGET` if your backend uses a different address.

In a second terminal, from the repository root:

```bash
cd frontend
npm ci
npm run dev
```

Open the local address printed by Vite (port `5173` by default). For a separate API origin, configure `VITE_API_BASE_URL`.

## Configuration

Set values in your local environment or hosting provider's environment/secret settings. The names below match the application configuration; this README intentionally contains no credential values.

| Component | Environment variable names |
|---|---|
| Frontend API and development proxy | `VITE_API_BASE_URL`, `VITE_API_PROXY_TARGET` |
| Backend runtime and database | `SPRING_PROFILES_ACTIVE`, `SERVER_PORT`, `DB_URL`, `MYSQL_USERNAME`, `MYSQL_PASSWORD`, `DB_DRIVER` |
| Authentication and web security | `JWT_SECRET`, `JWT_EXPIRATION_MS`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL` |
| Google OAuth2 | `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI` |
| Uploaded files | `UPLOAD_DIR` |
| Optional Gemini integration | `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_TIMEOUT_SECONDS`, `GEMINI_RATE_LIMIT_PER_MINUTE` |
| Password-reset email | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `RESET_EMAIL_FROM`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS_ENABLE`, `MAIL_CONNECTION_TIMEOUT_MS`, `MAIL_TIMEOUT_MS`, `MAIL_WRITE_TIMEOUT_MS`, `EXPOSE_RESET_TOKEN_IN_DEV` |
| API documentation | `OPENAPI_ENABLED` |

Keep secrets such as database credentials, signing keys, OAuth client secrets, mail credentials, and Gemini API keys in a secret manager or untracked local environment. Never place backend secrets in frontend variables.

## Automated checks

Run backend tests from `backend/`:

```bash
mvn test
```

Run frontend checks from `frontend/`:

```bash
npm run lint
npm run build
```

## Project layout

```text
backend/   Spring Boot API, Flyway migrations, and backend tests
frontend/  React application and Vite configuration
```
