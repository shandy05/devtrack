
# DevTrack — Release Management API

## Overview

The Release Management module allows authorized project
members to create releases, manage release lifecycles,
associate defects, and inspect release readiness.

Base URL (local development):

http://localhost:8083

All API endpoints begin with /api.

## Authentication

All release endpoints require a valid JWT bearer token.

Authorization: Bearer YOUR_ACCESS_TOKEN

Access rules:

- ADMIN: Can view and manage project releases.
- PROJECT_MANAGER: Can manage releases in projects
  where they have active membership.
- DEVELOPER / TESTER: Can view release information
  in projects where they have active membership.
- Users without active project access cannot view
  the project's releases.

These permissions are enforced by backend services.

## Release Statuses

- DRAFT
- PLANNED
- IN_PROGRESS
- RELEASED
- CANCELLED

Allowed transitions:

DRAFT -> PLANNED
DRAFT -> CANCELLED

PLANNED -> IN_PROGRESS
PLANNED -> CANCELLED

IN_PROGRESS -> RELEASED
IN_PROGRESS -> CANCELLED

RELEASED and CANCELLED are terminal states.

## 1. Create Release

POST /api/projects/{projectId}/releases

Project manager or administrator access required.

Request:

{
  "name": "DevTrack Version 1.1",
  "versionLabel": "1.1.0",
  "description": "Maintenance release",
  "plannedReleaseAt": "2027-07-01T10:00:00Z"
}

Success: HTTP 201

New releases start in DRAFT status.

Each version label must be unique within its project.

## 2. List Project Releases

GET /api/projects/{projectId}/releases?page=0&size=10

Success: HTTP 200

Returns a paginated collection of project releases.

Default page: 0
Default size: 10
Maximum size: 100

## 3. Get Release Details

GET /api/projects/{projectId}/releases/{releaseId}

Success: HTTP 200

Response fields:

- id
- projectId
- name
- versionLabel
- description
- status
- plannedReleaseAt
- releasedAt
- createdById
- createdByName
- createdAt
- updatedAt
- version

The version field is used for optimistic locking.

## 4. Update Release Metadata

PUT /api/projects/{projectId}/releases/{releaseId}

Request:

{
  "name": "DevTrack Version 1.1 RC",
  "versionLabel": "1.1.0",
  "description": "Updated release description",
  "plannedReleaseAt": "2027-07-02T10:00:00Z",
  "expectedVersion": 0
}

Success: HTTP 200

Metadata updates are permitted for DRAFT and PLANNED
releases.

A stale expectedVersion returns HTTP 409.

## 5. Change Release Status

PATCH /api/projects/{projectId}/releases/{releaseId}/status

Example:

{
  "status": "PLANNED",
  "expectedVersion": 0
}

Success: HTTP 200

For DRAFT -> PLANNED, the release must have a future
plannedReleaseAt value. It may be supplied in the
request or already stored on the release.

For IN_PROGRESS -> RELEASED, the release must pass
the readiness quality gate.

The expectedVersion must match the current version.

## 6. Link Defect to Release

POST /api/projects/{projectId}/releases/{releaseId}/defects

Request:

{
  "defectId": 312
}

Success: HTTP 201

Rules:

- Only project managers and administrators may link.
- The defect must belong to the release's project.
- Duplicate associations are rejected.
- RELEASED and CANCELLED releases cannot be modified.

## 7. List Linked Defects

GET /api/projects/{projectId}/releases/{releaseId}/defects?page=0&size=10

Success: HTTP 200

Response fields for each association:

- id
- releaseId
- defectId
- linkedById
- linkedByName
- linkedAt

## 8. Unlink Defect

DELETE /api/projects/{projectId}/releases/{releaseId}/defects/{defectId}

Success: HTTP 204

Only the association is removed.

The defect and release records remain intact.

Terminal releases cannot have associations removed.

## 9. Release Readiness Summary

GET /api/projects/{projectId}/releases/{releaseId}/readiness

Success: HTTP 200

Example:

{
  "projectId": 1,
  "releaseId": 1,
  "releaseStatus": "DRAFT",
  "totalLinkedDefects": 1,
  "readyDefects": 0,
  "blockingDefects": 1,
  "qualityGatePassed": false,
  "eligibleForFinalization": false
}

Ready defect statuses:

- VERIFIED
- CLOSED
- REJECTED

Other defect statuses block finalization.

qualityGatePassed is true when no blocking defects
exist.

eligibleForFinalization is true only when:

- The quality gate passes.
- The release is IN_PROGRESS.
- The project is not archived.

This field describes business readiness, not the
requesting user's permission to perform finalization.

A release with zero linked defects passes the
defect quality gate.

## 10. List Release Blocking Defects

GET /api/projects/{projectId}/releases/{releaseId}/readiness/blockers?page=0&size=10

Success: HTTP 200

Example response:

{
  "content": [
    {
      "defectId": 312,
      "title": "Audit history verification defect",
      "status": "IN_PROGRESS",
      "priority": "MEDIUM",
      "assignedToId": 1,
      "assignedToName": "DevTrack Test Developer",
      "linkedAt": "2026-12-03T20:11:55.35962Z"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "number": 0,
  "size": 10
}

assignedToId and assignedToName may be null.

## HTTP Status Codes

200 - Successful retrieval or update
201 - Resource created
204 - Successful deletion
400 - Invalid request or pagination
401 - Authentication missing or invalid
403 - User lacks permission
404 - Project, release, or defect not found
409 - Conflict, stale version, duplicate association,
      invalid lifecycle transition, or failed readiness

## Database Integrity

The PostgreSQL schema is managed with Flyway.

The release module uses:

- Project-scoped release queries
- Unique version labels within projects
- Hibernate optimistic locking
- Transactional release modifications
- Release-defect uniqueness constraints
- Database guards on association mutations
- Database-enforced readiness checks

The release-readiness APIs are read-only.

## Frontend Integration

The React frontend will use:

src/types/release.ts
src/services/releaseService.ts

JWTs will be supplied by the frontend authentication
layer.

Use the backend's actual version field for metadata
updates and lifecycle transitions.

Do not construct expectedVersion values from the
frontend's own counters.

The backend remains the authority for role-based
permissions, release readiness, and lifecycle rules.

