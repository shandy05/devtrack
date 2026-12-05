
import {
    useEffect,
    useState,
} from 'react'

import type {
    FormEvent,
} from 'react'

import {
    Link,
    useNavigate,
    useParams,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import {
    getProject,
    updateProject,
    ProjectApiError,
} from '../../services/projectService'

import type {
    ProjectResponse,
    ProjectUpdateRequest,
} from '../../types/project'

import './projects.css'
import './projectEdit.css'

// ==========================================
// ERROR MESSAGE
// ==========================================

function getErrorMessage(
    error: unknown,
): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred.'
}

// ==========================================
// PROJECT EDIT PAGE
// ==========================================

export default function ProjectEditPage() {
    const navigate = useNavigate()

    const { projectId: rawProjectId } =
        useParams<'projectId'>()

    const projectId = Number(rawProjectId)

    const validProjectId =
        Number.isSafeInteger(projectId) &&
        projectId > 0

    const { token, user } = useAuth()

    // ==========================================
    // PROJECT DATA
    // ==========================================

    const [project, setProject] =
        useState<ProjectResponse | null>(null)

    const [loading, setLoading] =
        useState(true)

    const [loadError, setLoadError] =
        useState<string | null>(null)

    const [refreshKey, setRefreshKey] =
        useState(0)

    // ==========================================
    // EDITABLE FORM STATE
    // ==========================================

    const [name, setName] = useState('')
    const [description, setDescription] =
        useState('')

    const [startDate, setStartDate] =
        useState('')

    const [targetEndDate, setTargetEndDate] =
        useState('')

    const [saving, setSaving] =
        useState(false)

    const [saveError, setSaveError] =
        useState<string | null>(null)

    // ==========================================
    // LOAD CURRENT PROJECT DATA
    // ==========================================

    useEffect(() => {
        if (!validProjectId) {
            return
        }

        const controller = new AbortController()

        async function loadProject() {
            setLoading(true)
            setLoadError(null)
            setSaveError(null)
            setProject(null)

            try {
                const result = await getProject(
                    token,
                    projectId,
                    controller.signal,
                )

                if (controller.signal.aborted) {
                    return
                }

                setProject(result)

                // Prepopulate all editable fields.

                setName(result.name)
                setDescription(result.description ?? '')
                setStartDate(result.startDate ?? '')
                setTargetEndDate(
                    result.targetEndDate ?? '',
                )
            } catch (caught) {
                if (!controller.signal.aborted) {
                    setLoadError(
                        getErrorMessage(caught),
                    )
                }
            } finally {
                if (!controller.signal.aborted) {
                    setLoading(false)
                }
            }
        }

        void loadProject()

        return () => {
            controller.abort()
        }
    }, [
        token,
        projectId,
        validProjectId,
        refreshKey,
    ])

    // ==========================================
    // AUTHORIZATION
    // ==========================================

    const isAdmin = user?.role === 'ADMIN'

    const isCreator =
        project !== null &&
        user !== null &&
        user !== undefined &&
        Number(user.id) === project.createdById

    const canEdit =
        isAdmin ||
        (
            user?.role === 'PROJECT_MANAGER' &&
            isCreator
        )

    // ==========================================
    // FORM SUBMISSION
    // ==========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (
            saving ||
            !canEdit ||
            !project ||
            !validProjectId
        ) {
            return
        }

        setSaveError(null)

        const cleanName = name.trim()
        const cleanDescription =
            description.trim()

        // ========================================
        // FRONTEND VALIDATION
        // ========================================

        if (
            cleanName.length < 3 ||
            cleanName.length > 150
        ) {
            setSaveError(
                'Project name must contain 3–150 characters.',
            )
            return
        }

        if (cleanDescription.length > 2000) {
            setSaveError(
                'Description cannot exceed 2000 characters.',
            )
            return
        }

        if (
            startDate &&
            targetEndDate &&
            targetEndDate < startDate
        ) {
            setSaveError(
                'Target end date cannot be earlier than the start date.',
            )
            return
        }

        const payload: ProjectUpdateRequest = {
            name: cleanName,
            description: cleanDescription || null,
            startDate: startDate || null,
            targetEndDate: targetEndDate || null,
        }

        // ========================================
        // SEND PUT REQUEST
        // ========================================

        setSaving(true)

        try {
            const updatedProject = await updateProject(
                token,
                projectId,
                payload,
            )

            navigate(
                `/projects/${projectId}`,
                {
                    replace: true,
                    state: {
                        notice:
                            `Project "${updatedProject.name}" updated successfully.`,
                    },
                },
            )
        } catch (caught) {
            if (caught instanceof ProjectApiError) {
                switch (caught.status) {
                    case 400:
                        setSaveError(
                            'Invalid project information. Check the name, description, and dates.',
                        )
                        break

                    case 401:
                        setSaveError(
                            'Your session has expired. Please sign in again.',
                        )
                        break

                    case 403:
                        setSaveError(
                            'You no longer have permission to edit this project.',
                        )
                        break

                    case 404:
                        setSaveError(
                            'Project not found or access is unavailable.',
                        )
                        break

                    default:
                        setSaveError(caught.message)
                }
            } else {
                setSaveError(
                    getErrorMessage(caught),
                )
            }
        } finally {
            setSaving(false)
        }
    }

    // ==========================================
    // INVALID ID
    // ==========================================

    if (!validProjectId) {
        return (
            <main className="projects-page">
                <div className="projects-container">
                    <h1>Invalid project ID</h1>

                    <Link to="/projects">
                        Return to Projects
                    </Link>
                </div>
            </main>
        )
    }

    const detailsPath =
        `/projects/${projectId}`

    // ==========================================
    // PAGE
    // ==========================================

    return (
        <main className="projects-page">
            <div className="projects-container">

                {/* BREADCRUMBS */}

                <nav className="projects-breadcrumbs">
                    <Link to="/dashboard">
                        Dashboard
                    </Link>

                    <span>/</span>

                    <Link to="/projects">
                        Projects
                    </Link>

                    <span>/</span>

                    <Link to={detailsPath}>
                        Project #{projectId}
                    </Link>

                    <span>/</span>

                    <strong>Edit Project</strong>
                </nav>

                {/* HEADER */}

                <header className="projects-heading">
                    <div>
                        <p className="projects-eyebrow">
                            PROJECT MANAGEMENT
                        </p>

                        <h1>Edit Project</h1>

                        <p>
                            Update project metadata without
                            changing its key, status, or creator.
                        </p>
                    </div>
                </header>

                {/* LOADING */}

                {loading && (
                    <div
                        className="projects-state"
                        role="status"
                    >
                        Loading project information...
                    </div>
                )}

                {/* LOAD ERROR */}

                {!loading && loadError && (
                    <section
                        className="projects-error"
                        role="alert"
                    >
                        <strong>
                            Unable to load project
                        </strong>

                        <p>{loadError}</p>

                        <button
                            type="button"
                            onClick={() =>
                                setRefreshKey(
                                    (value) => value + 1,
                                )
                            }
                        >
                            Try Again
                        </button>
                    </section>
                )}

                {/* UNAUTHORIZED USER */}

                {!loading &&
                    !loadError &&
                    project &&
                    !canEdit && (
                        <section className="projects-state">
                            <h2>Access Restricted</h2>

                            <p>
                                Only administrators and the
                                original project creator with the
                                Project Manager role can edit
                                this project's metadata.
                            </p>

                            <Link to={detailsPath}>
                                Return to Project Details
                            </Link>
                        </section>
                    )}

                {/* EDIT FORM */}

                {!loading &&
                    !loadError &&
                    project &&
                    canEdit && (
                        <section className="project-edit-panel">

                            <div className="project-edit-panel-header">
                                <div>
                                    <h2>{project.name}</h2>

                                    <p>
                                        Update the fields below
                                        and save your changes.
                                    </p>
                                </div>

                                <span className="project-key">
                                    {project.projectKey}
                                </span>
                            </div>

                            {/* READ-ONLY METADATA */}

                            <div className="project-edit-readonly">
                                <div>
                                    <span>Project ID</span>

                                    <strong>
                                        #{project.id}
                                    </strong>
                                </div>

                                <div>
                                    <span>Project Key</span>

                                    <strong>
                                        {project.projectKey}
                                    </strong>
                                </div>

                                <div>
                                    <span>Status</span>

                                    <strong>
                                        {project.status.replaceAll(
                                            '_',
                                            ' ',
                                        )}
                                    </strong>
                                </div>
                            </div>

                            {/* EDITABLE FIELDS */}

                            <form
                                className="project-edit-form"
                                onSubmit={handleSubmit}
                                noValidate
                            >

                                <label htmlFor="edit-project-name">
                                    Project name *
                                </label>

                                <input
                                    id="edit-project-name"
                                    type="text"
                                    value={name}
                                    onChange={(event) =>
                                        setName(event.target.value)
                                    }
                                    maxLength={150}
                                    disabled={saving}
                                    required
                                />

                                <p className="project-edit-help">
                                    Required, 3–150 characters.
                                </p>

                                <label htmlFor="edit-project-description">
                                    Description
                                </label>

                                <textarea
                                    id="edit-project-description"
                                    value={description}
                                    onChange={(event) =>
                                        setDescription(
                                            event.target.value,
                                        )
                                    }
                                    maxLength={2000}
                                    rows={5}
                                    disabled={saving}
                                />

                                <p className="project-edit-help">
                                    Optional, up to 2,000 characters.
                                </p>

                                <div className="project-edit-dates">
                                    <div>
                                        <label htmlFor="edit-project-start">
                                            Start date
                                        </label>

                                        <input
                                            id="edit-project-start"
                                            type="date"
                                            value={startDate}
                                            onChange={(event) =>
                                                setStartDate(
                                                    event.target.value,
                                                )
                                            }
                                            disabled={saving}
                                        />
                                    </div>

                                    <div>
                                        <label htmlFor="edit-project-end">
                                            Target end date
                                        </label>

                                        <input
                                            id="edit-project-end"
                                            type="date"
                                            value={targetEndDate}
                                            onChange={(event) =>
                                                setTargetEndDate(
                                                    event.target.value,
                                                )
                                            }
                                            disabled={saving}
                                        />
                                    </div>
                                </div>

                                <p className="project-edit-help">
                                    Both dates are optional.
                                    The target end date must not
                                    precede the start date.
                                </p>

                                {/* SAVE ERROR */}

                                {saveError && (
                                    <div
                                        className="project-edit-error"
                                        role="alert"
                                    >
                                        {saveError}
                                    </div>
                                )}

                                {/* ACTIONS */}

                                <div className="project-edit-actions">
                                    <button
                                        type="button"
                                        className="project-edit-reload"
                                        disabled={saving}
                                        onClick={() =>
                                            setRefreshKey(
                                                (value) => value + 1,
                                            )
                                        }
                                    >
                                        Reload Latest
                                    </button>

                                    <Link
                                        className="project-edit-cancel"
                                        to={detailsPath}
                                        aria-disabled={saving}
                                        onClick={(event) => {
                                            if (saving) {
                                                event.preventDefault()
                                            }
                                        }}
                                    >
                                        Cancel
                                    </Link>

                                    <button
                                        type="submit"
                                        className="project-edit-submit"
                                        disabled={saving}
                                    >
                                        {saving
                                            ? 'Saving Changes...'
                                            : 'Save Changes'}
                                    </button>
                                </div>
                            </form>
                        </section>
                    )}

                <p className="projects-footer">
                    DevTrack — Project Metadata Editing
                </p>
            </div>
        </main>
    )
}
