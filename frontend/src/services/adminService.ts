
export type AdminUserRole =
    | 'ADMIN'
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'

export type EditableUserRole =
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'

export interface AdminUser {
    id: number
    fullName: string
    email: string
    role: AdminUserRole
    enabled: boolean
}

export interface UpdateRoleRequest {
    role: EditableUserRole
}

export interface UpdateStatusRequest {
    enabled: boolean
}

// ==========================================
// ERROR HANDLING
// ==========================================

async function getErrorMessage(
    response: Response,
): Promise<string> {
    if (response.status === 401) {
        return 'Your session has expired. Please sign in again.'
    }

    if (response.status === 403) {
        return 'Administrator permission is required, or this operation is protected.'
    }

    if (response.status === 404) {
        return 'The requested user was not found.'
    }

    if (response.status === 409) {
        return 'This change conflicts with existing account or project membership rules. Remove active project memberships before changing an assigned user role.'
    }

    try {
        const data: unknown = await response.json()

        if (data && typeof data === 'object') {
            const error = data as {
                detail?: unknown
                message?: unknown
                title?: unknown
            }

            for (const value of [
                error.detail,
                error.message,
                error.title,
            ]) {
                if (
                    typeof value === 'string' &&
                    value.trim()
                ) {
                    return value
                }
            }
        }
    } catch {
        // No readable JSON error was returned.
    }

    return `Request failed (HTTP ${response.status}).`
}

// ==========================================
// AUTHENTICATED API REQUEST
// ==========================================

async function request<T>(
    token: string | null,
    endpoint: string,
    options: {
        method?: 'GET' | 'PATCH'
        body?: object
        signal?: AbortSignal
    } = {},
): Promise<T> {
    if (!token) {
        throw new Error('Authentication required.')
    }

    const response = await fetch(endpoint, {
        method: options.method ?? 'GET',

        headers: {
            Accept: 'application/json',

            'Content-Type': 'application/json',

            Authorization: `Bearer ${token}`,
        },

        body: options.body
            ? JSON.stringify(options.body)
            : undefined,

        signal: options.signal,
    })

    if (!response.ok) {
        throw new Error(
            await getErrorMessage(response),
        )
    }

    return await response.json() as T
}

// ==========================================
// GET ALL USERS
// ==========================================

export async function getAdminUsers(
    token: string | null,
    signal?: AbortSignal,
): Promise<AdminUser[]> {
    const data = await request<unknown>(
        token,
        '/api/admin/users',
        { signal },
    )

    if (!Array.isArray(data)) {
        throw new Error(
            'Invalid user directory response.',
        )
    }

    return data as AdminUser[]
}

// ==========================================
// CHANGE USER ROLE
// ==========================================

export async function updateAdminUserRole(
    token: string | null,
    userId: number,
    role: EditableUserRole,
): Promise<AdminUser> {
    return request<AdminUser>(
        token,
        `/api/admin/users/${userId}/role`,
        {
            method: 'PATCH',
            body: { role },
        },
    )
}

// ==========================================
// ENABLE / DISABLE USER
// ==========================================

export async function updateAdminUserStatus(
    token: string | null,
    userId: number,
    enabled: boolean,
): Promise<AdminUser> {
    return request<AdminUser>(
        token,
        `/api/admin/users/${userId}/status`,
        {
            method: 'PATCH',
            body: { enabled },
        },
    )
}
