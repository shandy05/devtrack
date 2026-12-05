
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import type { FormEvent } from 'react'

import { Link, useParams } from 'react-router'

import { useAuth } from '../auth/AuthContext'

import {
    createReleaseApi,
    ReleaseApiError,
} from '../../services/releaseService'

import type {
    PageResponse,
    ProjectRelease,
    ReleaseDefect,
    ReleaseReadiness,
} from '../../types/release'

const PAGE_SIZE = 5

// ==========================================
// HELPERS
// ==========================================

function formatDate(value: string | null): string {
    if (!value) {
        return 'Not available'
    }

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? 'Unknown date'
        : date.toLocaleString()
}

function errorMessage(error: unknown): string {
    if (error instanceof ReleaseApiError) {
        if (error.status === 409) {
            return (
                'The operation conflicts with the current release ' +
                'state or an existing association. Refresh and try again.'
            )
        }

        if (error.status === 403) {
            return 'You do not have permission to manage these release defects.'
        }

        if (error.status === 404) {
            return 'The release or defect could not be found.'
        }

        if (error.status === 401) {
            return 'Your session has expired. Please sign in again.'
        }
    }

    return error instanceof Error
        ? error.message
        : 'The operation could not be completed'
}

// ==========================================
// RELEASE DEFECTS PAGE
// ==========================================

