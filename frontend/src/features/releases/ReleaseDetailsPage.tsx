
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import { Link, useParams } from 'react-router'

import { useAuth } from '../auth/AuthContext'

import { createReleaseApi } from '../../services/releaseService'

import type {
    PageResponse,
    ProjectRelease,
    ReleaseBlockingDefect,
    ReleaseReadiness,
} from '../../types/release'

import './releaseOverview.css'

const BLOCKERS_PAGE_SIZE = 5

function formatDate(
    value: string | null | undefined,
): string {
    if (!value) {
        return 'Not scheduled'
    }

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? 'Invalid date'
        : date.toLocaleString()
}

function getErrorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred'
}

export default function ReleaseDetailsPage() {
    const params = useParams<
        'projectId' | 'releaseId'
    >()

    const projectId = Number(params.projectId)
    const releaseId = Number(params.releaseId)

    const validIds =
        Number.isSafeInteger(projectId) &&
        projectId > 0 &&
        Number.isSafeInteger(releaseId) &&
        releaseId > 0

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

    // ==========================================
    // RELEASE INFORMATION
    // ==========================================

    const [release, setRelease] =
        useState<ProjectRelease | null>(null)

    const [readiness, setReadiness] =
        useState<ReleaseReadiness | null>(null)

    const [finishedReleaseKey, setFinishedReleaseKey] = useState<string | null>(null)

    const [releaseError, setReleaseError] =
        useState<string | null>(null)

    const [readinessError, setReadinessError] =
        useState<string | null>(null)

    // ==========================================
    // BLOCKING DEFECTS
    // ==========================================

    const [blockerPage, setBlockerPage] = useState(0)

    const [blockers, setBlockers] =
        useState<PageResponse<ReleaseBlockingDefect> | null>(
            null,
        )

    const [finishedBlockersKey, setFinishedBlockersKey] = useState<string | null>(null)

    const [blockersError, setBlockersError] =
        useState<string | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const releaseRequestKey = JSON.stringify([token, projectId, releaseId, refreshKey])
    const blockersRequestKey = JSON.stringify([token, projectId, releaseId, blockerPage, refreshKey])
    const releaseLoading = validIds && finishedReleaseKey !== releaseRequestKey
    const blockersLoading = validIds && finishedBlockersKey !== blockersRequestKey

    // ==========================================
    // LOAD RELEASE + READINESS
    // ==========================================
    //
    // A readiness API failure must not hide
    // the release's metadata or navigation.
    // ==========================================

    useEffect(() => {
        if (!validIds) {
            return
        }

        let active = true


        async function loadRelease() {
            const results = await Promise.allSettled([
                api.getRelease(projectId, releaseId),
                api.getReadiness(projectId, releaseId),
            ])

            if (!active) {
                return
            }

            setRelease(null)
            setReadiness(null)
            setReleaseError(null)
            setReadinessError(null)
            const [releaseResult, readinessResult] = results

            if (releaseResult.status === 'fulfilled') {
                setRelease(releaseResult.value)
            } else {
                setReleaseError(
                    getErrorMessage(releaseResult.reason),
                )
            }

            if (readinessResult.status === 'fulfilled') {
                setReadiness(readinessResult.value)
            } else {
                setReadinessError(
                    getErrorMessage(readinessResult.reason),
                )
            }

            setFinishedReleaseKey(releaseRequestKey)
        }

        void loadRelease()

        return () => {
            active = false
        }
    }, [
        api,
        projectId,
        releaseId,
        validIds,
        refreshKey,
        releaseRequestKey,
    ])

    // ==========================================
    // LOAD PAGINATED BLOCKING DEFECTS
    // ==========================================

    useEffect(() => {
        if (!validIds) {
            return
        }

        let active = true


        api
            .getBlockingDefects(
                projectId,
                releaseId,
                blockerPage,
                BLOCKERS_PAGE_SIZE,
            )
            .then((result) => {
                if (!active) {
                    return
                }

                // Recover if the current page disappears
                // after a defect is resolved elsewhere.
                if (
                    blockerPage > 0 &&
                    blockerPage >= result.totalPages
                ) {
                    setBlockerPage(
                        Math.max(result.totalPages - 1, 0),
                    )

                    return
                }

                setBlockersError(null)
                setBlockers(result)
            })
            .catch((error: unknown) => {
                if (active) {
                    setBlockers(null)
                    setBlockersError(
                        getErrorMessage(error),
                    )
                }
            })
            .finally(() => {
                if (active) {
                    setFinishedBlockersKey(blockersRequestKey)
                }
            })

        return () => {
            active = false
        }
    }, [
        api,
        projectId,
        releaseId,
        validIds,
        blockerPage,
        refreshKey,
        blockersRequestKey,
    ])

    // ==========================================
    // REFRESH
    // ==========================================

    function handleRefresh() {
        setRefreshKey((value) => value + 1)
    }

    if (!validIds) {
        return (
            <main className="releases-page">
                <div className="releases-container">
                    <h1>Invalid release URL</h1>

                    <Link to="/dashboard">
                        Return to dashboard
                    </Link>
                </div>
            </main>
        )
    }

    // ==========================================
    // ACCESS CONTROL AND READINESS
    // ==========================================

    const metadataEditable =
        canManage &&
        (
            release?.status === 'DRAFT' ||
            release?.status === 'PLANNED'
        )

    const lifecycleManageable =
        canManage &&
        release !== null &&
        release.status !== 'RELEASED' &&
        release.status !== 'CANCELLED'

    const readinessPercentage = readiness
        ? readiness.totalLinkedDefects === 0
            ? 100
            : Math.min(
                100,
                Math.max(
                    0,
                    Math.round(
                        (readiness.readyDefects /
                            readiness.totalLinkedDefects) *
                        100,
                    ),
                ),
            )
        : null

    const releasePath =
        `/projects/${projectId}/releases/${releaseId}`

    // ==========================================
    // PAGE
    // ==========================================

    return (
        <main className="releases-page">
            <div className="releases-container">

                {/* BREADCRUMBS */}

                <nav className="releases-breadcrumbs">
                    <Link to="/dashboard">
                        Dashboard
                    </Link>

                    <span>/</span>

                    <Link
                        to={`/projects/${projectId}/releases`}
                    >
                        Project Releases
                    </Link>

                    <span>/</span>

                    <strong>Release #{releaseId}</strong>
                </nav>

                {/* HEADER */}

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE OVERVIEW
                        </p>

                        <h1>
                            {release?.name ??
                                `Release #${releaseId}`}
                        </h1>

                        <p>
                            Review release metadata, manage
                            workflow, and monitor quality readiness.
                        </p>
                    </div>

                    <button
                        className="release-secondary-button"
                        type="button"
                        onClick={handleRefresh}
                        disabled={
                            releaseLoading || blockersLoading
                        }
                    >
                        {releaseLoading || blockersLoading
                            ? 'Refreshing...'
                            : 'Refresh All'}
                    </button>
                </div>

                {/* RELEASE LOADING AND ERROR */}

                {releaseLoading && (
                    <div
                        className="releases-state"
                        role="status"
                    >
                        Loading release overview...
                    </div>
                )}

                {releaseError && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        Unable to load release: {releaseError}
                    </div>
                )}

                {!releaseLoading && release && (
                    <>

                        {/* STATUS AND NAVIGATION */}

                        <section className="releases-panel">
                            <div className="releases-panel-header">
                                <div>
                                    <h2>Release Workspace</h2>

                                    <p>
                                        Version {release.versionLabel}
                                        {' · '}Project #{projectId}
                                    </p>
                                </div>

                                <span
                                    className={
                                        'releases-status ' +
                                        `releases-status-${release.status.toLowerCase()}`
                                    }
                                >
                                    {release.status.replaceAll('_', ' ')}
                                </span>
                            </div>

                            <div className="release-overview-actions">
                                <Link
                                    className="release-overview-action"
                                    to={`${releasePath}/defects`}
                                >
                                    <strong>Linked Defects</strong>

                                    <span>
                                        Review associations and
                                        manage release defects
                                    </span>

                                    <span className="release-overview-arrow">
                                        View defects →
                                    </span>
                                </Link>

                                {metadataEditable && (
                                    <Link
                                        className="release-overview-action"
                                        to={`${releasePath}/edit`}
                                    >
                                        <strong>Edit Metadata</strong>

                                        <span>
                                            Update name, version,
                                            description, and date
                                        </span>

                                        <span className="release-overview-arrow">
                                            Edit metadata →
                                        </span>
                                    </Link>
                                )}

                                {lifecycleManageable && (
                                    <Link
                                        className="release-overview-action"
                                        to={`${releasePath}/lifecycle`}
                                    >
                                        <strong>Manage Lifecycle</strong>

                                        <span>
                                            Schedule, progress, cancel,
                                            or finalize the release
                                        </span>

                                        <span className="release-overview-arrow">
                                            Manage lifecycle →
                                        </span>
                                    </Link>
                                )}
                            </div>

                            {!canManage && (
                                <p className="release-overview-note">
                                    Your account has read-only
                                    access to release management.
                                </p>
                            )}
                        </section>

                        {/* RELEASE METADATA */}

                        <section className="releases-panel">
                            <div className="releases-panel-header">
                                <div>
                                    <h2>Release Information</h2>

                                    <p>
                                        Latest saved release metadata
                                    </p>
                                </div>
                            </div>

                            <div className="releases-metadata-grid">
                                <div>
                                    <span>Version label</span>
                                    <strong>
                                        {release.versionLabel}
                                    </strong>
                                </div>

                                <div>
                                    <span>Created by</span>
                                    <strong>
                                        {release.createdByName}
                                    </strong>
                                </div>

                                <div>
                                    <span>Planned release</span>
                                    <strong>
                                        {formatDate(
                                            release.plannedReleaseAt,
                                        )}
                                    </strong>
                                </div>

                                <div>
                                    <span>Released at</span>
                                    <strong>
                                        {formatDate(release.releasedAt)}
                                    </strong>
                                </div>

                                <div>
                                    <span>Database version</span>
                                    <strong>
                                        {release.version}
                                    </strong>
                                </div>

                                <div>
                                    <span>Last updated</span>
                                    <strong>
                                        {formatDate(release.updatedAt)}
                                    </strong>
                                </div>
                            </div>

                            <div className="release-overview-description">
                                <span>Description</span>

                                <p>
                                    {release.description ||
                                        'No description provided.'}
                                </p>
                            </div>
                        </section>

                        {/* READINESS OVERVIEW */}

                        <section className="releases-panel">
                            <div className="releases-panel-header">
                                <div>
                                    <h2>Quality Gate & Readiness</h2>

                                    <p>
                                        Computed by the Spring Boot
                                        release-readiness API
                                    </p>
                                </div>
                            </div>

                            {readinessError && (
                                <div
                                    className="releases-error"
                                    role="alert"
                                >
                                    Readiness could not be loaded:{' '}
                                    {readinessError}
                                </div>
                            )}

                            {readiness && (
                                <>
                                    <div className="releases-stat-grid">
                                        <div className="releases-stat">
                                            <span>Linked defects</span>
                                            <strong>
                                                {readiness.totalLinkedDefects}
                                            </strong>
                                        </div>

                                        <div className="releases-stat">
                                            <span>Ready defects</span>
                                            <strong className="releases-good">
                                                {readiness.readyDefects}
                                            </strong>
                                        </div>

                                        <div className="releases-stat">
                                            <span>Blocking defects</span>
                                            <strong className="releases-bad">
                                                {readiness.blockingDefects}
                                            </strong>
                                        </div>
                                    </div>

                                    <div className="releases-progress-header">
                                        <span>Defect readiness</span>

                                        <strong>
                                            {readinessPercentage}%
                                        </strong>
                                    </div>

                                    <div
                                        className="releases-progress-track"
                                        role="progressbar"
                                        aria-label="Defect readiness"
                                        aria-valuemin={0}
                                        aria-valuemax={100}
                                        aria-valuenow={
                                            readinessPercentage ?? 0
                                        }
                                    >
                                        <div
                                            className="releases-progress-fill"
                                            style={{
                                                width:
                                                    `${readinessPercentage ?? 0}%`,
                                            }}
                                        />
                                    </div>

                                    <div className="releases-quality-summary">
                                        <div>
                                            <span>Quality gate</span>

                                            <strong>
                                                {readiness.qualityGatePassed
                                                    ? 'Passed'
                                                    : 'Blocked'}
                                            </strong>
                                        </div>

                                        <div>
                                            <span>
                                                Eligible for finalization
                                            </span>

                                            <strong>
                                                {readiness.eligibleForFinalization
                                                    ? 'Yes'
                                                    : 'No'}
                                            </strong>
                                        </div>
                                    </div>

                                    <p className="releases-help">
                                        VERIFIED, CLOSED, and REJECTED
                                        defects are release-ready.
                                        Other statuses block the
                                        quality gate. Finalization
                                        additionally requires a valid
                                        release lifecycle state.
                                    </p>
                                </>
                            )}
                        </section>
                    </>
                )}

                {/* BLOCKING DEFECTS */}

                {!releaseLoading && release && (
                    <section className="releases-panel">
                        <div className="releases-panel-header">
                            <div>
                                <h2>Blocking Defects</h2>

                                <p>
                                    Defects that currently prevent
                                    quality-gate approval
                                </p>
                            </div>

                            <Link
                                className="releases-link"
                                to={`${releasePath}/defects`}
                            >
                                All linked defects
                            </Link>
                        </div>

                        {blockersLoading && (
                            <div
                                className="releases-state"
                                role="status"
                            >
                                Loading blocking defects...
                            </div>
                        )}

                        {blockersError && (
                            <div
                                className="releases-error"
                                role="alert"
                            >
                                Unable to load blocking defects:{' '}
                                {blockersError}
                            </div>
                        )}

                        {!blockersLoading &&
                            !blockersError &&
                            blockers && (
                                <>
                                    {blockers.content.length === 0 ? (
                                        <div className="releases-state">
                                            No blocking defects found.
                                        </div>
                                    ) : (
                                        <div className="releases-table-wrap">
                                            <table className="releases-table">
                                                <thead>
                                                    <tr>
                                                        <th>Defect</th>
                                                        <th>Status</th>
                                                        <th>Priority</th>
                                                        <th>Assignee</th>
                                                        <th>Linked At</th>
                                                    </tr>
                                                </thead>

                                                <tbody>
                                                    {blockers.content.map(
                                                        (defect) => (
                                                            <tr key={defect.defectId}>
                                                                <td>
                                                                    <strong>
                                                                        {defect.title}
                                                                    </strong>

                                                                    <small>
                                                                        #{defect.defectId}
                                                                    </small>
                                                                </td>

                                                                <td>
                                                                    <span className="releases-defect-status">
                                                                        {defect.status.replaceAll(
                                                                            '_',
                                                                            ' ',
                                                                        )}
                                                                    </span>
                                                                </td>

                                                                <td>
                                                                    {defect.priority}
                                                                </td>

                                                                <td>
                                                                    {defect.assignedToName ??
                                                                        'Unassigned'}
                                                                </td>

                                                                <td>
                                                                    {formatDate(
                                                                        defect.linkedAt,
                                                                    )}
                                                                </td>
                                                            </tr>
                                                        ),
                                                    )}
                                                </tbody>
                                            </table>
                                        </div>
                                    )}

                                    <div className="releases-pagination">
                                        <span>
                                            {blockers.totalElements} blocking
                                            defect(s) · Page{' '}
                                            {blockerPage + 1} of{' '}
                                            {Math.max(
                                                blockers.totalPages,
                                                1,
                                            )}
                                        </span>

                                        <div className="releases-pagination-actions">
                                            <button
                                                type="button"
                                                disabled={blockerPage === 0}
                                                onClick={() =>
                                                    setBlockerPage(
                                                        (current) =>
                                                            Math.max(current - 1, 0),
                                                    )
                                                }
                                            >
                                                Previous
                                            </button>

                                            <button
                                                type="button"
                                                disabled={blockers.last}
                                                onClick={() =>
                                                    setBlockerPage(
                                                        (current) => current + 1,
                                                    )
                                                }
                                            >
                                                Next
                                            </button>
                                        </div>
                                    </div>
                                </>
                            )}
                    </section>
                )}

                <p className="releases-footer">
                    DevTrack — Defect & Release Management
                </p>
            </div>
        </main>
    )
}
