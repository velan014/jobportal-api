# Job Portal: Database Design

PostgreSQL 15+ (Supabase via the Session pooler, port 5432, for local development), managed with Flyway 12 and Hibernate 7 (`ddl-auto=validate`). Five tables: users, companies, jobs, applications, saved_jobs.

## Decisions
- Role is a CHECK-constrained column on users (one role per user); no roles table.
- Money is NUMERIC(12,2). Timestamps are TIMESTAMPTZ. Ids are BIGSERIAL.
- Resume files live in cloud storage; only the URL is stored.
- resume_url exists on users (profile default) and on applications (resume used for that application).
- Job status: PENDING, OPEN, REJECTED, CLOSED. New jobs start PENDING until an admin approves.
- Soft delete: deleting a job closes it, so application history is kept.
- One company per recruiter (unique recruiter_id).

## Relationships
- users (recruiter) 1:1 companies
- companies 1:many jobs
- users (student) 1:many applications; jobs 1:many applications
- users (student) 1:many saved_jobs; jobs 1:many saved_jobs

## Schema (Flyway V1__init.sql)

```sql
CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(100)  NOT NULL,
    email         VARCHAR(150)  NOT NULL UNIQUE,
    password_hash VARCHAR(255)  NOT NULL,
    role          VARCHAR(20)   NOT NULL
                  CHECK (role IN ('STUDENT', 'RECRUITER', 'ADMIN')),
    resume_url    VARCHAR(500),
    is_blocked    BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE companies (
    id           BIGSERIAL PRIMARY KEY,
    recruiter_id BIGINT       NOT NULL UNIQUE
                 REFERENCES users(id) ON DELETE CASCADE,
    name         VARCHAR(150) NOT NULL,
    website      VARCHAR(255),
    description  TEXT,
    location     VARCHAR(150),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE jobs (
    id               BIGSERIAL PRIMARY KEY,
    company_id       BIGINT        NOT NULL
                     REFERENCES companies(id) ON DELETE CASCADE,
    title            VARCHAR(150)  NOT NULL,
    description      TEXT          NOT NULL,
    location         VARCHAR(150),
    job_type         VARCHAR(20)   NOT NULL
                     CHECK (job_type IN ('FULL_TIME','PART_TIME','INTERNSHIP','CONTRACT')),
    experience_level VARCHAR(20)   NOT NULL
                     CHECK (experience_level IN ('FRESHER','JUNIOR','MID','SENIOR')),
    salary_min       NUMERIC(12,2),
    salary_max       NUMERIC(12,2),
    deadline         DATE,
    status           VARCHAR(20)   NOT NULL DEFAULT 'PENDING'
                     CHECK (status IN ('PENDING','OPEN','REJECTED','CLOSED')),
    rejection_reason VARCHAR(500),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK (salary_max IS NULL OR salary_min IS NULL OR salary_max >= salary_min)
);

CREATE TABLE applications (
    id         BIGSERIAL PRIMARY KEY,
    job_id     BIGINT       NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    student_id BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resume_url VARCHAR(500) NOT NULL,
    cover_note TEXT,
    status     VARCHAR(20)  NOT NULL DEFAULT 'APPLIED'
               CHECK (status IN ('APPLIED','SHORTLISTED','REJECTED','HIRED')),
    applied_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (job_id, student_id)
);

CREATE TABLE saved_jobs (
    id         BIGSERIAL PRIMARY KEY,
    student_id BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id     BIGINT      NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    saved_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (student_id, job_id)
);

CREATE INDEX idx_jobs_status_created ON jobs (status, created_at DESC);
CREATE INDEX idx_jobs_company        ON jobs (company_id);
CREATE INDEX idx_jobs_title_lower    ON jobs (lower(title));
CREATE INDEX idx_applications_student ON applications (student_id);
CREATE INDEX idx_applications_job     ON applications (job_id);
```

## Rules enforced in the service layer
1. Only STUDENT can apply or save jobs; only RECRUITER can post jobs.
2. A student can apply only to OPEN jobs not past the deadline.
3. A recruiter can view or change applications only for jobs of their own company.
4. Job status flow: PENDING to OPEN or REJECTED (admin only); OPEN to CLOSED (owner or admin). Editing an OPEN job keeps it live.
5. Application status flow: APPLIED to SHORTLISTED to HIRED, or REJECTED at any step. No change after HIRED or REJECTED.
6. Public job search returns only OPEN jobs.
7. A blocked user is refused at login.

## Implementation notes
- Initial `ADMIN` user is seeded in code by `AdminSeeder` from `ADMIN_SEED_EMAIL` and `ADMIN_SEED_PASSWORD` (only when no admin exists) instead of a Flyway V2 migration.
- `JwtAuthFilter` also rejects already-issued tokens with `403` when `is_blocked = true` and `401` when the user no longer exists.
- `V1__init.sql` matches the schema above with no deviations.