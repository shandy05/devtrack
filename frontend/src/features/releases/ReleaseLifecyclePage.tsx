
import {
    useCallback,
    useEffect,
    useMemo,
    useRef,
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
    ChangeReleaseStatusRequest,
    ProjectRelease,
    ReleaseReadiness,
    ReleaseStatus,
} from '../../types/release'

// ==========================================
// RELEASE LIFECYCLE RULES
// ==========================================

function allowedTransitions(
    status: ReleaseStatus,
): ReleaseStatus[] {
    switch (status) {
        case 'DRAFT':
            return ['PLANNED', 'CANCELLED']

        case 'PLANNED':
            return ['IN_PROGRESS', 'CANCELLED']

        case 'IN_PROGRESS':
            return ['RELEASED', 'CANCELLED']

        case 'RELEASED':
        case 'CANCELLED':
            return []
    }
}

function readableStatus(
    status: ReleaseStatus,
): string {
    return status.replaceAll('_', ' ')
}

// ==========================================
// DATE CONVERSION
// ==========================================

function toLocalDateTime(
    value: string | null,
): string {
    if (!value) {
        return ''
    }

    const date = new Date(value)

    if (Number.isNaN(date.getTime())) {
        return ''
    }

    const pad = (number: number) =>
        String(number).padStart(2, '0')

    return (
        `${date.getFullYear()}-` +
        `${pad(date.getMonth() + 1)}-` +
        `${pad(date.getDate())}T` +
        `${pad(date.getHours())}:` +
        `${pad(date.getMinutes())}`
    )
}

// ==========================================
// API ERROR HANDLING
// ==========================================

function getErrorMessage(
    error: unknown,
): string {
    if (error instanceof ReleaseApiError) {
        switch (error.status) {
            case 0:
                return (
                    'Cannot connect to Spring Boot. ' +
                    'Check that the backend is running on port 8083.'
                )

            case 400:
                return (
                    'The request is invalid. ' +
                    'Check the selected status and planned date.'
                )

            case 401:
                return (
                    'Your session is invalid or expired. ' +
                    'Please sign in again.'
                )

            case 403:
                return (
                    'You do not have permission ' +
                    'to manage this release.'
                )

            case 404:
                return 'The release could not be found.'

            case 409:
                return (
                    'The release could not be updated. ' +
                    'Its database version, lifecycle state, ' +
                    'or readiness may have changed.'
                )

            default:
                return error.message
        }
    }

    return error instanceof Error
        ? error.message
        : 'Unable to perform this operation'
}

// ==========================================
// CONFIRM FINALIZATION / CANCELLATION
// ==========================================

function confirmTransition(
    target: ReleaseStatus,
): boolean {
    if (target === 'CANCELLED') {
        return window.confirm(
            'Cancel this release?\n\n' +
            'Cancellation is a terminal state. ' +
            'You cannot reactivate the release afterward.',
        )
    }

    if (target === 'RELEASED') {
        return window.confirm(
            'Finalize this release?\n\n' +
            'The release will become RELEASED. ' +
            'Its defect associations and metadata ' +
            'will no longer be editable.',
        )
    }

    return true
}

// ==========================================
// RELEASE LIFECYCLE PAGE
// ==========================================

