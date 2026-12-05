
import { ProjectApiError } from './projectService'

import type {
    AddProjectMemberRequest,
    ProjectMemberResponse,
} from '../types/project'

type MemberRequestOptions = {
    method?: 'GET' | 'POST' | 'DELETE'
    body?: AddProjectMemberRequest
    signal?: AbortSignal
}

function requireId(
    value: number,
    name: string,
): void {
    if (!Number.isSafeInteger(value) || value <= 0) {
        throw new ProjectApiError(
            400,
            `Invalid ${name}.`,
        )
    }
}

async function memberRequest(
    token: string | null,
    path: string,
    options: MemberRequestOptions = {},
): Promise<Response> {
    if (!token) {
        throw new ProjectApiError(
            401,
            'Please sign in to manage project members.',
        )
    }

    let response: Response

    try {
        response = await fetch(path, {
            method: options.method ?? 'GET',
            headers: {
                Accept: 'application/json',
                Authorization: `Bearer ${token}`,
                ...(options.body === undefined
                    ? {}
                    : {
                        'Content-Type': 'application/json',
                    }),
            },
            body:
                options.body === undefined
                    ? undefined
                    : JSON.stringify(options.body),
            signal: options.signal,
        })
    } catch (caught) {
        if (
            caught instanceof Error &&
            caught.name === 'AbortError'
        ) {
            throw caught
        }

        throw new ProjectApiError(
            0,
            'Cannot reach DevTrack. Confirm the backend is running on port 8083.',
        )
    }

    if (!response.ok) {
        const messages: Record<number, string> = {
            400:
                'Invalid member ID or role. The role must match the user account.',
            401:
                'Your session has expired. Please sign in again.',
            403:
                'You do not have permission to manage this project’s members.',
            404:
                'Project, user, or membership was not found or is unavailable.',
            409:
                'The member may already be active, be protected from removal, or the project may be archived.',
        }

        throw new ProjectApiError(
            response.status,
            messages[response.status] ??
            `Project member request failed (HTTP ${response.status}).`,
        )
    }

    return response
}

async function responseJson(
    response: Response,
): Promise<unknown> {
    try {
        return await response.json()
    } catch {
        throw new ProjectApiError(
            500,
            'The server returned an invalid member response.',
        )
    }
}

// ==========================================
// GET PROJECT MEMBERS
// ==========================================

export async function getProjectMembers(
    token: string | null,
    projectId: number,
    signal?: AbortSignal,
): Promise<ProjectMemberResponse[]> {
    requireId(projectId, 'project ID')

    const response = await memberRequest(
        token,
        `/api/projects/${projectId}/members`,
        { signal },
    )

    const data = await responseJson(response)

    if (!Array.isArray(data)) {
        throw new ProjectApiError(
            500,
            'Unexpected project members response.',
        )
    }

    return data as ProjectMemberResponse[]
}

// ==========================================
// ADD OR REACTIVATE MEMBER
// ==========================================

export async function addProjectMember(
    token: string | null,
    projectId: number,
    payload: AddProjectMemberRequest,
): Promise<ProjectMemberResponse> {
    requireId(projectId, 'project ID')
    requireId(payload.userId, 'user ID')

    const response = await memberRequest(
        token,
        `/api/projects/${projectId}/members`,
        {
            method: 'POST',
            body: payload,
        },
    )

    return (
        await responseJson(response)
    ) as ProjectMemberResponse
}

// ==========================================
// REMOVE PROJECT MEMBER
// ==========================================

export async function removeProjectMember(
    token: string | null,
    projectId: number,
    membershipId: number,
): Promise<void> {
    requireId(projectId, 'project ID')
    requireId(membershipId, 'membership ID')

    // Backend returns 204 No Content.
    // Do not try to parse JSON.

    await memberRequest(
        token,
        `/api/projects/${projectId}/members/${membershipId}`,
        {
            method: 'DELETE',
        },
    )
}
