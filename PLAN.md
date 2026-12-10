# Job Portal API: PLAN

Goal: REST API for a job portal with roles STUDENT, RECRUITER, ADMIN.
Stack: Java 25, Spring Boot 4.2.0, Spring Security 7, Hibernate 7, Flyway 12, springdoc-openapi 3.x, nimbus-jose-jwt 10.11 (HS256), PostgreSQL (Supabase via the Session pooler, port 5432, for local dev), Maven.

Source of truth (read before coding any module):
- docs/requirements.md
- docs/database-design.md (schema, rules)
- docs/api-spec.md (endpoints, DTOs, error format)

Build order (one module per session, commit after each):
1. [DONE] Project setup, config, GlobalExceptionHandler, ApiError, Flyway V1
2. [DONE] Security and auth: register, login, JWT filter, role checks, admin seed in code by AdminSeeder from ADMIN_SEED_EMAIL and ADMIN_SEED_PASSWORD (no Flyway V2 migration)
3. [DONE] User profile
4. [DONE] Company profile
5. [DONE] Jobs: CRUD, search with filters and paging, PENDING status
6. [DONE] Admin approval of jobs
7. [DONE] File upload (resume PDF to cloud storage)
8. [TODO] Applications: apply, my applications, applicants, status change; add applicantCount to GET /api/recruiter/jobs and allow owning recruiter signed-url access to applicants' resumes
9. [TODO] Admin users and stats
10. [TODO] Saved jobs (nice to have)
11. [TODO] Tests, Swagger, Dockerfile, CI

## Decisions log
- One 24-hour access token with no refresh tokens.
- Admin approval of every new job before it goes live.
- Students may apply with a different resume than their profile resume.
- Email notifications postponed to a later release.
- Withdrawing an application postponed to a later release.
- Editing an approved job keeps it live without requiring re-approval.
- Initial admin user is seeded in code by `AdminSeeder` from `ADMIN_SEED_EMAIL` and `ADMIN_SEED_PASSWORD` rather than a Flyway V2 migration.

Definition of done for each module: endpoints match the API spec, validation and
error format are correct, ownership and role rules are enforced, service tests pass,
and the endpoints are in the Postman collection.