# Job Portal API

Backend REST API for the Job Portal, built with Java 25, Spring Boot 4.2, PostgreSQL, and Flyway.

## Prerequisites

- Java 25 (JDK 25)
- Maven 3.9+
- PostgreSQL 15+

## Setup and Run (Windows PowerShell)

1. Create a PostgreSQL database (for example, `jobportal`).

2. Set the required environment variables in PowerShell (see `.env.example`):

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/jobportal"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "<your-password>"
$env:CORS_ALLOWED_ORIGIN = "http://localhost:5173"
```

3. Build and run the application:

```powershell
mvn spring-boot:run
```

To run with the `prod` profile:

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
mvn spring-boot:run
```

## Verify Endpoints

- Health check: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

## Run Tests

```powershell
mvn test
```
