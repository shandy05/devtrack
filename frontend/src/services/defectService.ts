
import type {
    AssignDefectRequest,
    DefectCreateRequest,
    DefectListFilters,
    DefectPageResponse,
    DefectResponse,
    UpdateDefectStatusRequest,
} from '../types/defect'

// ==========================================
// API ERROR
// ==========================================

export class DefectApiError extends Error {
    readonly status: number

    constructor(status: number, message: string) {
        super(message)

        this.name = 'DefectApiError'
        this.status = status
    }
}

// ==========================================
// VALIDATION
// ==========================================

function requirePositiveId(
    id: number,
    label: string,
): void {
    if (!Number.isSafeInteger(id) || id <= 0) {
        throw new DefectApiError(
            400,
            `Invalid ${label}.`,
        )
    }
}

function requireVersion(
    version: number,
): void {
    if (
        !Number.isSafeInteger(version) ||
        version < 0
    ) {
        throw new DefectApiError(
            400,
            'Invalid defect version. Refresh the defect list.',
        )
    }
}

// ==========================================
// HTTP ERROR HANDLING
// ==========================================

async function handleError(
    response: Response,
): Promise<never> {
    const messages: Record<number, string> = {
        400:
            'Invalid defect information, developer, or request parameters.',
        401:
            'Your session has expired. Please sign in again.',
        403:
            'You do not have permission to perform this defect action.',
        404:
            'Project, defect, or requested resource was not found.',
        409:
            'The defect has changed, the transition is not allowed, or the project is archived. Refresh and try again.',
        422:
            'The server could not process the defect request.',
    }

    throw new DefectApiError(
        response.status,
        messages[response.status] ??
        `Defect request failed (HTTP ${response.status}).`,
    )
}

// ==========================================
// SHARED HTTP REQUEST
// ==========================================

async function request(
    token: string | null,
    path: string,
    options: {
        method?: 'GET' | 'POST' | 'PUT' | 'PATCH'
        body?: unknown
        signal?: AbortSignal
    } = {},
): Promise<unknown> {
    if (!token) {
        throw new DefectApiError(
            401,
            'Please sign in to access defects.',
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

        throw new DefectApiError(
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
        throw new DefectApiError(
            500,
            'The server returned an invalid JSON response.',
        )
    }
}

// ==========================================
// VALIDATE DEFECT RESPONSE
// ==========================================

function asDefectResponse(
    data: unknown,
): DefectResponse {
    if (
        typeof data !== 'object' ||
        data === null ||
        Array.isArray(data) ||
        !('id' in data) ||
        typeof data.id !== 'number' ||
        !('version' in data) ||
        typeof data.version !== 'number'
    ) {
        throw new DefectApiError(
            500,
            'The server returned an invalid defect response.',
        )
    }

    return data as DefectResponse
}

// ==========================================
// GET PROJECT DEFECTS
// GET /api/projects/{projectId}/defects
// ==========================================

export async function getProjectDefects(
    token: string | null,
    projectId: number,
    filters: DefectListFilters = {},
    signal?: AbortSignal,
): Promise<DefectPageResponse> {
    requirePositiveId(projectId, 'project ID')

    const page = filters.page ?? 0
    const size = filters.size ?? 10

    if (
        !Number.isSafeInteger(page) ||
        page < 0 ||
        !Number.isSafeInteger(size) ||
        size < 1 ||
        size > 100
    ) {
        throw new DefectApiError(
            400,
            'Invalid pagination settings.',
        )
    }

    const params = new URLSearchParams()

    params.set('page', String(page))
    params.set('size', String(size))

    if (filters.status) {
        params.set('status', filters.status)
    }

    if (filters.priority) {
        params.set('priority', filters.priority)
    }

    if (filters.severity) {
        params.set('severity', filters.severity)
    }

    const data = await request(
        token,
        `/api/projects/${projectId}/defects?${params.toString()}`,
        { signal },
    )

    if (
        typeof data !== 'object' ||
        data === null ||
        !('content' in data) ||
        !Array.isArray(data.content) ||
        !('totalPages' in data) ||
        typeof data.totalPages !== 'number' ||
        !('totalElements' in data) ||
        typeof data.totalElements !== 'number'
    ) {
        throw new DefectApiError(
            500,
            'The server returned an invalid defect list.',
        )
    }

    return data as DefectPageResponse
}

// ==========================================
// CREATE DEFECT
// POST /api/projects/{projectId}/defects
// ==========================================

export async function createDefect(
    token: string | null,
    projectId: number,
    payload: DefectCreateRequest,
): Promise<DefectResponse> {
    requirePositiveId(projectId, 'project ID')

    const data = await request(
        token,
        `/api/projects/${projectId}/defects`,
        {
            method: 'POST',
            body: payload,
        },
    )

    return asDefectResponse(data)
}

// ==========================================
// ASSIGN OR REASSIGN DEFECT
// PUT /api/projects/{projectId}/defects/{defectId}/assignee
// ==========================================

export async function assignDefect(
    token: string | null,
    projectId: number,
    defectId: number,
    payload: AssignDefectRequest,
): Promise<DefectResponse> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')
    requirePositiveId(payload.assigneeId, 'developer ID')
    requireVersion(payload.expectedVersion)

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/assignee`,
        {
            method: 'PUT',
            body: payload,
        },
    )

    return asDefectResponse(data)
}

// ==========================================
// UPDATE DEFECT STATUS
// PATCH /api/projects/{projectId}/defects/{defectId}/status
// ==========================================

export async function updateDefectStatus(
    token: string | null,
    projectId: number,
    defectId: number,
    payload: UpdateDefectStatusRequest,
): Promise<DefectResponse> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')
    requireVersion(payload.expectedVersion)

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/status`,
        {
            method: 'PATCH',
            body: payload,
        },
    )

    return asDefectResponse(data)
}
