
/**
 * DevTrack — Release Management API types.
 *
 * Matches the existing Spring Boot release DTOs.
 */

export type ReleaseStatus =
    | 'DRAFT'
    | 'PLANNED'
    | 'IN_PROGRESS'
    | 'RELEASED'
    | 'CANCELLED'

export type DefectStatus =
    | 'NEW'
    | 'TRIAGED'
    | 'ASSIGNED'
    | 'IN_PROGRESS'
    | 'RESOLVED'
    | 'VERIFIED'
    | 'CLOSED'
    | 'REJECTED'
    | 'REOPENED'

/**
 * Preserve backend priority values.
 *
 * The enum can be narrowed when the frontend
 * defect module is implemented.
 */
export type DefectPriority = string

export interface PageResponse<T> {
    content: T[]
    totalElements: number
    totalPages: number
    number: number
    size: number
    numberOfElements: number
    first: boolean
    last: boolean
    empty: boolean
}

/**
 * Full release response.
 */
export interface ProjectRelease {
    id: number
    projectId: number

    name: string
    versionLabel: string
    description: string | null

    status: ReleaseStatus

    plannedReleaseAt: string | null
    releasedAt: string | null

    createdById: number
    createdByName: string

    createdAt: string
    updatedAt: string

    version: number
}

/**
 * POST /api/projects/{projectId}/releases
 */
export interface CreateReleaseRequest {
    name: string
    versionLabel: string

    description?: string | null
    plannedReleaseAt?: string | null
}

/**
 * PUT /api/projects/{projectId}/releases/{releaseId}
 */
export interface UpdateReleaseRequest {
    name: string
    versionLabel: string

    description?: string | null
    plannedReleaseAt?: string | null

    expectedVersion: number
}

/**
 * PATCH /api/projects/{projectId}/releases/{releaseId}/status
 */
export interface ChangeReleaseStatusRequest {
    status: ReleaseStatus
    expectedVersion: number
    plannedReleaseAt?: string | null
}

/**
 * POST /api/projects/{projectId}/releases/{releaseId}/defects
 */
export interface LinkDefectRequest {
    defectId: number
}

/**
 * Release-defect association.
 */
export interface ReleaseDefect {
    id: number
    releaseId: number
    defectId: number

    linkedById: number
    linkedByName: string

    linkedAt: string
}

/**
 * GET /api/projects/{projectId}/releases/{releaseId}/readiness
 */
export interface ReleaseReadiness {
    projectId: number
    releaseId: number

    releaseStatus: ReleaseStatus

    totalLinkedDefects: number
    readyDefects: number
    blockingDefects: number

    qualityGatePassed: boolean
    eligibleForFinalization: boolean
}

/**
 * GET /api/projects/{projectId}/releases/{releaseId}/readiness/blockers
 */
export interface ReleaseBlockingDefect {
    defectId: number

    title: string
    status: DefectStatus
    priority: DefectPriority

    assignedToId: number | null
    assignedToName: string | null

    linkedAt: string
}

