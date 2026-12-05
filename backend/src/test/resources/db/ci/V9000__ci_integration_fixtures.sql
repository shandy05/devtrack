
-- =====================================================
-- DevTrack CI Integration Test Fixtures
-- Migration: V9000
--
-- Only enabled by the GitHub Actions CI environment.
-- Uses synthetic users and synthetic passwords.
--
-- Do not apply to the development or production DB.
-- =====================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =====================================================
-- 1. TEST USERS
-- =====================================================

INSERT INTO app_users (
    id,
    full_name,
    email,
    password_hash,
    role,
    enabled
)
VALUES
(
    1,
    'DevTrack Test Developer',
    'devtrack.test@example.com',
    crypt(
        'DevTrack-CI-Developer-Only-2026!',
        gen_salt('bf', 10)
    ),
    'DEVELOPER',
    TRUE
),
(
    2,
    'DevTrack Project Manager',
    'project.manager@example.com',
    crypt(
        'DevTrack-CI-Manager-Only-2026!',
        gen_salt('bf', 10)
    ),
    'PROJECT_MANAGER',
    TRUE
);

-- =====================================================
-- 2. PROJECT #1
-- =====================================================

INSERT INTO projects (
    id,
    project_key,
    name,
    description,
    status,
    created_by_id
)
VALUES (
    1,
    'DVT',
    'DevTrack Platform',
    'Synthetic project for CI integration tests',
    'PLANNING',
    2
);

-- =====================================================
-- 3. PROJECT MEMBERSHIP
-- =====================================================

INSERT INTO project_members (
    id,
    project_id,
    user_id,
    member_role,
    active
)
VALUES
(
    1,
    1,
    2,
    'PROJECT_MANAGER',
    TRUE
),
(
    2,
    1,
    1,
    'DEVELOPER',
    TRUE
);

-- =====================================================
-- 4. DEFECT #312
-- =====================================================

INSERT INTO defects (
    id,
    title,
    description,
    status,
    priority,
    severity,
    project_id,
    reported_by_id,
    assigned_to_id,
    version
)
VALUES (
    312,
    'Audit history verification defect',
    'Synthetic defect for release readiness testing',
    'IN_PROGRESS',
    'MEDIUM',
    'MINOR',
    1,
    1,
    1,
    0
);

-- =====================================================
-- 5. RELEASES #1, #2, #3
-- =====================================================

INSERT INTO project_releases (
    id,
    project_id,
    created_by_id,
    name,
    version_label,
    status,
    released_at,
    version
)
VALUES
(
    1,
    1,
    2,
    'DevTrack Version 1.0 - Release Candidate',
    '1.0.0',
    'DRAFT',
    NULL,
    0
),
(
    2,
    1,
    2,
    'DevTrack Lifecycle Verification',
    '0.0.0-lifecycle-test',
    'RELEASED',
    CURRENT_TIMESTAMP - INTERVAL '1 day',
    0
),
(
    3,
    1,
    2,
    'DevTrack Cancellation Verification',
    '0.0.0-cancellation-test',
    'CANCELLED',
    NULL,
    0
);

-- =====================================================
-- 6. LINK THE BLOCKING DEFECT TO RELEASE #1
-- =====================================================

INSERT INTO release_defects (
    release_id,
    defect_id,
    linked_by_id
)
VALUES (
    1,
    312,
    2
);

-- =====================================================
-- 7. ADVANCE IDENTITY SEQUENCES
-- Prevent later inserts from reusing explicit IDs.
-- =====================================================

SELECT setval(
    pg_get_serial_sequence('app_users', 'id'),
    (SELECT MAX(id) FROM app_users),
    TRUE
);

SELECT setval(
    pg_get_serial_sequence('projects', 'id'),
    (SELECT MAX(id) FROM projects),
    TRUE
);

SELECT setval(
    pg_get_serial_sequence('project_members', 'id'),
    (SELECT MAX(id) FROM project_members),
    TRUE
);

SELECT setval(
    pg_get_serial_sequence('defects', 'id'),
    (SELECT MAX(id) FROM defects),
    TRUE
);

SELECT setval(
    pg_get_serial_sequence('project_releases', 'id'),
    (SELECT MAX(id) FROM project_releases),
    TRUE
);

SELECT setval(
    pg_get_serial_sequence('release_defects', 'id'),
    (SELECT MAX(id) FROM release_defects),
    TRUE
);

-- =====================================================
-- END OF CI TEST FIXTURES
-- =====================================================