export default function ReleaseDefectsPage() {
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
    // RELEASE AND ASSOCIATION STATE
    // ==========================================

    const [release, setRelease] =
        useState<ProjectRelease | null>(null)

    const [readiness, setReadiness] =
        useState<ReleaseReadiness | null>(null)

    const [associations, setAssociations] =
        useState<PageResponse<ReleaseDefect> | null>(null)

    const [page, setPage] = useState(0)

    const [completedRequestKey, setCompletedRequestKey] =
        useState<string | null>(null)

    const [loadError, setLoadError] =
        useState<string | null>(null)

    const [actionError, setActionError] =
        useState<string | null>(null)

    const [success, setSuccess] =
        useState<string | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const requestKey = JSON.stringify([
        token, projectId, releaseId, validIds, page, refreshKey,
    ])

    const loading = validIds && completedRequestKey !== requestKey

    // ==========================================
    // ASSOCIATION MUTATION STATE
    // ==========================================

    const [defectIdInput, setDefectIdInput] =
        useState('')

    const [pendingAction, setPendingAction] =
        useState<'link' | number | null>(null)

    const terminal =
        release?.status === 'RELEASED' ||
        release?.status === 'CANCELLED'

    const canEdit =
        canManage &&
        release !== null &&
        !terminal

    // ==========================================
    // FETCH BACKEND DATA
    // ==========================================

    useEffect(() => {
        if (!validIds) {
            return
        }

        let cancelled = false

        Promise.all([
            api.getRelease(projectId, releaseId),

            api.getReadiness(projectId, releaseId),

            api.listLinkedDefects(
                projectId,
                releaseId,
                page,
                PAGE_SIZE,
            ),
        ])
            .then(
                ([
                    releaseResult,
                    readinessResult,
                    associationResult,
                ]) => {
                    if (cancelled) {
                        return
                    }

                    setLoadError(null)
                    setRelease(releaseResult)
                    setReadiness(readinessResult)

                    // If an unlink removed the final item
                    // on a page, move to the last valid page.

                    if (
                        page > 0 &&
                        page >= associationResult.totalPages
                    ) {
                        setPage(
                            Math.max(
                                associationResult.totalPages - 1,
                                0,
                            ),
                        )

                        return
                    }

                    setAssociations(associationResult)
                },
            )
            .catch((caught: unknown) => {
                if (!cancelled) {
                    setLoadError(errorMessage(caught))
                    setAssociations(null)
                }
            })
            .finally(() => {
                if (!cancelled) {
                    setCompletedRequestKey(requestKey)
                }
            })

        return () => {
            cancelled = true
        }
    }, [
        api,
        projectId,
        releaseId,
        validIds,
        page,
        refreshKey,
        requestKey,
    ])

    // ==========================================
    // REFRESH ALL READ-ONLY DATA
    // ==========================================

    function refreshData() {
        setRefreshKey((value) => value + 1)
    }

    // ==========================================
    // LINK DEFECT TO RELEASE
    // ==========================================

    async function handleLink(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (
            !validIds ||
            !canEdit ||
            pendingAction !== null
        ) {
            return
        }

        setActionError(null)
        setSuccess(null)

        const defectId = Number(defectIdInput)

        if (
            defectIdInput.trim() === '' ||
            !Number.isSafeInteger(defectId) ||
            defectId <= 0
        ) {
            setActionError(
                'Enter a valid positive defect ID.',
            )

            return
        }

        setPendingAction('link')

        try {
            await api.linkDefect(
                projectId,
                releaseId,
                { defectId },
            )

            setSuccess(
                `Defect #${defectId} linked successfully.`,
            )

            setDefectIdInput('')

            // Reload readiness and the first page
            // to display the new association.

            setPage(0)
            refreshData()
        } catch (caught) {
            setActionError(errorMessage(caught))
            refreshData()
        } finally {
            setPendingAction(null)
        }
    }

    // ==========================================
    // UNLINK DEFECT FROM RELEASE
    // ==========================================

    async function handleUnlink(defectId: number) {
        if (
            !validIds ||
            !canEdit ||
            pendingAction !== null
        ) {
            return
        }

        const confirmed = window.confirm(
            `Remove Defect #${defectId} from this release?\n\n` +
            'This removes only the association. ' +
            'The defect itself will not be deleted.',
        )

        if (!confirmed) {
            return
        }

        setActionError(null)
        setSuccess(null)
        setPendingAction(defectId)

        try {
            await api.unlinkDefect(
                projectId,
                releaseId,
                defectId,
            )

            setSuccess(
                `Defect #${defectId} was unlinked successfully.`,
            )

            refreshData()
        } catch (caught) {
            setActionError(errorMessage(caught))
            refreshData()
        } finally {
            setPendingAction(null)
        }
    }

    // ==========================================
    // INVALID ROUTE
    // ==========================================

    if (!validIds) {
        return (
            <main className="releases-page">
                <div className="releases-container">
                    <h1>Invalid project or release ID</h1>

                    <Link to="/dashboard">
                        Return to dashboard
                    </Link>
                </div>
            </main>
        )
    }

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
                        Releases
                    </Link>

                    <span>/</span>

                    <Link
                        to={
                            `/projects/${projectId}` +
                            `/releases/${releaseId}`
                        }
                    >
                        Release #{releaseId}
                    </Link>

                    <span>/</span>

                    <strong>Linked Defects</strong>
                </nav>

                {/* HEADER */}

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE DEFECT MANAGEMENT
                        </p>

                        <h1>
                            {release?.name ??
                                `Release #${releaseId}`}
                        </h1>

                        <p>
                            View and manage the defects associated
                            with this release.
                        </p>
                    </div>

                    <button
                        type="button"
                        className="releases-button"
                        onClick={refreshData}
                        disabled={
                            loading || pendingAction !== null
                        }
                    >
                        Refresh
                    </button>
                </div>

                {/* ERRORS AND SUCCESS */}

                {!loading && loadError && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        {loadError}
                    </div>
                )}

                {actionError && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        {actionError}
                    </div>
                )}

                {success && (
                    <div
                        className="release-success"
                        role="status"
                    >
                        {success}
                    </div>
                )}

                {loading && (
                    <div className="releases-state">
                        Loading linked defects...
                    </div>
                )}

                {!loading &&
                    !loadError &&
                    release &&
                    readiness &&
                    associations && (
                        <>
                            {/* RELEASE INFORMATION */}

                            <section className="releases-panel">
                                <div className="releases-panel-header">
                                    <div>
                                        <h2>Release Overview</h2>

                                        <p>
                                            Version {release.versionLabel}
                                        </p>
                                    </div>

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
                                </div>

                                <div className="release-defects-metrics">
                                    <div>
                                        <span>Linked defects</span>

                                        <strong>
                                            {readiness.totalLinkedDefects}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>Ready defects</span>

                                        <strong>
                                            {readiness.readyDefects}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>Blocking defects</span>

                                        <strong>
                                            {readiness.blockingDefects}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>Quality gate</span>

                                        <strong>
                                            {readiness.qualityGatePassed
                                                ? 'Passed'
                                                : 'Blocked'}
                                        </strong>
                                    </div>
                                </div>

                                <p className="release-defects-help">
                                    Release-ready statuses are VERIFIED,
                                    CLOSED, and REJECTED. All other
                                    defect statuses block finalization.
                                </p>
                            </section>

                            {/* LINK DEFECT FORM */}

                            {canEdit ? (
                                <section className="releases-panel">
                                    <div className="releases-panel-header">
                                        <div>
                                            <h2>Link a Defect</h2>

                                            <p>
                                                Enter an existing defect ID
                                                from Project #{projectId}.
                                            </p>
                                        </div>
                                    </div>

                                    <form
                                        className="release-defects-form"
                                        onSubmit={handleLink}
                                    >
                                        <label htmlFor="link-defect-id">
                                            Defect ID
                                        </label>

                                        <div className="release-defects-input-row">
                                            <input
                                                id="link-defect-id"
                                                type="number"
                                                min={1}
                                                step={1}
                                                placeholder="For example, 312"
                                                value={defectIdInput}
                                                onChange={(event) =>
                                                    setDefectIdInput(
                                                        event.target.value,
                                                    )
                                                }
                                                disabled={
                                                    pendingAction !== null
                                                }
                                                required
                                            />

                                            <button
                                                type="submit"
                                                className="releases-button"
                                                disabled={
                                                    pendingAction !== null
                                                }
                                            >
                                                {pendingAction === 'link'
                                                    ? 'Linking...'
                                                    : 'Link Defect'}
                                            </button>
                                        </div>

                                        <p>
                                            The backend checks project
                                            membership, duplicate links,
                                            and release status.
                                        </p>
                                    </form>
                                </section>
                            ) : (
                                <div className="release-defects-notice">
                                    {terminal
                                        ? 'This release is finalized or cancelled. Its defect associations cannot be modified.'
                                        : 'Only Project Managers and Administrators can link or unlink defects.'}
                                </div>
                            )}

                            {/* LINKED DEFECT TABLE */}

                            <section className="releases-panel">
                                <div className="releases-panel-header">
                                    <div>
                                        <h2>Linked Defects</h2>

                                        <p>
                                            {associations.totalElements} total
                                            associations
                                        </p>
                                    </div>
                                </div>

                                {associations.content.length === 0 ? (
                                    <div className="releases-state">
                                        No defects are linked on this page.
                                    </div>
                                ) : (
                                    <div className="releases-table-wrap">
                                        <table className="releases-table">
                                            <thead>
                                                <tr>
                                                    <th>Defect ID</th>
                                                    <th>Linked By</th>
                                                    <th>Linked At</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>

                                            <tbody>
                                                {associations.content.map(
                                                    (association) => (
                                                        <tr
                                                            key={association.defectId}
                                                        >
                                                            <td>
                                                                <strong>
                                                                    Defect #
                                                                    {association.defectId}
                                                                </strong>
                                                            </td>

                                                            <td>
                                                                {association.linkedByName ??
                                                                    `User #${association.linkedById}`}
                                                            </td>

                                                            <td>
                                                                {formatDate(
                                                                    association.linkedAt,
                                                                )}
                                                            </td>

                                                            <td>
                                                                {canEdit ? (
                                                                    <button
                                                                        className="release-defects-unlink"
                                                                        type="button"
                                                                        disabled={
                                                                            pendingAction !== null
                                                                        }
                                                                        onClick={() =>
                                                                            void handleUnlink(
                                                                                association.defectId,
                                                                            )
                                                                        }
                                                                    >
                                                                        {pendingAction ===
                                                                            association.defectId
                                                                            ? 'Removing...'
                                                                            : 'Unlink'}
                                                                    </button>
                                                                ) : (
                                                                    <span
                                                                        className="release-defects-readonly"
                                                                    >
                                                                        View only
                                                                    </span>
                                                                )}
                                                            </td>
                                                        </tr>
                                                    ),
                                                )}
                                            </tbody>
                                        </table>
                                    </div>
                                )}

                                {/* PAGINATION */}

                                <div className="releases-pagination">
                                    <span>
                                        Page {page + 1} of{' '}
                                        {Math.max(
                                            associations.totalPages,
                                            1,
                                        )}
                                    </span>

                                    <div className="releases-pagination-actions">
                                        <button
                                            type="button"
                                            disabled={
                                                page === 0 ||
                                                pendingAction !== null
                                            }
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
                                                associations.last ||
                                                pendingAction !== null
                                            }
                                            onClick={() =>
                                                setPage(
                                                    (current) => current + 1,
                                                )
                                            }
                                        >
                                            Next
                                        </button>
                                    </div>
                                </div>
                            </section>

                            {/* READINESS LINK */}

                            <div className="release-defects-bottom">
                                <Link
                                    className="release-secondary-link"
                                    to={
                                        `/projects/${projectId}` +
                                        `/releases/${releaseId}`
                                    }
                                >
                                    View Release Readiness
                                </Link>

                                {canManage && !terminal && (
                                    <Link
                                        className="release-primary-link"
                                        to={
                                            `/projects/${projectId}` +
                                            `/releases/${releaseId}/lifecycle`
                                        }
                                    >
                                        Manage Lifecycle
                                    </Link>
                                )}
                            </div>
                        </>
                    )}
            </div>
        </main>
    )
}
