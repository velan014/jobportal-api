# Job Portal API: RULES

Stack: Java 25, Spring Boot 4.

Architecture
- Packages are grouped by feature under com.jobportal.
- Flow is Controller -> Service -> Repository. Controllers hold no business logic.
- Never return entities from controllers. Use request and response DTOs (Java records).
- Map entities to DTOs in a mapper or in the service, not in the controller.

Database
- Schema changes only through new Flyway migrations. Never edit an applied migration.
- Set spring.jpa.hibernate.ddl-auto=validate.
- Money fields use BigDecimal. Timestamps use Instant.
- Avoid N+1 queries: use fetch joins or projections for list endpoints.

Security
- Passwords hashed with BCrypt. Never log passwords or tokens.
- JWT secret, database URL and storage keys come from environment variables.
- Check roles with method or URL rules, and check ownership in the service layer.
- Public registration accepts only STUDENT and RECRUITER.
- Return 404 for resources the caller is not allowed to see, 403 for role violations.

Validation and errors
- Use Jakarta validation annotations on request DTOs and @Valid in controllers.
- All errors go through GlobalExceptionHandler and return the ApiError shape from the API spec.
- Use custom exceptions: NotFoundException, ConflictException, ForbiddenException, BadRequestException.

Code style
- Constructor injection only. Lombok allowed for getters, setters and builders.
- Class names in PascalCase, endpoints in plural nouns, JSON in camelCase.
- Small methods, no commented-out code, no unused imports.

Testing
- JUnit 5 and Mockito for services. MockMvc for controllers. Cover business rules:
  duplicate application, closed job, wrong owner, illegal status change.

Working style for the agent
- Work on one module at a time, as listed in PLAN.md.
- Before writing code, list the files you will create and wait for approval.
- After writing code, explain each class in two lines and list what to test.
- Do not add features, dependencies or endpoints that are not in the docs.