
import type {
    ChangeReleaseStatusRequest,
    CreateReleaseRequest,
    LinkDefectRequest,
    PageResponse,
    ProjectRelease,
    ReleaseBlockingDefect,
    ReleaseDefect,
    ReleaseReadiness,
    UpdateReleaseRequest,
} from '../types/release'

/**
 * DevTrack — Release Management HTTP service.
 */

export class ReleaseApiError extends Error {
    readonly status: number

    constructor(status: number, message: string) {
        super(message)

        this.name = 'ReleaseApiError'
        this.status = status
    }
}

export type AccessTokenProvider =
    () => string | null | Promise<string | null>

export interface ReleaseApiConfig {
    /**
     * Empty string means same-origin requests.
     *
     * Example:
     * http://localhost:8083
     *
     * In the Vite frontend, we can alternatively
     * configure an /api proxy.
     */
    baseUrl?: string

    /**
     * Provided by the authentication module.
     */
    getAccessToken: AccessTokenProvider
}

type HttpMethod =
    | 'GET'
    | 'POST'
    | 'PUT'
    | 'PATCH'
    | 'DELETE'

type QueryParams = Record<string, string | number>

function positiveId(
    id: number,
    name: string,
): number {
    if (!Number.isSafeInteger(id) || id <= 0) {
        throw new Error(`${name} must be a positive integer`)
    }

    return id
}

function projectReleasesPath(
    projectId: number,
): string {
    return (
        `/api/projects/${positiveId(projectId, 'Project ID')}` +
        '/releases'
    )
}

function releasePath(
    projectId: number,
    releaseId: number,
): string {
    return (
        projectReleasesPath(projectId) +
        `/${positiveId(releaseId, 'Release ID')}`
    )
}

function buildQuery(
    params?: QueryParams,
): string {
    if (!params) {
        return ''
    }

    const query = new URLSearchParams()

    for (const [key, value] of Object.entries(params)) {
        query.set(key, String(value))
    }

    return `?${query.toString()}`
}

function readErrorMessage(
    rawBody: string,
    status: number,
): string {
    if (!rawBody) {
        return `Request failed with HTTP ${status}`
    }

    try {
        const payload: unknown = JSON.parse(rawBody)

        if (typeof payload === 'object' && payload !== null) {
            const fields = payload as Record<string, unknown>

            for (const key of ['detail', 'message', 'error', 'title']) {
                if (typeof fields[key] === 'string' && fields[key]) {
                    return fields[key]
                }
            }
        }
    } catch {
        // Non-JSON response.
    }

    return `Request failed with HTTP ${status}`
}

/**
 * Factory for authenticated release API operations.
 */
export function createReleaseApi(
    config: ReleaseApiConfig,
) {
    const baseUrl = (config.baseUrl ?? '').replace(/\/+$/, '')

    async function request<T>(
        method: HttpMethod,
        path: string,
        body?: unknown,
        query?: QueryParams,
    ): Promise<T> {
        const accessToken = await config.getAccessToken()

        if (!accessToken) {
            throw new ReleaseApiError(
                401,
                'Please log in before accessing release management',
            )
        }

        const headers: Record<string, string> = {
            Accept: 'application/json',
            Authorization: `Bearer ${accessToken}`,
        }

        if (body !== undefined) {
            headers['Content-Type'] = 'application/json'
        }

        let response: Response

        try {
            response = await fetch(
                `${baseUrl}${path}${buildQuery(query)}`,
                {
                    method,
                    headers,

                    body:
                        body === undefined
                            ? undefined
                            : JSON.stringify(body),
                },
            )
        } catch {
            throw new ReleaseApiError(
                0,
                'Unable to connect to the DevTrack backend',
            )
        }

        if (!response.ok) {
            const rawBody = await response.text()

            throw new ReleaseApiError(
                response.status,
                readErrorMessage(rawBody, response.status),
            )
        }

        if (response.status === 204) {
            return undefined as T
        }

        return (await response.json()) as T
    }

    return {
        // ==========================================
        // RELEASE CRUD
        // ==========================================

        createRelease(
            projectId: number,
            data: CreateReleaseRequest,
        ): Promise<ProjectRelease> {
            return request<ProjectRelease>(
                'POST',
                projectReleasesPath(projectId),
                data,
            )
        },

        listReleases(
            projectId: number,
            page = 0,
            size = 10,
        ): Promise<PageResponse<ProjectRelease>> {
            return request<PageResponse<ProjectRelease>>(
                'GET',
                projectReleasesPath(projectId),
                undefined,
                { page, size },
            )
        },

        getRelease(
            projectId: number,
            releaseId: number,
        ): Promise<ProjectRelease> {
            return request<ProjectRelease>(
                'GET',
                releasePath(projectId, releaseId),
            )
        },

        updateRelease(
            projectId: number,
            releaseId: number,
            data: UpdateReleaseRequest,
        ): Promise<ProjectRelease> {
            return request<ProjectRelease>(
                'PUT',
                releasePath(projectId, releaseId),
                data,
            )
        },

        changeReleaseStatus(
            projectId: number,
            releaseId: number,
            data: ChangeReleaseStatusRequest,
        ): Promise<ProjectRelease> {
            return request<ProjectRelease>(
                'PATCH',
                `${releasePath(projectId, releaseId)}/status`,
                data,
            )
        },

        // ==========================================
        // DEFECT ASSOCIATIONS
        // ==========================================

        linkDefect(
            projectId: number,
            releaseId: number,
            data: LinkDefectRequest,
        ): Promise<ReleaseDefect> {
            return request<ReleaseDefect>(
                'POST',
                `${releasePath(projectId, releaseId)}/defects`,
                data,
            )
        },

        listLinkedDefects(
            projectId: number,
            releaseId: number,
            page = 0,
            size = 10,
        ): Promise<PageResponse<ReleaseDefect>> {
            return request<PageResponse<ReleaseDefect>>(
                'GET',
                `${releasePath(projectId, releaseId)}/defects`,
                undefined,
                { page, size },
            )
        },

        unlinkDefect(
            projectId: number,
            releaseId: number,
            defectId: number,
        ): Promise<void> {
            return request<void>(
                'DELETE',
                `${releasePath(projectId, releaseId)}/defects/` +
                positiveId(defectId, 'Defect ID'),
            )
        },

        // ==========================================
        // RELEASE READINESS
        // ==========================================

        getReadiness(
            projectId: number,
            releaseId: number,
        ): Promise<ReleaseReadiness> {
            return request<ReleaseReadiness>(
                'GET',
                `${releasePath(projectId, releaseId)}/readiness`,
            )
        },

        getBlockingDefects(
            projectId: number,
            releaseId: number,
            page = 0,
            size = 10,
        ): Promise<PageResponse<ReleaseBlockingDefect>> {
            return request<PageResponse<ReleaseBlockingDefect>>(
                'GET',
                `${releasePath(projectId, releaseId)}/readiness/blockers`,
                undefined,
                { page, size },
            )
        },
    }
}

export type ReleaseApi = ReturnType<typeof createReleaseApi>
