
export interface ProjectResponse {
    id: number
    projectKey: string
    name: string
    description: string | null
    status: string

    createdById: number
    createdByName: string

    startDate: string | null
    targetEndDate: string | null

    createdAt: string
    updatedAt: string
}

export interface ProjectCreateRequest {
    projectKey: string
    name: string
    description: string | null
    startDate: string | null
    targetEndDate: string | null
}

export interface ProjectUpdateRequest {
    name: string
    description: string | null
    startDate: string | null
    targetEndDate: string | null
}

// ==========================================
// PROJECT MEMBERS
// ==========================================

export type ProjectMemberRole =
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'

export interface ProjectMemberResponse {
    membershipId: number
    projectId: number
    projectKey: string

    userId: number
    fullName: string
    email: string

    memberRole: ProjectMemberRole
    active: boolean
    joinedAt: string
}

export interface AddProjectMemberRequest {
    userId: number
    memberRole: ProjectMemberRole
}
