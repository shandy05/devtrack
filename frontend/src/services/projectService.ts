
import type {
    ProjectCreateRequest,
    ProjectResponse,
    ProjectUpdateRequest,
} from '../types/project'

// ==========================================
// API ERROR
// ==========================================

export class ProjectApiError extends Error {
    readonly status: number

    constructor(
        status: number,
        message: string,
    ) {
        super(message)
        this.name = 'ProjectApiError'
        this.status = status
    }
}

// ==========================================
// HTTP ERROR HANDLING
// ==========================================

async function handleError(
    response: Response,
): Promise<never> {
    switch (response.status) {
        case 400:
            throw new ProjectApiError(
                400,
                'Invalid project information. Check the name, description, and dates.',
            )

        case 401:
            throw new ProjectApiError(
                401,
                'Your session has expired. Please sign in again.',
            )

        case 403:
            throw new ProjectApiError(
                403,
                'You do not have permission to perform this project action.',
            )

        case 404:
            throw new ProjectApiError(
                404,
                'Project not found or access is unavailable.',
            )

        case 409:
            throw new ProjectApiError(
                409,
                'The project request conflicts with existing data.',
            )

        default:
            throw new ProjectApiError(
                response.status,
                `Project request failed (HTTP ${response.status}).`,
            )
    }
}

// ==========================================
// SHARED HTTP CLIENT
// ==========================================

async function request(
    path: string,
    token: string | null,
    options: {
        method?: string
        body?: unknown
        signal?: AbortSignal
    } = {},
): Promise<unknown> {
    if (!token) {
        throw new ProjectApiError(
            401,
            'Please sign in to access projects.',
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
                        'Content-Type':
                            'application/json',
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
            'Cannot connect to DevTrack. Check that Spring Boot is running on port 8083.',
        )
    }

    if (!response.ok) {
        return handleError(response)
    }

    try {
        return await response.json()
    } catch {
        throw new ProjectApiError(
            500,
            'The server returned an invalid JSON response.',
        )
    }
}

// ==========================================
// VALIDATE PROJECT API RESPONSE
// ==========================================

function asProjectResponse(
    data: unknown,
): ProjectResponse {
    if (
        typeof data !== 'object' ||
        data === null ||
        Array.isArray(data) ||
        !('id' in data) ||
        typeof data.id !== 'number'
    ) {
        throw new ProjectApiError(
            500,
            'The server returned an invalid project response.',
        )
    }

    return data as ProjectResponse
}

// ==========================================
// LIST PROJECTS
// GET /api/projects
// ==========================================

export async function getProjects(
    token: string | null,
    signal?: AbortSignal,
): Promise<ProjectResponse[]> {
    const data = await request(
        '/api/projects',
        token,
        { signal },
    )

    if (!Array.isArray(data)) {
        throw new ProjectApiError(
            500,
            'Unexpected projects response.',
        )
    }

    return data as ProjectResponse[]
}

// ==========================================
// GET PROJECT
// GET /api/projects/{projectId}
// ==========================================

export async function getProject(
    token: string | null,
    projectId: number,
    signal?: AbortSignal,
): Promise<ProjectResponse> {
    if (
        !Number.isSafeInteger(projectId) ||
        projectId <= 0
    ) {
        throw new ProjectApiError(
            400,
            'Invalid project ID.',
        )
    }

    const data = await request(
        `/api/projects/${projectId}`,
        token,
        { signal },
    )

    return asProjectResponse(data)
}

// ==========================================
// CREATE PROJECT
// POST /api/projects
// ==========================================

export async function createProject(
    token: string | null,
    payload: ProjectCreateRequest,
): Promise<ProjectResponse> {
    const data = await request(
        '/api/projects',
        token,
        {
            method: 'POST',
            body: payload,
        },
    )

    return asProjectResponse(data)
}

// ==========================================
// UPDATE PROJECT — NEW
// PUT /api/projects/{projectId}
// ==========================================

export async function updateProject(
    token: string | null,
    projectId: number,
    payload: ProjectUpdateRequest,
): Promise<ProjectResponse> {
    if (
        !Number.isSafeInteger(projectId) ||
        projectId <= 0
    ) {
        throw new ProjectApiError(
            400,
            'Invalid project ID.',
        )
    }

    const data = await request(
        `/api/projects/${projectId}`,
        token,
        {
            method: 'PUT',
            body: payload,
        },
    )

    return asProjectResponse(data)
}
