# Job Portal API

Backend REST API for a multi-role Job Portal built with Java 25, Spring Boot 4.2.0, Spring Security 7, Hibernate 7, Flyway 12, and PostgreSQL. Recruiters manage company profiles, post jobs, and review applicants; students upload PDF resumes, search open jobs, and track applications; administrators moderate job listings before they go live.

**Live demo:** coming soon

---

## Features by Role

- **Public**
  - Register as `STUDENT` or `RECRUITER` and log in with email and password.
  - Browse and search `OPEN` jobs (with non-expired deadlines) using keyword, location, employment type, experience level, sorting, and pagination.
  - View public job details (stale or invalid Bearer tokens on public job `GET` routes fall back to anonymous browsing).
- **Student**
  - View and update own profile (`name` and verified `resumeUrl`).
  - Upload a PDF resume (max 5 MB, validated by extension, content type, and `%PDF-` magic bytes) to a private Supabase Storage bucket.
  - Apply to `OPEN` jobs with the profile resume or a different uploaded resume and an optional cover note.
  - Track own application statuses (`APPLIED`, `SHORTLISTED`, `REJECTED`, `HIRED`) and download own uploaded resumes via short-lived signed URLs.
- **Recruiter**
  - Create and update one company profile.
  - Create (`PENDING`), edit (`OPEN` stays live; `REJECTED` resubmits as `PENDING`), soft-close (`CLOSED`), and list own jobs with total `applicantCount`.
  - Review applicants for own jobs and transition statuses (`APPLIED` to `SHORTLISTED`/`REJECTED`; `SHORTLISTED` to `HIRED`/`REJECTED`).
  - Generate short-lived signed URLs for resumes submitted to own company jobs.
- **Admin**
  - List jobs by moderation status (`PENDING` oldest-first, others newest-first).
  - Approve (`OPEN`) or reject (`REJECTED` with required reason) pending jobs, enforcing deadline and concurrency guards.

---

## Architecture

```mermaid
flowchart LR
    Web["React Frontend (Vercel)"] -->|"HTTPS / JSON + Bearer JWT"| Api["Job Portal API (Spring Boot on Render)"]
    Api -->|"JDBC + Flyway (Session Pooler)"| Db["PostgreSQL (Supabase)"]
    Api -->|"REST API (Service Role Key)"| Storage["Supabase Storage (Private resumes bucket)"]
```

- Layered feature-package design (`Controller -> Service -> Repository`) with Java record DTOs and global `ApiError` exception handling.
- Open Session in View (`spring.jpa.open-in-view=false`) is disabled; entity associations are fetched explicitly with `@EntityGraph` or `JOIN FETCH` inside `@Transactional` service methods.

---

## Tech Stack

- **Language & Runtime:** Java 25 (Eclipse Temurin)
- **Framework:** Spring Boot 4.2.0, Spring Web MVC, Spring Security 7, Spring Data JPA, Hibernate 7, Bean Validation
- **Authentication:** Stateless HS256 JWT (`nimbus-jose-jwt` 10.11, 24-hour expiry) + BCrypt password hashing
- **Database & Migrations:** PostgreSQL 15+ (Supabase Session Pooler, port 5432), Flyway 12 (`ddl-auto=validate`)
- **File Storage:** Supabase Storage REST API via Spring `RestClient` (private bucket + 300-second signed links)
- **API Docs:** `springdoc-openapi` 3.2.1 (Swagger UI, disabled by default in `prod`)
- **Testing & CI:** JUnit 5, Mockito, MockMvc (`@WebMvcTest`), `MockRestServiceServer`, GitHub Actions, Docker

---

## Environment Variables

