
export interface DashboardProjectSummary {
    id: number
    projectKey: string
    name: string
    status: string

    totalDefects: number
    openDefects: number
    totalReleases: number
}

export interface DashboardStatsResponse {
    totalProjects: number
    totalDefects: number
    openDefects: number
    totalReleases: number
    assignedToMe: number

    defectsByStatus: Record<string, number>
    projects: DashboardProjectSummary[]
}

export class DashboardApiError extends Error {
    readonly status: number

    constructor(status: number, message: string) {
        super(message)
        this.name = 'DashboardApiError'
        this.status = status
    }
}

// ==========================================
// GET DASHBOARD STATISTICS
// ==========================================

export async function getDashboardStats(
    token: string | null,
    signal?: AbortSignal,
): Promise<DashboardStatsResponse> {
    if (!token) {
        throw new DashboardApiError(
            401,
            'Please sign in to view your dashboard.',
        )
    }

    let response: Response

    try {
        response = await fetch('/api/dashboard/stats', {
            method: 'GET',
            headers: {
                Accept: 'application/json',
                Authorization: `Bearer ${token}`,
            },
            signal,
            cache: 'no-store',
        })
    } catch (caught) {
        if (
            caught instanceof Error &&
            caught.name === 'AbortError'
        ) {
            throw caught
        }

        throw new DashboardApiError(
            0,
            'Cannot connect to DevTrack. Check that the backend is running on port 8083.',
        )
    }

    if (!response.ok) {
        const messages: Record<number, string> = {
            401:
                'Your session has expired. Please sign in again.',
            403:
                'You do not have permission to view dashboard statistics.',
            404:
                'Dashboard statistics endpoint is unavailable. Check the backend deployment.',
            500:
                'The server could not calculate dashboard statistics.',
        }

        throw new DashboardApiError(
            response.status,
            messages[response.status] ??
            `Dashboard request failed (HTTP ${response.status}).`,
        )
    }

    let payload: unknown

    try {
        payload = await response.json()
    } catch {
        throw new DashboardApiError(
            500,
            'Invalid dashboard response from the server.',
        )
    }

    if (
        typeof payload !== 'object' ||
        payload === null ||
        Array.isArray(payload)
    ) {
        throw new DashboardApiError(
            500,
            'Unexpected dashboard data.',
        )
    }

    const data = payload as Partial<DashboardStatsResponse>

    if (
        typeof data.totalProjects !== 'number' ||
        typeof data.totalDefects !== 'number' ||
        typeof data.openDefects !== 'number' ||
        typeof data.totalReleases !== 'number' ||
        typeof data.assignedToMe !== 'number' ||
        typeof data.defectsByStatus !== 'object' ||
        data.defectsByStatus === null ||
        Array.isArray(data.defectsByStatus) ||
        !Array.isArray(data.projects)
    ) {
        throw new DashboardApiError(
            500,
            'The server returned incomplete dashboard statistics.',
        )
    }

    return data as DashboardStatsResponse
}
