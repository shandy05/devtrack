
import type {
    CreateDefectCommentRequest,
    DefectActivityResponse,
    DefectCommentResponse,
    PaginatedResponse,
    UpdateDefectCommentRequest,
} from '../types/defectDiscussion'

// ==========================================
// API ERROR
// ==========================================

export class DefectDiscussionApiError extends Error {
    readonly status: number

    constructor(status: number, message: string) {
        super(message)
        this.name = 'DefectDiscussionApiError'
        this.status = status
    }
}

// ==========================================
// VALIDATION HELPERS
// ==========================================

function requirePositiveId(
    id: number,
    label: string,
): void {
    if (!Number.isSafeInteger(id) || id <= 0) {
        throw new DefectDiscussionApiError(
            400,
            `Invalid ${label}.`,
        )
    }
}

function requireVersion(version: number): void {
    if (
        !Number.isSafeInteger(version) ||
        version < 0
    ) {
        throw new DefectDiscussionApiError(
            400,
            'Invalid comment version. Refresh and retry.',
        )
    }
}

function requireCommentBody(body: string): string {
    const normalized = body.trim()

    if (
        normalized.length === 0 ||
        normalized.length > 5000
    ) {
        throw new DefectDiscussionApiError(
            400,
            'Comment must contain 1 to 5000 characters.',
        )
    }

    return normalized
}

// ==========================================
// SHARED HTTP REQUEST
// ==========================================

async function request(
    token: string | null,
    path: string,
    options: {
        method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
        body?: unknown
        signal?: AbortSignal
    } = {},
): Promise<unknown> {
    if (!token) {
        throw new DefectDiscussionApiError(
            401,
            'Please sign in to access defect activity and comments.',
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

        throw new DefectDiscussionApiError(
            0,
            'Cannot connect to DevTrack. Check that the backend is running on port 8083.',
        )
    }

    if (!response.ok) {
        const messages: Record<number, string> = {
            400:
                'Invalid comment, ID, or pagination parameters.',
            401:
                'Your session has expired. Please sign in again.',
            403:
                'You do not have permission to perform this action. Only the original comment author can edit or delete a comment.',
            404:
                'Project, defect, or comment was not found or is unavailable.',
            409:
                'This comment has changed or the project is archived. Refresh before retrying.',
        }

        throw new DefectDiscussionApiError(
            response.status,
            messages[response.status] ??
            `Request failed (HTTP ${response.status}).`,
        )
    }

    // DELETE returns HTTP 204 with no JSON body.
    if (response.status === 204) {
        return null
    }

    try {
        return await response.json()
    } catch {
        throw new DefectDiscussionApiError(
            500,
            'The server returned an invalid JSON response.',
        )
    }
}

function asPage<T>(
    data: unknown,
): PaginatedResponse<T> {
    if (
        typeof data !== 'object' ||
        data === null ||
        Array.isArray(data) ||
        !('content' in data) ||
        !Array.isArray(data.content) ||
        !('totalPages' in data) ||
        typeof data.totalPages !== 'number' ||
        !('totalElements' in data) ||
        typeof data.totalElements !== 'number'
    ) {
        throw new DefectDiscussionApiError(
            500,
            'Unexpected paginated API response.',
        )
    }

    return data as PaginatedResponse<T>
}

// ==========================================
// ACTIVITY HISTORY
// ==========================================

export async function getDefectActivities(
    token: string | null,
    projectId: number,
    defectId: number,
    page = 0,
    size = 10,
    signal?: AbortSignal,
): Promise<PaginatedResponse<DefectActivityResponse>> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')

    if (
        !Number.isSafeInteger(page) ||
        page < 0 ||
        !Number.isSafeInteger(size) ||
        size < 1 ||
        size > 100
    ) {
        throw new DefectDiscussionApiError(
            400,
            'Invalid pagination parameters.',
        )
    }

    const params = new URLSearchParams({
        page: String(page),
        size: String(size),
    })

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/activities?${params}`,
        { signal },
    )

    return asPage<DefectActivityResponse>(data)
}

// ==========================================
// GET COMMENTS
// ==========================================

export async function getDefectComments(
    token: string | null,
    projectId: number,
    defectId: number,
    page = 0,
    size = 10,
    signal?: AbortSignal,
): Promise<PaginatedResponse<DefectCommentResponse>> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')

    if (
        !Number.isSafeInteger(page) ||
        page < 0 ||
        !Number.isSafeInteger(size) ||
        size < 1 ||
        size > 100
    ) {
        throw new DefectDiscussionApiError(
            400,
            'Invalid pagination parameters.',
        )
    }

    const params = new URLSearchParams({
        page: String(page),
        size: String(size),
    })

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/comments?${params}`,
        { signal },
    )

    return asPage<DefectCommentResponse>(data)
}

// ==========================================
// CREATE COMMENT
// ==========================================

export async function createDefectComment(
    token: string | null,
    projectId: number,
    defectId: number,
    payload: CreateDefectCommentRequest,
): Promise<DefectCommentResponse> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/comments`,
        {
            method: 'POST',
            body: {
                body: requireCommentBody(payload.body),
            },
        },
    )

    return data as DefectCommentResponse
}

// ==========================================
// UPDATE COMMENT
// ==========================================

export async function updateDefectComment(
    token: string | null,
    projectId: number,
    defectId: number,
    commentId: number,
    payload: UpdateDefectCommentRequest,
): Promise<DefectCommentResponse> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')
    requirePositiveId(commentId, 'comment ID')
    requireVersion(payload.expectedVersion)

    const data = await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/comments/${commentId}`,
        {
            method: 'PUT',
            body: {
                body: requireCommentBody(payload.body),
                expectedVersion: payload.expectedVersion,
            },
        },
    )

    return data as DefectCommentResponse
}

// ==========================================
// DELETE COMMENT
// ==========================================

export async function deleteDefectComment(
    token: string | null,
    projectId: number,
    defectId: number,
    commentId: number,
    expectedVersion: number,
): Promise<void> {
    requirePositiveId(projectId, 'project ID')
    requirePositiveId(defectId, 'defect ID')
    requirePositiveId(commentId, 'comment ID')
    requireVersion(expectedVersion)

    const params = new URLSearchParams({
        expectedVersion: String(expectedVersion),
    })

    await request(
        token,
        `/api/projects/${projectId}/defects/${defectId}/comments/${commentId}?${params}`,
        {
            method: 'DELETE',
        },
    )
}
