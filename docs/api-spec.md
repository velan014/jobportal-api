# Job Portal: REST API Specification

Java 25, Spring Boot 4.2.0, Spring Security 7, Hibernate 7, Flyway 12, springdoc-openapi 3.x, nimbus-jose-jwt 10.11 (HS256), PostgreSQL (Supabase via the Session pooler, port 5432, for local dev). JSON over HTTPS, all endpoints under /api. Entities are never exposed; use DTOs.

## Conventions
- Auth: Authorization: Bearer <JWT>; one access token, 24 hours, no refresh tokens.
- Roles: STUDENT, RECRUITER, ADMIN.
- Pagination: page (from 0), size (default 10, max 50).
- Dates: ISO 8601. JSON uses camelCase; URLs use plural nouns.
- CORS: only the deployed frontend URL and localhost in development.

Page response:

```json
{ "content": [], "page": 0, "size": 10, "totalElements": 42, "totalPages": 5 }
```

Error response (all errors, from a global exception handler):

```json
{
  "timestamp": "2026-12-01T10:15:30Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/auth/register",
  "fieldErrors": [ { "field": "email", "message": "must be a valid email" } ]
}
```

Status codes: 400 validation or malformed request; 401 missing, invalid or expired token or wrong credentials; 403 role not allowed, not the owner, or user blocked; 404 not found or hidden; 409 duplicate email, duplicate application or illegal status change; 413 file too large.

## Endpoints

| Method | Endpoint | Access |
|---|---|---|
| POST | /api/auth/register | Public (role STUDENT or RECRUITER only) |
| POST | /api/auth/login | Public |
| GET, PUT | /api/users/me | Any user |
| GET | /api/jobs | Public (OPEN jobs; keyword, location, jobType, experienceLevel, page, size, sort) |
| GET | /api/jobs/{id} | Public (non-OPEN only for owner and admin) |
| POST | /api/jobs | Recruiter (starts PENDING) |
| PUT | /api/jobs/{id} | Recruiter (owner) |
| DELETE | /api/jobs/{id} | Recruiter (owner; closes the job, 204) |
| GET | /api/recruiter/jobs | Recruiter (status filter, applicantCount field) |
| POST | /api/jobs/{id}/apply | Student |
| GET | /api/applications/me | Student |
| GET | /api/recruiter/jobs/{id}/applicants | Recruiter (owner) |
| PATCH | /api/applications/{id}/status | Recruiter (owner) |
| POST, DELETE | /api/jobs/{id}/save | Student |
| GET | /api/saved-jobs | Student |
| GET, PUT | /api/companies/me | Recruiter |
| POST | /api/files/resume | Student (multipart, PDF, max 5 MB, returns {"url": "..."}) |
| GET | /api/admin/jobs | Admin (status filter, default PENDING) |
| PATCH | /api/admin/jobs/{id}/approval | Admin (decision APPROVE or REJECT, reason required for REJECT) |
| GET | /api/admin/users | Admin |
| PATCH | /api/admin/users/{id}/block | Admin |
| GET | /api/admin/stats | Admin |

## Key DTOs
- Register request: name (2 to 100), email (valid, unique), password (min 8, letter and digit), role.
- Login response: token, tokenType "Bearer", expiresIn 86400, user {id, name, role}.
- Job request: title, description, location, jobType, experienceLevel, salaryMin, salaryMax, deadline (not in the past).
- Job response: id, title, description, location, jobType, experienceLevel, salaryMin, salaryMax, deadline, status, rejectionReason, createdAt, company {id, name, location}.
- Apply request: resumeUrl (defaults to the profile resume), coverNote.
- Status change request: status.
- Approval request: decision, reason.

## Implementation notes
- Public job search (`GET /api/jobs`) also hides jobs whose deadline is before today (`Asia/Kolkata`).
- Approving a job via `PATCH /api/admin/jobs/{id}/approval` when its deadline has already passed (`deadline < today` in `Asia/Kolkata`) returns `409 Conflict` and leaves the job `PENDING`.
- Added `GET /api/files/resume/signed-url?url=...` (authenticated): returns `{"signedUrl": "...", "expiresIn": 300}` (5-minute expiry) for the resume owner, `ADMIN`, or a `RECRUITER` whose company owns a job with an application matching that exact `resumeUrl` (`404` otherwise).
- `PUT /api/users/me` enforces that any non-null `resumeUrl` matches the caller's own uploaded object URL (`<SUPABASE_URL>/storage/v1/object/<bucket>/<userId>/<uuid>.pdf`); `null` clears the resume.
- `GET /api/recruiter/jobs` returns `RecruiterJobResponse` including `applicantCount` (all statuses, computed in one grouped query per page).
- `PATCH /api/applications/{id}/status` allows only `APPLIED` -> `SHORTLISTED`/`REJECTED` and `SHORTLISTED` -> `HIRED`/`REJECTED` (including when the job is `CLOSED`); same-status and all other transitions return `409 Conflict`.