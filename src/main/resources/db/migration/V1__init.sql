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

CREATE INDEX idx_jobs_status_created  ON jobs (status, created_at DESC);
CREATE INDEX idx_jobs_company         ON jobs (company_id);
CREATE INDEX idx_jobs_title_lower     ON jobs (lower(title));
CREATE INDEX idx_applications_student ON applications (student_id);
CREATE INDEX idx_applications_job     ON applications (job_id);
