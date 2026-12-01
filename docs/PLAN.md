# Job Portal API: PLAN

Goal: REST API for a job portal with roles STUDENT, RECRUITER, ADMIN.
Stack: Java 17, Spring Boot 3, Spring Security (JWT), Spring Data JPA, PostgreSQL, Flyway, Maven.

Source of truth (read before coding any module):
- docs/requirements.md
- docs/database-design.md (schema, rules)
- docs/api-spec.md (endpoints, DTOs, error format)

Build order (one module per session, commit after each):
1. Project setup, config, GlobalExceptionHandler, ApiError, Flyway V1 and V2
2. Security and auth: register, login, JWT filter, role checks
3. User profile
4. Company profile
5. Jobs: CRUD, search with filters and paging, PENDING status
6. Admin approval of jobs
7. File upload (resume PDF to cloud storage)
8. Applications: apply, my applications, applicants, status change
9. Admin users and stats
10. Saved jobs (nice to have)
11. Tests, Swagger, Dockerfile, CI

Definition of done for each module: endpoints match the API spec, validation and
error format are correct, ownership and role rules are enforced, service tests pass,
and the endpoints are in the Postman collection.