| Variable | Required in `prod` | Default | Description |
|---|---|---|---|
| `DB_URL` | Yes | — | JDBC connection URL for PostgreSQL (Supabase Session pooler on port 5432). |
| `DB_USERNAME` | Yes | — | PostgreSQL username (for example, `postgres.PROJECTREF`). |
| `DB_PASSWORD` | Yes | — | PostgreSQL password. |
| `CORS_ALLOWED_ORIGIN` | Yes | `http://localhost:5173` (`dev` only) | Comma-separated allowed origins starting with `http://` or `https://` (wildcard `*` rejected). |
| `JWT_SECRET` | Yes | — | HS256 signing secret; must be at least 32 UTF-8 bytes. |
| `JWT_EXPIRY_SECONDS` | No | `86400` | JWT lifetime in seconds. |
| `PORT` | No | `8080` | HTTP server port (`prod` profile; Render injects `PORT`). |
| `SWAGGER_ENABLED` | No | `false` (`prod`), `true` (`dev`) | Enables `/v3/api-docs` and `/swagger-ui` in `prod` only when set to `true`. |
| `ADMIN_SEED_EMAIL` | No | — | Email for seeding one initial `ADMIN` user on startup if none exists. |
| `ADMIN_SEED_PASSWORD` | No (min 12 chars if set in `prod`) | — | Password for seeded admin; skipped with a warning in `prod` if under 12 characters. |
| `SUPABASE_URL` | No (required for file endpoints) | — | Supabase project base URL for Storage API calls. |
| `SUPABASE_SERVICE_KEY` | No (required for file endpoints) | — | Server-side Supabase service role key (never exposed to clients). |
| `SUPABASE_RESUME_BUCKET` | No | `resumes` | Private Supabase Storage bucket name for resume PDFs. |

---

## Run Locally (Windows PowerShell)

1. Provision a PostgreSQL database (for example, Supabase via the Session pooler on port `5432`).
2. Set environment variables in PowerShell using single quotes (see `.env.example`):

```powershell
$env:DB_URL = 'jdbc:postgresql://aws-1-ap-northeast-1.pooler.supabase.com:5432/postgres?sslmode=require'
$env:DB_USERNAME = 'postgres.PROJECTREF'
$env:DB_PASSWORD = 'replace-with-your-db-password'
$env:CORS_ALLOWED_ORIGIN = 'http://localhost:5173'
$env:JWT_SECRET = 'replace-with-a-random-string-at-least-32-bytes'
$env:JWT_EXPIRY_SECONDS = '86400'

# Optional: seed an initial ADMIN user on startup
$env:ADMIN_SEED_EMAIL = 'admin@jobportal.local'
$env:ADMIN_SEED_PASSWORD = 'replace-with-admin-password'

# Optional: enable resume upload and signed-url endpoints
$env:SUPABASE_URL = 'https://your-project-ref.supabase.co'
$env:SUPABASE_SERVICE_KEY = 'replace-with-supabase-service-key'
$env:SUPABASE_RESUME_BUCKET = 'resumes'
```

3. Start the API in `dev` mode:

```powershell
mvn spring-boot:run
```

4. To test the `prod` profile locally with Swagger UI enabled:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'prod'
$env:SWAGGER_ENABLED = 'true'
$env:ADMIN_SEED_PASSWORD = 'replace-with-12plus-char-admin-password'
mvn spring-boot:run
```

- Health check: `http://localhost:8080/actuator/health`
- Swagger UI (when enabled): `http://localhost:8080/swagger-ui/index.html`

---

## API Overview

