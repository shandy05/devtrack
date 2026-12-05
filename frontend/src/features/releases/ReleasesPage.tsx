
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import {
    Link,
    useParams,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import { createReleaseApi } from '../../services/releaseService'

import type {
    PageResponse,
    ProjectRelease,
} from '../../types/release'

const PAGE_SIZE = 2

// ==========================================
// HELPERS
// ==========================================

function formatDate(
    value: string | null,
): string {
    if (!value) {
        return 'Not scheduled'
    }

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? 'Unknown date'
        : date.toLocaleString()
}

function errorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load releases'
}

// ==========================================
// RELEASE LIST PAGE
// ==========================================

export default function ReleasesPage() {
    const { projectId: rawProjectId } =
        useParams<'projectId'>()

    const projectId = Number(rawProjectId)

    const validProjectId =
        Number.isSafeInteger(projectId) &&
        projectId > 0

    const { token, user } = useAuth()

    const canManage =
        user?.role === 'ADMIN' ||
        user?.role === 'PROJECT_MANAGER'

    const api = useMemo(
        () =>
            createReleaseApi({
                getAccessToken: () => token,
            }),
        [token],
    )

    const [page, setPage] = useState(0)

    const [loadResult, setLoadResult] = useState<{
        requestKey: string
        data: PageResponse<ProjectRelease> | null
        error: string | null
    } | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const requestKey = JSON.stringify([
        projectId,
        token,
        page,
        refreshKey,
    ])

    // Use only results from the currently selected request.
    const currentResult =
        validProjectId &&
        loadResult?.requestKey === requestKey
            ? loadResult
            : null

    const data = currentResult?.data ?? null
    const error = currentResult?.error ?? null
    const loading = validProjectId && currentResult === null

    // ==========================================
    // LOAD RELEASES
    // ==========================================
    useEffect(() => {
        if (!validProjectId) return

        let cancelled = false

        void api
            .listReleases(
                projectId,
                page,
                PAGE_SIZE,
            )
            .then(result => {
                if (cancelled) return

                setLoadResult({
                    requestKey,
                    data: result,
                    error: null,
                })
            })
            .catch((caught: unknown) => {
                if (cancelled) return

                setLoadResult({
                    requestKey,
                    data: null,
                    error: errorMessage(caught),
                })
            })

        return () => {
            cancelled = true
        }
    }, [
        api,
        projectId,
        page,
        validProjectId,
        refreshKey,
        requestKey,
    ])

    // ==========================================
    // INVALID PROJECT ID
    // ==========================================

    if (!validProjectId) {
        return (
            <main className="releases-page">
                <div className="releases-container">
                    <h1>Invalid project ID</h1>

                    <Link to="/dashboard">
                        Return to dashboard
                    </Link>
                </div>
            </main>
        )
    }

    const releases = data?.content ?? []

    const totalPages = data?.totalPages ?? 0

    return (
        <main className="releases-page">
            <div className="releases-container">

                {/* BREADCRUMBS */}

                <nav className="releases-breadcrumbs">
                    <Link to="/dashboard">
                        Dashboard
                    </Link>

                    <span>/</span>

                    <span>Project #{projectId}</span>

                    <span>/</span>

                    <strong>Releases</strong>
                </nav>

                {/* PAGE HEADING */}

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE MANAGEMENT
                        </p>

                        <h1>Project Releases</h1>

                        <p>
                            Manage release versions, metadata,
                            lifecycle, and defect readiness.
                        </p>
                    </div>

                    <div className="release-header-actions">
                        <button
                            type="button"
                            className="release-secondary-button"
                            disabled={loading}
                            onClick={() =>
                                setRefreshKey((value) => value + 1)
                            }
                        >
                            Refresh
                        </button>

                        {canManage && (
                            <Link
                                className="release-primary-link"
                                to={
                                    `/projects/${projectId}` +
                                    '/releases/create'
                                }
                            >
                                + Create Release
                            </Link>
                        )}
                    </div>
                </div>

                {/* USER DETAILS */}

                <div className="releases-info">
                    <span>
                        Project #{projectId}
                    </span>

                    <span>
                        Signed in as {user?.fullName ?? 'User'}
                    </span>
                </div>

                {/* ERROR */}

                {error && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        {error}
                    </div>
                )}

                {/* LOADING */}

                {loading && (
                    <div className="releases-state">
                        Loading project releases...
                    </div>
                )}

                {/* RELEASE TABLE */}

                {!loading && !error && data && (
                    <section className="releases-panel">

                        <div className="releases-panel-header">
                            <div>
                                <h2>Release Versions</h2>

                                <p>
                                    {data.totalElements} total releases
                                </p>
                            </div>
                        </div>

                        {releases.length === 0 ? (
                            <div className="releases-state">
                                No releases found on this page.
                            </div>
                        ) : (
                            <div className="releases-table-wrap">
                                <table className="releases-table">
                                    <thead>
                                        <tr>
                                            <th>Release</th>
                                            <th>Version</th>
                                            <th>Status</th>
                                            <th>Planned Date</th>
                                            <th>Actions</th>
                                        </tr>
                                    </thead>

                                    <tbody>
                                        {releases.map((release) => {
                                            const editable =
                                                canManage &&
                                                (
                                                    release.status === 'DRAFT' ||
                                                    release.status === 'PLANNED'
                                                )

                                            const lifecycleManageable =
                                                canManage &&
                                                release.status !== 'RELEASED' &&
                                                release.status !== 'CANCELLED'

                                            return (
                                                <tr key={release.id}>

                                                    {/* RELEASE NAME */}

                                                    <td>
                                                        <strong>
                                                            {release.name}
                                                        </strong>

                                                        <small>
                                                            Release #{release.id}
                                                        </small>
                                                    </td>

                                                    {/* VERSION */}

                                                    <td>
                                                        <span className="releases-version">
                                                            {release.versionLabel}
                                                        </span>
                                                    </td>

                                                    {/* STATUS */}

                                                    <td>
                                                        <span
                                                            className={
                                                                'releases-status ' +
                                                                `releases-status-${release.status.toLowerCase()}`
                                                            }
                                                        >
                                                            {release.status.replaceAll(
                                                                '_',
                                                                ' ',
                                                            )}
                                                        </span>
                                                    </td>

                                                    {/* PLANNED DATE */}

                                                    <td>
                                                        {formatDate(
                                                            release.plannedReleaseAt,
                                                        )}
                                                    </td>

                                                    {/* ACTIONS */}

                                                    <td>
                                                        <div className="release-table-actions">

                                                            <Link
                                                                className="releases-link"
                                                                to={
                                                                    `/projects/${projectId}` +
                                                                    `/releases/${release.id}`
                                                                }
                                                            >
                                                                Details
                                                            </Link>

                                                            <Link
                                                                className="releases-link"
                                                                to={
                                                                    `/projects/${projectId}` +
                                                                    `/releases/${release.id}/defects`
                                                                }
                                                            >
                                                                Defects
                                                            </Link>

                                                            {/* EDIT METADATA - NEW */}

                                                            {editable && (
                                                                <Link
                                                                    className="releases-link"
                                                                    to={
                                                                        `/projects/${projectId}` +
                                                                        `/releases/${release.id}/edit`
                                                                    }
                                                                >
                                                                    Edit
                                                                </Link>
                                                            )}

                                                            {/* LIFECYCLE */}

                                                            {lifecycleManageable && (
                                                                <Link
                                                                    className="releases-link"
                                                                    to={
                                                                        `/projects/${projectId}` +
                                                                        `/releases/${release.id}/lifecycle`
                                                                    }
                                                                >
                                                                    Manage
                                                                </Link>
                                                            )}
                                                        </div>
                                                    </td>
                                                </tr>
                                            )
                                        })}
                                    </tbody>
                                </table>
                            </div>
                        )}

                        {/* PAGINATION */}

                        <div className="releases-pagination">
                            <span>
                                Page {page + 1} of{' '}
                                {Math.max(totalPages, 1)}
                            </span>

                            <div className="releases-pagination-actions">
                                <button
                                    type="button"
                                    disabled={page === 0}
                                    onClick={() =>
                                        setPage((current) =>
                                            Math.max(current - 1, 0),
                                        )
                                    }
                                >
                                    Previous
                                </button>

                                <button
                                    type="button"
                                    disabled={
                                        data.last ||
                                        totalPages === 0
                                    }
                                    onClick={() =>
                                        setPage((current) =>
                                            current + 1,
                                        )
                                    }
                                >
                                    Next
                                </button>
                            </div>
                        </div>
                    </section>
                )}

                <p className="releases-footer">
                    DevTrack Release Management
                </p>
            </div>
        </main>
    )
}