export default function ReleaseLifecyclePage() {
    const {
        projectId: rawProjectId,
        releaseId: rawReleaseId,
    } = useParams<'projectId' | 'releaseId'>()

    const projectId = Number(rawProjectId)
    const releaseId = Number(rawReleaseId)

    const validIds =
        Number.isSafeInteger(projectId) &&
        projectId > 0 &&
        Number.isSafeInteger(releaseId) &&
        releaseId > 0

    const { token, user } = useAuth()

    const canManage =
        user?.role === 'ADMIN' ||
        user?.role === 'PROJECT_MANAGER'

    // ========================================
    // API CLIENT
    // ========================================

    const api = useMemo(
        () =>
            createReleaseApi({
                getAccessToken: () => token,
            }),
        [token],
    )

    // ========================================
    // RELEASE STATE
    // ========================================

    const [release, setRelease] =
        useState<ProjectRelease | null>(null)

    const [readiness, setReadiness] =
        useState<ReleaseReadiness | null>(null)

    const [targetStatus, setTargetStatus] =
        useState<ReleaseStatus | ''>('')

    const [plannedDate, setPlannedDate] =
        useState('')

    // ========================================
    // REQUEST STATE
    // ========================================

    const [requestLoading, setLoading] = useState(true)

    const [submitting, setSubmitting] =
        useState(false)

    const [error, setError] =
        useState<string | null>(null)

    const [success, setSuccess] =
        useState<string | null>(null)

    const [warning, setWarning] =
        useState<string | null>(null)

    const [requiresReload, setRequiresReload] =
        useState(false)

    // Ignore stale responses when a newer request
    // is started or the route changes.
    const requestSequence = useRef(0)
    const [initialLoadedKey, setInitialLoadedKey] = useState<string | null>(null)
    const routeRequestKey = JSON.stringify([token, projectId, releaseId])
    const loading = requestLoading || initialLoadedKey !== routeRequestKey

    // ========================================
    // FETCH CURRENT RELEASE AND READINESS
    // ========================================

    const loadLatest = useCallback(
        async (manualReload: boolean) => {
            if (!validIds) {
                return
            }

            const requestId =
                ++requestSequence.current

            setLoading(true)
            setError(null)
            setSuccess(null)
            setWarning(null)

            try {
                const [
                    latestRelease,
                    latestReadiness,
                ] = await Promise.all([
                    api.getRelease(
                        projectId,
                        releaseId,
                    ),
                    api.getReadiness(
                        projectId,
                        releaseId,
                    ),
                ])

                if (
                    requestId !== requestSequence.current
                ) {
                    return
                }

                setRelease(latestRelease)
                setReadiness(latestReadiness)

                const transitions =
                    allowedTransitions(
                        latestRelease.status,
                    )

                setTargetStatus(
                    transitions[0] ?? '',
                )

                setPlannedDate(
                    toLocalDateTime(
                        latestRelease.plannedReleaseAt,
                    ),
                )

                setRequiresReload(false)

                if (manualReload) {
                    setSuccess(
                        'Latest release data loaded. ' +
                        `Current database version: ${latestRelease.version}.`,
                    )
                }
            } catch (caught) {
                if (
                    requestId !== requestSequence.current
                ) {
                    return
                }

                setError(
                    'Unable to reload release information. ' +
                    getErrorMessage(caught),
                )

                setRequiresReload(true)
            } finally {
                if (
                    requestId === requestSequence.current
                ) {
                    setLoading(false)
                }
            }
        },
        [
            api,
            projectId,
            releaseId,
            validIds,
        ],
    )

    // ========================================
    // INITIAL PAGE LOAD
    // ========================================

    useEffect(() => {
        if (!validIds) return
        const requestId = ++requestSequence.current

        async function loadInitialRelease() {
            try {
                const [latestRelease, latestReadiness] = await Promise.all([
                    api.getRelease(projectId, releaseId),
                    api.getReadiness(projectId, releaseId),
                ])
                if (requestId !== requestSequence.current) return
                setRelease(latestRelease)
                setReadiness(latestReadiness)
                const transitions = allowedTransitions(latestRelease.status)
                setTargetStatus(transitions[0] ?? '')
                setPlannedDate(toLocalDateTime(latestRelease.plannedReleaseAt))
                setError(null)
                setSuccess(null)
                setWarning(null)
                setRequiresReload(false)
            } catch (caught) {
                if (requestId !== requestSequence.current) return
                setError('Unable to reload release information. ' + getErrorMessage(caught))
                setRequiresReload(true)
            } finally {
                if (requestId === requestSequence.current) {
                    setInitialLoadedKey(routeRequestKey)
                    setLoading(false)
                }
            }
        }
        void loadInitialRelease()
        return () => {
            requestSequence.current += 1
        }
    }, [api, projectId, releaseId, validIds, routeRequestKey])

    // ========================================
    // MANUAL RELOAD
    // ========================================

    function handleReload() {
        if (loading || submitting) {
            return
        }

        void loadLatest(true)
    }

    // ========================================
    // STATUS SELECTION
    // ========================================

    function handleStatusChange(
        value: string,
    ) {
        setTargetStatus(
            value as ReleaseStatus,
        )

        setError(null)
        setSuccess(null)
    }

    // ========================================
    // APPLY STATUS TRANSITION
    // ========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (
            !validIds ||
            !canManage ||
            !release ||
            !targetStatus ||
            loading ||
            submitting
        ) {
            return
        }

        setError(null)
        setSuccess(null)
        setWarning(null)

        // ======================================
        // REQUIRE CURRENT DATABASE STATE
        // ======================================

        if (requiresReload) {
            setError(
                'Reload the latest release information ' +
                'before submitting another change.',
            )

            return
        }

        // ======================================
        // VALIDATE ALLOWED TRANSITIONS
        // ======================================

        const transitions =
            allowedTransitions(
                release.status,
            )

        if (
            !transitions.includes(
                targetStatus,
            )
        ) {
            setError(
                'The selected status transition is not allowed.',
            )

            return
        }

        // ======================================
        // PREPARE BACKEND REQUEST
        // ======================================

        const request: ChangeReleaseStatusRequest = {
            status: targetStatus,

            // Always use the version returned
            // by the backend.
            expectedVersion: release.version,
        }

        // ======================================
        // VALIDATE PLANNED RELEASE DATE
        // ======================================

        if (targetStatus === 'PLANNED') {
            if (!plannedDate) {
                setError(
                    'A planned release date is required.',
                )

                return
            }

            const date = new Date(
                plannedDate,
            )

            if (
                Number.isNaN(date.getTime()) ||
                date.getTime() <= Date.now()
            ) {
                setError(
                    'Choose a valid future release date.',
                )

                return
            }

            // Preserve the original timestamp
            // when the date was not edited.

            const originalLocal =
                toLocalDateTime(
                    release.plannedReleaseAt,
                )

            request.plannedReleaseAt =
                plannedDate === originalLocal &&
                    release.plannedReleaseAt
                    ? release.plannedReleaseAt
                    : date.toISOString()
        }

        // ======================================
        // CLIENT-SIDE READINESS CHECK
        // ======================================
        //
        // This is for usability only.
        // PostgreSQL and Spring Boot remain
        // authoritative.
        // ======================================

        if (targetStatus === 'RELEASED') {
            if (!readiness) {
                setError(
                    'Release readiness is unavailable. ' +
                    'Click Reload Latest and try again.',
                )

                return
            }

            if (
                !readiness.qualityGatePassed
            ) {
                setError(
                    'Release finalization is blocked by ' +
                    `${readiness.blockingDefects} defect(s).`,
                )

                return
            }
        }

        // ======================================
        // CONFIRM TERMINAL TRANSITIONS
        // ======================================

        if (
            !confirmTransition(
                targetStatus,
            )
        ) {
            return
        }

        // ======================================
        // SUBMIT REQUEST
        // ======================================

        setSubmitting(true)

        try {
            const updated =
                await api.changeReleaseStatus(
                    projectId,
                    releaseId,
                    request,
                )

            setRelease(updated)

            const nextTransitions =
                allowedTransitions(
                    updated.status,
                )

            setTargetStatus(
                nextTransitions[0] ?? '',
            )

            setPlannedDate(
                toLocalDateTime(
                    updated.plannedReleaseAt,
                ),
            )

            setRequiresReload(false)

            setSuccess(
                'Release status updated to ' +
                `${readableStatus(updated.status)}. ` +
                `Database version: ${updated.version}.`,
            )

            // ====================================
            // REFRESH QUALITY GATE
            // ====================================

            try {
                const latestReadiness =
                    await api.getReadiness(
                        projectId,
                        releaseId,
                    )

                setReadiness(
                    latestReadiness,
                )
            } catch {
                setReadiness(null)

                setWarning(
                    'Status update succeeded, but the latest ' +
                    'readiness report could not be loaded. ' +
                    'Use Reload Latest to refresh the report.',
                )
            }
        } catch (caught) {
            setError(
                getErrorMessage(caught),
            )

            if (
                caught instanceof ReleaseApiError &&
                caught.status === 409
            ) {
                // Do not silently overwrite
                // the form after a conflict.
                setRequiresReload(true)
            }
        } finally {
            setSubmitting(false)
        }
    }

    // ========================================
    // INVALID URL
    // ========================================

    if (!validIds) {
        return (
            <main className="releases-page">
                <div className="releases-container">
                    <h1>Invalid release URL</h1>

                    <Link to="/dashboard">
                        Back to dashboard
                    </Link>
                </div>
            </main>
        )
    }

    const transitions = release
        ? allowedTransitions(
            release.status,
        )
        : []

    const finalizationBlocked =
        targetStatus === 'RELEASED' &&
        (
            !readiness ||
            !readiness.qualityGatePassed
        )

    // ========================================
    // PAGE UI
    // ========================================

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
                        to={
                            `/projects/${projectId}/releases`
                        }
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

                    <strong>
                        Manage Lifecycle
                    </strong>
                </nav>

                {/* HEADING */}

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE LIFECYCLE
                        </p>

                        <h1>
                            Manage Release #{releaseId}
                        </h1>

                        <p>
                            Update release status using
                            the latest database version.
                        </p>
                    </div>

                    <button
                        type="button"
                        className="release-secondary-button"
                        disabled={
                            loading || submitting
                        }
                        onClick={handleReload}
                    >
                        {loading
                            ? 'Reloading...'
                            : 'Reload Latest'}
                    </button>
                </div>

                {/* LOADING */}

                {loading && (
                    <div className="releases-state">
                        Loading release information...
                    </div>
                )}

                {/* ERROR */}

                {error && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        {error}

                        {requiresReload && (
                            <p>
                                Click <strong>Reload Latest</strong>
                                {' '}before trying another update.
                            </p>
                        )}
                    </div>
                )}

                {/* SUCCESS */}

                {success && (
                    <div
                        className="release-success"
                        role="status"
                    >
                        {success}
                    </div>
                )}

                {/* WARNING */}

                {warning && (
                    <div className="release-action-notice">
                        {warning}
                    </div>
                )}

                {/* RELEASE INFORMATION */}

                {!loading && release && (
                    <section
                        className="releases-panel release-action-panel"
                    >
                        <div className="releases-panel-header">
                            <div>
                                <h2>
                                    {release.name}
                                </h2>

                                <p>
                                    Version{' '}
                                    {release.versionLabel}
                                </p>
                            </div>

                            <span
                                className={
                                    'releases-status ' +
                                    `releases-status-${release.status.toLowerCase()}`
                                }
                            >
                                {readableStatus(
                                    release.status,
                                )}
                            </span>
                        </div>

                        {/* STATUS SUMMARY */}

                        <div className="release-lifecycle-summary">
                            <div>
                                <span>Current status</span>

                                <strong>
                                    {readableStatus(
                                        release.status,
                                    )}
                                </strong>
                            </div>

                            <div>
                                <span>Database version</span>

                                <strong>
                                    {release.version}
                                </strong>
                            </div>

                            <div>
                                <span>Blocking defects</span>

                                <strong>
                                    {readiness
                                        ? readiness.blockingDefects
                                        : 'Unavailable'}
                                </strong>
                            </div>

                            <div>
                                <span>Quality gate</span>

                                <strong>
                                    {readiness
                                        ? readiness.qualityGatePassed
                                            ? 'Passed'
                                            : 'Blocked'
                                        : 'Unavailable'}
                                </strong>
                            </div>
                        </div>

                        {/* ROLE VALIDATION */}

                        {!canManage ? (
                            <p className="release-action-notice">
                                Only Project Managers and
                                Administrators can change
                                release statuses.
                            </p>
                        ) : transitions.length === 0 ? (
                            <p className="release-action-notice">
                                This release is in a terminal
                                state. No further lifecycle
                                transitions are allowed.
                            </p>
                        ) : (
                            <form
                                className="release-action-form"
                                onSubmit={handleSubmit}
                            >
                                {/* TARGET STATUS */}

                                <label
                                    htmlFor="release-target-status"
                                >
                                    New status
                                </label>

                                <select
                                    id="release-target-status"
                                    value={targetStatus}
                                    onChange={(event) =>
                                        handleStatusChange(
                                            event.target.value,
                                        )
                                    }
                                    disabled={
                                        submitting ||
                                        requiresReload
                                    }
                                    required
                                >
                                    {transitions.map(
                                        (status) => (
                                            <option
                                                key={status}
                                                value={status}
                                            >
                                                {readableStatus(
                                                    status,
                                                )}
                                            </option>
                                        ),
                                    )}
                                </select>

                                {/* PLANNED DATE */}

                                {targetStatus === 'PLANNED' && (
                                    <>
                                        <label
                                            htmlFor="planned-release-date"
                                        >
                                            Planned release date
                                        </label>

                                        <input
                                            id="planned-release-date"
                                            type="datetime-local"
                                            value={plannedDate}
                                            onChange={(event) =>
                                                setPlannedDate(
                                                    event.target.value,
                                                )
                                            }
                                            disabled={
                                                submitting ||
                                                requiresReload
                                            }
                                            required
                                        />

                                        <p className="release-field-help">
                                            Select a future date.
                                            Times use your browser's
                                            local timezone.
                                        </p>
                                    </>
                                )}

                                {/* READINESS WARNING */}

                                {targetStatus === 'RELEASED' &&
                                    finalizationBlocked && (
                                        <div className="release-action-notice">
                                            Finalization is currently
                                            unavailable because the
                                            readiness report is missing
                                            or defects are blocking
                                            the quality gate.

                                            <p>
                                                <Link
                                                    to={
                                                        `/projects/${projectId}` +
                                                        `/releases/${releaseId}`
                                                    }
                                                >
                                                    View release readiness
                                                    and blocking defects
                                                </Link>
                                            </p>
                                        </div>
                                    )}

                                {/* TERMINAL STATUS WARNING */}

                                {(targetStatus === 'RELEASED' ||
                                    targetStatus === 'CANCELLED') && (
                                        <div className="release-action-notice">
                                            This transition is permanent.
                                            The application will request
                                            confirmation before submitting.
                                        </div>
                                    )}

                                {/* ACTION BUTTONS */}

                                <div className="release-form-actions">
                                    <Link
                                        className="release-secondary-link"
                                        to={
                                            `/projects/${projectId}` +
                                            `/releases/${releaseId}`
                                        }
                                    >
                                        Back to Details
                                    </Link>

                                    <button
                                        className="releases-button"
                                        type="submit"
                                        disabled={
                                            submitting ||
                                            loading ||
                                            requiresReload ||
                                            !targetStatus ||
                                            finalizationBlocked
                                        }
                                    >
                                        {submitting
                                            ? 'Updating...'
                                            : requiresReload
                                                ? 'Reload Required'
                                                : 'Update Release Status'}
                                    </button>
                                </div>
                            </form>
                        )}
                    </section>
                )}
            </div>
        </main>
    )
}
