# Job Portal API

Backend REST API for the Job Portal, built with Java 25, Spring Boot 4.2.0, Spring Security 7, Hibernate 7, Flyway 12, springdoc-openapi 3.x, and nimbus-jose-jwt 10.11 (HS256).

Local development database: PostgreSQL on Neon.

## Prerequisites

- Java 25 (JDK 25)
- Maven 3.9+
- PostgreSQL 15+ (Neon for local development)

## Environment variables

| Variable | Description |
|---|---|
| `DB_URL` | JDBC connection URL for the PostgreSQL database (for example, Neon). |
| `DB_USERNAME` | PostgreSQL database username. |
| `DB_PASSWORD` | PostgreSQL database password. |
| `CORS_ALLOWED_ORIGIN` | Allowed frontend origin for CORS requests. |
| `JWT_SECRET` | HS256 signing secret; must be at least 32 UTF-8 bytes. |
| `JWT_EXPIRY_SECONDS` | Access token lifetime in seconds (defaults to `86400`). |
| `ADMIN_SEED_EMAIL` | Optional email used by `AdminSeeder` to seed one admin account on startup. |
| `ADMIN_SEED_PASSWORD` | Optional password for the seeded admin account (skipped silently if unset). |

## Setup and Run (Windows PowerShell)

1. Provision a PostgreSQL database on Neon (or local PostgreSQL).

2. Set the required environment variables in PowerShell using single quotes (see `.env.example`):

```powershell
$env:DB_URL = 'jdbc:postgresql://your-neon-host/jobportal?sslmode=require'
$env:DB_USERNAME = 'your-db-username'
$env:DB_PASSWORD = 'your-db-password'
$env:CORS_ALLOWED_ORIGIN = 'http://localhost:5173'
$env:JWT_SECRET = 'replace-with-a-random-string-at-least-32-bytes'
$env:JWT_EXPIRY_SECONDS = '86400'

# Optional: seeds one ADMIN user on startup if none exists
$env:ADMIN_SEED_EMAIL = 'admin@jobportal.local'
$env:ADMIN_SEED_PASSWORD = 'your-admin-password'
```

3. Build and run the application:

```powershell
mvn spring-boot:run
```

To run with the `prod` profile:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'prod'
mvn spring-boot:run
```

## Verify Endpoints

- Health check: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

## Testing in Swagger

1. Open `http://localhost:8080/swagger-ui/index.html`.
2. Call `POST /api/auth/register` to create a `STUDENT` or `RECRUITER` account.
3. Call `POST /api/auth/login` with your credentials and copy the `token` from the response.
4. Click **Authorize**, paste the token into the `bearerAuth` field, and click **Authorize** to send `Authorization: Bearer ...` on protected endpoints such as `GET /api/users/me`.

## Run Tests

```powershell
mvn test
```
