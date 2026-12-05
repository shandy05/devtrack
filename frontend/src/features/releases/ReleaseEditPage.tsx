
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
    ProjectRelease,
    UpdateReleaseRequest,
} from '../../types/release'

// ==========================================
// FORM TYPE
// ==========================================

interface ReleaseEditForm {
    name: string
    versionLabel: string
    description: string
    plannedDate: string
}

const EMPTY_FORM: ReleaseEditForm = {
    name: '',
    versionLabel: '',
    description: '',
    plannedDate: '',
}

// ==========================================
// FORMAT DATE FOR DATETIME-LOCAL INPUT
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
// BUILD FORM FROM BACKEND RESPONSE
// ==========================================

function formFromRelease(
    release: ProjectRelease,
): ReleaseEditForm {
    return {
        name: release.name,
        versionLabel: release.versionLabel,
        description: release.description ?? '',
        plannedDate: toLocalDateTime(
            release.plannedReleaseAt,
        ),
    }
}

// ==========================================
// ERROR MESSAGES
// ==========================================

function getErrorMessage(error: unknown): string {
    if (error instanceof ReleaseApiError) {
        switch (error.status) {
            case 0:
                return (
                    'Cannot connect to the backend. ' +
                    'Check that Spring Boot is running on port 8083.'
                )

            case 400:
                return 'The submitted release information is invalid.'

            case 401:
                return (
                    'Your login session is invalid or expired. ' +
                    'Please sign in again.'
                )

            case 403:
                return 'You do not have permission to edit this release.'

            case 404:
                return 'This release could not be found.'

            case 409:
                return (
                    'Update conflict: the release version may have changed, ' +
                    'the version label may already exist, or editing is no longer allowed.'
                )

            default:
                return error.message
        }
    }

    return error instanceof Error
        ? error.message
        : 'Unable to process this request'
}

// ==========================================
// RELEASE EDIT PAGE
// ==========================================