| Method | Endpoint | Access | Notes |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Registers `STUDENT` or `RECRUITER`. |
| `POST` | `/api/auth/login` | Public | Returns 24h Bearer JWT and user summary. |
| `GET`, `PUT` | `/api/users/me` | Authenticated | View/update profile; non-null `resumeUrl` must belong to caller. |
| `GET`, `PUT` | `/api/companies/me` | `RECRUITER` | Get (`404` if missing) or upsert company (`201`/`200`). |
| `GET` | `/api/jobs` | Public | Search `OPEN`, non-expired jobs with paging and allowlisted sort. |
| `GET` | `/api/jobs/{id}` | Public / Owner / `ADMIN` | Non-`OPEN` jobs visible only to owning recruiter and `ADMIN`. |
| `POST` | `/api/jobs` | `RECRUITER` | Creates `PENDING` job (requires company profile). |
| `PUT` | `/api/jobs/{id}` | `RECRUITER` (owner) | Updates job (`OPEN` stays `OPEN`; `REJECTED` resets to `PENDING`). |
| `DELETE` | `/api/jobs/{id}` | `RECRUITER` (owner) | Soft-closes job (`204`). |
| `GET` | `/api/recruiter/jobs` | `RECRUITER` | Lists own jobs with `applicantCount`. |
| `GET` | `/api/admin/jobs` | `ADMIN` | Lists jobs by status (`PENDING` oldest-first by default). |
| `PATCH` | `/api/admin/jobs/{id}/approval` | `ADMIN` | `APPROVE` or `REJECT` (reason required for `REJECT`). |
| `POST` | `/api/files/resume` | `STUDENT` | Uploads PDF (max 5 MB) to private Supabase Storage. |
| `GET` | `/api/files/resume/signed-url` | Owner / `ADMIN` / Owning `RECRUITER` | Issues 300-second signed download link. |
| `POST` | `/api/jobs/{id}/apply` | `STUDENT` | Applies once per job using profile or own uploaded resume. |
| `GET` | `/api/applications/me` | `STUDENT` | Lists own applications newest-first. |
| `GET` | `/api/recruiter/jobs/{id}/applicants` | `RECRUITER` (owner) | Lists applicants with optional status filter. |
| `PATCH` | `/api/applications/{id}/status` | `RECRUITER` (owner) | Transitions `APPLIED -> SHORTLISTED/REJECTED`, `SHORTLISTED -> HIRED/REJECTED`. |

---

## Run Tests

All unit and `@WebMvcTest` slice tests run without a live database or network connection:

```powershell
mvn test
```

---

## Build and Run with Docker

Build the multi-stage image (`maven:3.9-eclipse-temurin-25-alpine` + `eclipse-temurin:25-jre-alpine`):

```powershell
docker build -t jobportal-api:local .
```

Run the container with `prod` environment variables:

```powershell
docker run --rm -p 8080:8080 `
  -e DB_URL='jdbc:postgresql://aws-1-ap-northeast-1.pooler.supabase.com:5432/postgres?sslmode=require' `
  -e DB_USERNAME='postgres.PROJECTREF' `
  -e DB_PASSWORD='replace-with-your-db-password' `
  -e CORS_ALLOWED_ORIGIN='http://localhost:5173' `
  -e JWT_SECRET='replace-with-a-random-string-at-least-32-bytes' `
  jobportal-api:local
```

---

## Deployment (Render)

1. Create a **Web Service** on Render connected to this repository and select **Docker** as the runtime so Render builds from `Dockerfile`.
2. Set all required `prod` environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `CORS_ALLOWED_ORIGIN`, `JWT_SECRET`) plus optional `SUPABASE_*` and `ADMIN_SEED_*` variables in the Render dashboard.
3. Configure the Render health check path to `/actuator/health`.
4. Note that on Render's free tier, cold starts after idle sleep can take up to a minute before the first request responds.

---

## Security Decisions

- **Stateless JWT + BCrypt:** Passwords are hashed with BCrypt; login returns identical `401` errors for unknown emails and wrong passwords, and `JwtAuthFilter` enforces `is_blocked` on every authenticated request.
- **No wildcard CORS with credentials:** `CorsConfig` trims comma-separated origins, requires `http://` or `https://`, rejects `*` when credentials are enabled, and fails startup in `prod` if `CORS_ALLOWED_ORIGIN` is unset.
- **Hardened `prod` defaults:** Swagger/OpenAPI routes are disabled and unpermitted unless `SWAGGER_ENABLED=true`, error stack traces and binding messages are hidden, `/actuator/health` hides details (`show-details=never`), and `AdminSeeder` skips seeding in `prod` if `ADMIN_SEED_PASSWORD` is shorter than 12 characters.
- **Private storage & strict URL validation:** Resumes live in a private Supabase Storage bucket accessed only via backend-issued 300-second signed URLs; `ResumeUrlParser` enforces strict regex/prefix checks, and `SupabaseStorageClient` rewrites returned signed paths onto the configured `SUPABASE_URL` host.
- **Security headers & safe logging:** Responses include `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, and `Strict-Transport-Security` on HTTPS requests. Tokens, passwords, secrets, request bodies, cover notes, and storage keys are never logged.
