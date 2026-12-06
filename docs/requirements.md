# Job Portal: Requirements

Status: Phase 3 in progress: modules 1 to 3 done.

Version 0.2. Stack: React, Java 25, Spring Boot 4.2.0, Spring Security 7, Hibernate 7, Flyway 12, springdoc-openapi 3.x, nimbus-jose-jwt 10.11 (HS256), PostgreSQL (Supabase via the Session pooler, port 5432, for local dev).

## 1. Purpose and scope
A web application where recruiters post jobs and students search for jobs, apply with a resume, and track their application status. An admin approves new jobs and moderates users.

In scope for the MVP: authentication, recruiter job management, student search and apply, resume upload, application tracking, and admin approval of new jobs.
Out of scope for v1: payments, chat, AI job matching, email notifications, mobile apps.

## 2. Roles
| Role | Description |
|---|---|
| Student | Searches jobs, applies, tracks applications |
| Recruiter | Creates a company profile, posts jobs, reviews applicants |
| Admin | Approves jobs, manages users |

A user has exactly one role, chosen at registration (Student or Recruiter). Admin accounts are never created through public registration; the admin is seeded in code from environment variables.

## 3. User stories

### Common
- US-01: A visitor can register with name, email, password and role.
- US-02: A user can log in and receive a JWT.
- US-03: A user can view and edit their profile.
- US-04: A visitor can browse and search open jobs without logging in.

### Student
- US-10: Filter jobs by keyword, location, job type and experience level.
- US-11: View full job details.
- US-12: Upload a resume (PDF, max 5 MB) to the profile.
- US-13: Apply to a job with the profile resume or a different one uploaded while applying, plus an optional cover note.
- US-14: Cannot apply to the same job twice.
- US-15: See all own applications and their status (Applied, Shortlisted, Rejected, Hired).
- US-16 (nice to have): Save jobs and view them later.

### Recruiter
- US-20: Create and edit the company profile.
- US-21: Post a job with title, description, location, type, salary range and deadline.
- US-22: Edit, close or delete only own jobs. Editing an approved job keeps it live.
- US-23: See applicants of each own job and download their resumes.
- US-24: Change an applicant's status.
- US-25: See each job's approval status (Pending, Open, Rejected with reason) and applicant count.

### Admin
- US-30: Approve or reject every new job post before it goes live, with a reason for rejections (Must).
- US-31 (nice to have): List, block and unblock users.
- US-32 (nice to have): Remove inappropriate jobs.
- US-33 (nice to have): See counts of users, jobs and applications.

## 4. Functional requirements
| ID | Requirement | Priority |
|---|---|---|
| FR-1 | Registration with unique email and password rules (min 8 characters, a letter and a digit) | Must |
| FR-2 | JWT login with role-based access control | Must |
| FR-3 | Recruiter job CRUD with ownership checks | Must |
| FR-4 | Public job listing with search, filters and pagination (OPEN jobs only) | Must |
| FR-5 | Resume upload to cloud storage; only the URL is stored in the database | Must |
| FR-6 | Apply to a job once per student | Must |
| FR-7 | Application status workflow, changed only by the owning recruiter | Must |
| FR-8 | Student view of own applications | Must |
| FR-9 | Company profile for recruiters | Must |
| FR-10 | Admin approval of new jobs | Must |
| FR-11 | Saved jobs | Should |
| FR-12 | Admin user management and stats | Should |
| FR-13 | Email notification on status change | Later (not in v1) |

## 5. Business rules
1. A new job starts as PENDING; only OPEN jobs appear publicly.
2. A closed, rejected or expired job cannot receive applications.
3. A recruiter sees applicants only for own jobs.
4. A student sees only own applications.
5. Application status flow: Applied, Shortlisted, Hired, or Rejected at any step. No change after Hired or Rejected.
6. Deleting a job closes it (soft delete) so student history is kept.
7. A blocked user cannot log in.
8. A recruiter needs a company profile before posting a job.

## 6. Non-functional requirements
| Area | Requirement |
|---|---|
| Security | BCrypt hashing, JWT with expiry (24 hours, no refresh tokens), CORS limited to the frontend URL, input validation, no secrets in Git |
| Performance | Paginated list APIs; typical response under 500 ms, excluding free-tier cold starts |
| Reliability | Consistent JSON error format; global exception handling |
| Usability | Responsive layout for mobile and desktop |
| Maintainability | Layered architecture, DTOs, Flyway migrations, feature-based packages |
| Documentation | Swagger/OpenAPI, README with architecture and setup |
| Testing | JUnit and Mockito for services, Postman collection for APIs |
| Deployment | Vercel (web), Render (API), Supabase (PostgreSQL via the Session pooler, port 5432), Supabase Storage or Cloudinary (files) |

## 7. Assumptions and risks
- This backend serves the Job Portal only; the Expense Tracker gets its own service and database.
- Free-tier cold starts on Render can delay the first request by up to a minute.
- Resume files are stored outside PostgreSQL.
- Scope stays controlled by the Must items; Should items start after the MVP is deployed.

## 8. Decisions made
- Students can apply with a different resume than the profile one.
- An admin approves every job before it goes live; edits to an approved job do not need re-approval.
- Email notifications are postponed to a later release.
- Withdrawing an application is postponed.
- One 24-hour access token, no refresh tokens.