export default function ReleaseEditPage() {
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

    const api = useMemo(
        () =>
            createReleaseApi({
                getAccessToken: () => token,
            }),
        [token],
    )

    // ==========================================
    // COMPONENT STATE
    // ==========================================

    const [release, setRelease] =
        useState<ProjectRelease | null>(null)

    const [form, setForm] =
        useState<ReleaseEditForm>(EMPTY_FORM)

    const [requestLoading, setLoading] = useState(true)
    const [saving, setSaving] = useState(false)

    const [error, setError] =
        useState<string | null>(null)

    const [success, setSuccess] =
        useState<string | null>(null)

    const [needsReload, setNeedsReload] =
        useState(false)

    // Prevent older requests from overwriting
    // the result of a newer reload request.
    const requestSequence = useRef(0)
    const [initialLoadedKey, setInitialLoadedKey] = useState<string | null>(null)
    const routeRequestKey = JSON.stringify([token, projectId, releaseId])
    const loading = requestLoading || initialLoadedKey !== routeRequestKey

    const editable =
        release?.status === 'DRAFT' ||
        release?.status === 'PLANNED'

    // ==========================================
    // LOAD LATEST RELEASE FROM BACKEND
    // ==========================================
    //
    // This is shared by:
    // 1. Initial page loading
    // 2. Reload Latest button
    //
    // It replaces the form with the latest
    // saved database values.
    // ==========================================

    const loadLatest = useCallback(
        async (manualReload: boolean) => {
            if (!validIds) {
                return
            }

            const requestId = ++requestSequence.current

            setLoading(true)
            setError(null)
            setSuccess(null)

            try {
                const latest = await api.getRelease(
                    projectId,
                    releaseId,
                )

                if (requestId !== requestSequence.current) {
                    return
                }

                // Update the actual saved release.
                setRelease(latest)

                // IMPORTANT FIX:
                // Replace all form fields with values
                // returned by the latest GET request.
                setForm(formFromRelease(latest))

                // A successful reload clears
                // any previous version conflict.
                setNeedsReload(false)

                if (manualReload) {
                    setSuccess(
                        'Latest release data loaded successfully. ' +
                        `Database version: ${latest.version}. ` +
                        'Unsaved changes have been discarded.',
                    )
                }
            } catch (caught) {
                if (requestId !== requestSequence.current) {
                    return
                }

                setError(
                    'Reload failed. ' +
                    getErrorMessage(caught),
                )

                // Keep the previous data in the form,
                // but prevent saving until reload succeeds.
                setNeedsReload(true)
            } finally {
                if (requestId === requestSequence.current) {
                    setLoading(false)
                }
            }
        },
        [api, projectId, releaseId, validIds],
    )

    // ==========================================
    // INITIAL PAGE LOAD
    // ==========================================

    useEffect(() => {
        if (!validIds) return
        const requestId = ++requestSequence.current

        async function loadInitialRelease() {
            try {
                const latest = await api.getRelease(projectId, releaseId)
                if (requestId !== requestSequence.current) return
                setRelease(latest)
                setForm(formFromRelease(latest))
                setError(null)
                setSuccess(null)
                setNeedsReload(false)
            } catch (caught) {
                if (requestId !== requestSequence.current) return
                setError('Reload failed. ' + getErrorMessage(caught))
                setNeedsReload(true)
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

    // ==========================================
    // RELOAD LATEST BUTTON HANDLER
    // ==========================================

    function handleReloadLatest() {
        if (loading || saving) {
            return
        }

        // Directly fetch the latest release.
        // No refresh counter is needed.
        void loadLatest(true)
    }

    // ==========================================
    // UPDATE A FORM FIELD
    // ==========================================

    function updateField(
        field: keyof ReleaseEditForm,
        value: string,
    ) {
        setForm((current) => ({
            ...current,
            [field]: value,
        }))

        setSuccess(null)
    }

    // ==========================================
    // SAVE CHANGES
    // ==========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (
            !validIds ||
            !canManage ||
            !editable ||
            !release ||
            loading ||
            saving
        ) {
            return
        }

        setError(null)
        setSuccess(null)

        if (needsReload) {
            setError(
                'Reload the latest release data before saving again.',
            )
            return
        }

        const name = form.name.trim()
        const versionLabel = form.versionLabel.trim()
        const description = form.description.trim()

        // ======================================
        // VALIDATE REQUIRED FIELDS
        // ======================================

        if (!name || !versionLabel) {
            setError(
                'Release name and version label are required.',
            )
            return
        }

        if (name.length > 150) {
            setError(
                'Release name cannot exceed 150 characters.',
            )
            return
        }

        if (versionLabel.length > 64) {
            setError(
                'Version label cannot exceed 64 characters.',
            )
            return
        }

        if (description.length > 10000) {
            setError(
                'Description cannot exceed 10000 characters.',
            )
            return
        }

        // ======================================
        // VALIDATE PLANNED DATE
        // ======================================

        if (
            release.status === 'PLANNED' &&
            !form.plannedDate
        ) {
            setError(
                'A PLANNED release requires a planned release date.',
            )
            return
        }

        let plannedReleaseAt: string | null = null

        const originalLocalDate = toLocalDateTime(
            release.plannedReleaseAt,
        )

        // Keep the precise original timestamp if
        // the date input was not modified.
        if (form.plannedDate === originalLocalDate) {
            plannedReleaseAt = release.plannedReleaseAt
        } else if (form.plannedDate) {
            const date = new Date(form.plannedDate)

            if (Number.isNaN(date.getTime())) {
                setError('Enter a valid release date.')
                return
            }

            if (date.getTime() <= Date.now()) {
                setError(
                    'Choose a future planned release date.',
                )
                return
            }

            plannedReleaseAt = date.toISOString()
        }

        // ======================================
        // REQUEST WITH OPTIMISTIC LOCKING
        // ======================================

        const request: UpdateReleaseRequest = {
            name,
            versionLabel,
            description: description || null,
            plannedReleaseAt,

            // Use the actual backend version.
            expectedVersion: release.version,
        }

        setSaving(true)

        try {
            const updated = await api.updateRelease(
                projectId,
                releaseId,
                request,
            )

            // Show the newly saved database values.
            setRelease(updated)
            setForm(formFromRelease(updated))

            setNeedsReload(false)

            setSuccess(
                'Release metadata saved successfully. ' +
                `Database version: ${updated.version}.`,
            )
        } catch (caught) {
            setError(getErrorMessage(caught))

            if (
                caught instanceof ReleaseApiError &&
                caught.status === 409
            ) {
                // Require an explicit reload to avoid
                // accidentally overwriting newer data.
                setNeedsReload(true)
            }
        } finally {
            setSaving(false)
        }
    }

    // ==========================================
    // INVALID URL
    // ==========================================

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

                    <strong>Edit Release</strong>
                </nav>

                {/* HEADER */}

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE MANAGEMENT
                        </p>

                        <h1>Edit Release</h1>

                        <p>
                            Edit release information and manage
                            saved database values.
                        </p>
                    </div>

                    {/* FIXED RELOAD BUTTON */}

                    <button
                        type="button"
                        className="release-secondary-button"
                        onClick={handleReloadLatest}
                        disabled={loading || saving}
                    >
                        {loading
                            ? 'Reloading...'
                            : 'Reload Latest'}
                    </button>
                </div>

                <p className="release-field-help">
                    Reload Latest fetches saved values from the
                    backend and discards unsaved form changes.
                </p>

                {/* LOADING */}

                {loading && (
                    <div className="releases-state">
                        Loading latest release information...
                    </div>
                )}

                {/* ERROR */}

                {error && (
                    <div
                        className="releases-error"
                        role="alert"
                    >
                        {error}

                        {needsReload && (
                            <p>
                                Click <strong>Reload Latest</strong> to
                                retrieve the current database version.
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

                {/* EDIT FORM */}

                {!loading && release && (
                    <section className="releases-panel release-action-panel">

                        {/* RELEASE INFORMATION */}

                        <div className="releases-panel-header">
                            <div>
                                <h2>{release.name}</h2>

                                <p>
                                    Project #{projectId}
                                    {' · '}
                                    Release #{releaseId}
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

                        {/* PERMISSION CHECK */}

                        {!canManage ? (
                            <p className="release-action-notice">
                                Only Project Managers and Administrators
                                can edit release metadata.
                            </p>
                        ) : !editable ? (
                            <p className="release-action-notice">
                                This release is {release.status.replaceAll(
                                    '_',
                                    ' ',
                                )}.

                                Only DRAFT and PLANNED releases
                                can be edited.
                            </p>
                        ) : (
                            <form
                                className="release-action-form"
                                onSubmit={handleSubmit}
                            >

                                {/* RELEASE NAME */}

                                <label htmlFor="edit-release-name">
                                    Release name
                                </label>

                                <input
                                    id="edit-release-name"
                                    type="text"
                                    value={form.name}
                                    onChange={(event) =>
                                        updateField(
                                            'name',
                                            event.target.value,
                                        )
                                    }
                                    maxLength={150}
                                    disabled={saving}
                                    required
                                />

                                {/* VERSION LABEL */}

                                <label htmlFor="edit-version-label">
                                    Version label
                                </label>

                                <input
                                    id="edit-version-label"
                                    type="text"
                                    value={form.versionLabel}
                                    onChange={(event) =>
                                        updateField(
                                            'versionLabel',
                                            event.target.value,
                                        )
                                    }
                                    maxLength={64}
                                    disabled={saving}
                                    required
                                />

                                <p className="release-field-help">
                                    Version labels must be unique
                                    within the project.
                                </p>

                                {/* DESCRIPTION */}

                                <label htmlFor="edit-description">
                                    Description
                                </label>

                                <textarea
                                    id="edit-description"
                                    value={form.description}
                                    onChange={(event) =>
                                        updateField(
                                            'description',
                                            event.target.value,
                                        )
                                    }
                                    maxLength={10000}
                                    rows={5}
                                    disabled={saving}
                                />

                                {/* PLANNED RELEASE DATE */}

                                <label htmlFor="edit-planned-date">
                                    Planned release date
                                </label>

                                <input
                                    id="edit-planned-date"
                                    type="datetime-local"
                                    value={form.plannedDate}
                                    onChange={(event) =>
                                        updateField(
                                            'plannedDate',
                                            event.target.value,
                                        )
                                    }
                                    disabled={saving}
                                    required={
                                        release.status === 'PLANNED'
                                    }
                                />

                                <p className="release-field-help">
                                    Enter dates in your local timezone.
                                    A planned date is required when
                                    the release status is PLANNED.
                                </p>

                                {/* CURRENT DATABASE VERSION */}

                                <div className="release-lifecycle-summary">
                                    <div>
                                        <span>Current status</span>

                                        <strong>
                                            {release.status.replaceAll(
                                                '_',
                                                ' ',
                                            )}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>Database version</span>

                                        <strong>
                                            {release.version}
                                        </strong>
                                    </div>
                                </div>

                                {/* SAVE ACTIONS */}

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
                                            saving ||
                                            loading ||
                                            needsReload
                                        }
                                    >
                                        {saving
                                            ? 'Saving Changes...'
                                            : needsReload
                                                ? 'Reload Required'
                                                : 'Save Changes'}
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
