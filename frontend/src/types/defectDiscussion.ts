
import type { DefectStatus } from './defect'

export interface PaginatedResponse<T> {
    content: T[]
    number: number
    size: number
    totalElements: number
    totalPages: number
    first: boolean
    last: boolean
}

// ==========================================
// DEFECT ACTIVITY HISTORY
// ==========================================

export interface DefectActivityResponse {
    id: number
    defectId: number

    actorId: number
    actorName: string

    eventType: string

    oldStatus: DefectStatus | null
    newStatus: DefectStatus | null

    oldAssigneeId: number | null
    oldAssigneeName: string | null

    newAssigneeId: number | null
    newAssigneeName: string | null

    occurredAt: string
}

// ==========================================
// DEFECT COMMENTS
// ==========================================

export interface DefectCommentResponse {
    id: number
    defectId: number

    authorId: number
    authorName: string

    body: string

    createdAt: string
    updatedAt: string

    editedAt: string | null
    deletedAt: string | null

    version: number
}

export interface CreateDefectCommentRequest {
    body: string
}

export interface UpdateDefectCommentRequest {
    body: string
    expectedVersion: number
}
