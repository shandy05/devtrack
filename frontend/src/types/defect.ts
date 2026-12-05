
export const DEFECT_STATUSES = [
    'NEW',
    'TRIAGED',
    'ASSIGNED',
    'IN_PROGRESS',
    'RESOLVED',
    'VERIFIED',
    'CLOSED',
    'REOPENED',
    'REJECTED',
] as const

export type DefectStatus =
    (typeof DEFECT_STATUSES)[number]

export const DEFECT_PRIORITIES = [
    'LOW',
    'MEDIUM',
    'HIGH',
    'URGENT',
] as const

export type DefectPriority =
    (typeof DEFECT_PRIORITIES)[number]

export const DEFECT_SEVERITIES = [
    'TRIVIAL',
    'MINOR',
    'MAJOR',
    'CRITICAL',
    'BLOCKER',
] as const

export type DefectSeverity =
    (typeof DEFECT_SEVERITIES)[number]

// ==========================================
// CREATE DEFECT REQUEST
// ==========================================

export interface DefectCreateRequest {
    title: string
    description: string

    reproductionSteps: string | null
    expectedResult: string | null
    actualResult: string | null
    environment: string | null

    priority: DefectPriority
    severity: DefectSeverity
    dueDate: string | null
}

// ==========================================
// DEFECT RESPONSE
// ==========================================

export interface DefectResponse {
    id: number
    projectId: number
    projectKey: string

    title: string
    description: string

    reproductionSteps: string | null
    expectedResult: string | null
    actualResult: string | null
    environment: string | null

    status: DefectStatus
    priority: DefectPriority
    severity: DefectSeverity

    reportedById: number
    reportedByName: string

    assignedToId: number | null
    assignedToName: string | null

    dueDate: string | null
    createdAt: string
    updatedAt: string
    resolvedAt: string | null
    closedAt: string | null

    version: number
}

// ==========================================
// PAGINATED DEFECT RESPONSE
// ==========================================

export interface DefectPageResponse {
    content: DefectResponse[]
    number: number
    size: number

    totalElements: number
    totalPages: number

    first: boolean
    last: boolean
}

// ==========================================
// LIST FILTERS
// ==========================================

export interface DefectListFilters {
    status?: DefectStatus
    priority?: DefectPriority
    severity?: DefectSeverity

    page?: number
    size?: number
}

// ==========================================
// ASSIGNMENT & STATUS REQUESTS
// FOR THE NEXT IMPLEMENTATION STAGE
// ==========================================

export interface AssignDefectRequest {
    assigneeId: number
    expectedVersion: number
}

export interface UpdateDefectStatusRequest {
    status: DefectStatus
    expectedVersion: number
}
