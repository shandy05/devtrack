
import { useEffect, useState } from 'react'

import {
    Link,
    useLocation,
    useParams,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'
import { getProject } from '../../services/projectService'

import type {
    ProjectResponse,
} from '../../types/project'

import './projects.css'
import './projectDetails.css'

// ==========================================
// FORMAT PROJECT DATES
// ==========================================

function formatDate(value: string | null): string {
    if (!value) {
        return 'Not specified'
    }

    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(
        value,
    )

    if (match) {
        return `${match[3]}/${match[2]}/${match[1]}`
    }

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleString()
}

// ==========================================
// ERROR HANDLING
// ==========================================

function getErrorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load project details.'
}

// ==========================================
// PROJECT DETAILS PAGE
// ==========================================

export default function ProjectDetailsPage() {
    const { projectId: rawProjectId } =
        useParams<'projectId'>()

    const projectId = Number(rawProjectId)

    const validProjectId =
        Number.isSafeInteger(projectId) &&
        projectId > 0

    const { token, user } = useAuth()

    const location = useLocation()

    const navigationState = location.state as
        | { notice?: string }
        | null

    const successNotice = navigationState?.notice

    // ==========================================
    // STATE
    // ==========================================

    const [loadResult, setLoadResult] = useState<{
        requestKey: string
        project: ProjectResponse | null
        error: string | null
    } | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const requestKey = JSON.stringify([
        projectId, token, refreshKey,
    ])

    const currentResult = validProjectId && token &&
        loadResult?.requestKey === requestKey
        ? loadResult
        : null

    const project = currentResult?.project ?? null
    const error = currentResult?.error ?? null
    const loading = validProjectId && Boolean(token) &&
        currentResult === null

    // ==========================================
    // FETCH PROJECT DETAILS
    // ==========================================

    useEffect(() => {
        if (!validProjectId || !token) return

        const controller = new AbortController()

        void getProject(token, projectId, controller.signal)
            .then(result => {
                if (controller.signal.aborted) return

                setLoadResult({
                    requestKey,
                    project: result,
                    error: null,
                })
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setLoadResult({
                    requestKey,
                    project: null,
                    error: getErrorMessage(caught),
                })
            })

        return () => controller.abort()
    }, [token, projectId, validProjectId, requestKey])

    // ==========================================
        // PROJECT EDIT PERMISSIONS
    // ==========================================

    const isAdmin = user?.role === 'ADMIN'

    const isProjectCreator =
        project !== null &&
        user !== null &&
        user.id === project.createdById

    const canEdit =
        isAdmin ||
        (
            user?.role === 'PROJECT_MANAGER' &&
            isProjectCreator
        )

    // ==========================================
    // PROJECT METADATA
    // ==========================================

    const metadata = project
        ? [
            {
                label: 'Project ID',
                value: `#${project.id}`,
            },
            {
                label: 'Project Key',
                value: project.projectKey,
            },
            {
                label: 'Project Status',
                value: project.status.replaceAll('_', ' '),
            },
            {
                label: 'Created By',
                value: project.createdByName,
            },
            {
                label: 'Start Date',
                value: formatDate(project.startDate),
            },
            {
                label: 'Target End Date',
                value: formatDate(project.targetEndDate),
            },
            {
                label: 'Created At',
                value: formatDate(project.createdAt),
            },
            {
                label: 'Last Updated',
                value: formatDate(project.updatedAt),
            },
        ]
        : []

    // ==========================================
    // REFRESH PROJECT
    // ==========================================

    function handleRefresh(): void {
        setRefreshKey(value => value + 1)
    }

    // ==========================================
    // INVALID PROJECT ID
    // ==========================================

    if (!validProjectId) {
        return (
            <main className="projects-page">
                <div className="projects-container">
                    <h1>Invalid project ID</h1>

                    <Link to="/projects">
                        Return to My Projects
                    </Link>
                </div>
            </main>
        )
    }

    // ==========================================
    // PROJECT DETAILS UI
    // ==========================================

    return (
        <main className="projects-page">

            <div className="projects-container">

                {/* ==================================
                    BREADCRUMBS
                ================================== */}

                <nav className="projects-breadcrumbs">

                    <Link to="/dashboard">
                        Dashboard
                    </Link>

                    <span>/</span>

                    <Link to="/projects">
                        My Projects
                    </Link>

                    <span>/</span>

                    <strong>
                        Project #{projectId}
                    </strong>

                </nav>

                {/* ==================================
                    PAGE HEADER
                ================================== */}

                <header className="projects-heading">

                    <div>
                        <p className="projects-eyebrow">
                            PROJECT DETAILS
                        </p>

                        <h1>
                            {project?.name ??
                                `Project #${projectId}`}
                        </h1>

                        <p>
                            View your project's information,
                            status, ownership, and timeline.
                        </p>
                    </div>

                    <button
                        type="button"
                        className="projects-refresh"
                        disabled={loading}
                        onClick={handleRefresh}
                    >
                        {loading
                            ? 'Refreshing...'
                            : 'Refresh Project'}
                    </button>

                </header>

                {/* ==================================
                    SUCCESS NOTICE
                ================================== */}

                {successNotice && (
                    <div
                        className="project-create-notice"
                        role="status"
                    >
                        {successNotice}
                    </div>
                )}

                {/* ==================================
                    ACCOUNT INFORMATION
                ================================== */}

                <div className="projects-account">

                    <span>
                        Signed in as{' '}

                        <strong>
                            {user?.fullName ?? 'User'}
                        </strong>
                    </span>

                    <span>
                        Project #{projectId}
                    </span>

                </div>

                {/* ==================================
                    LOADING STATE
                ================================== */}

                {loading && (
                    <div
                        className="projects-state"
                        role="status"
                    >
                        Loading project details...
                    </div>
                )}

                {/* ==================================
                    ERROR STATE
                ================================== */}

                {!loading && error && (
                    <div
                        className="projects-error"
                        role="alert"
                    >

                        <strong>
                            Unable to load project
                        </strong>

                        <p>{error}</p>

                        <button
                            type="button"
                            onClick={handleRefresh}
                        >
                            Try Again
                        </button>

                    </div>
                )}

                {/* ==================================
                    PROJECT INFORMATION
                ================================== */}

                {!loading && !error && project && (

                    <section className="project-detail-panel">

                        {/* PROJECT TITLE AND STATUS */}

                        <div className="project-detail-heading">

                            <div>
                                <p className="projects-eyebrow">
                                    PROJECT INFORMATION
                                </p>

                                <h2>
                                    {project.name}
                                </h2>

                                <span className="project-key">
                                    {project.projectKey}
                                </span>
                            </div>

                            <div className="project-card-actions">

                                <span className="project-status">
                                    {project.status.replaceAll(
                                        '_',
                                        ' ',
                                    )}
                                </span>

                                {canEdit && (
                                    <Link
                                        className="project-view-link"
                                        to={`/projects/${project.id}/edit`}
                                    >
                                        Edit Project
                                    </Link>
                                )}

                            </div>

                        </div>

                        {/* PROJECT METADATA */}

                        <div className="project-detail-grid">

                            {metadata.map(item => (
                                <div key={item.label}>

                                    <span>
                                        {item.label}
                                    </span>

                                    <strong>
                                        {item.value}
                                    </strong>

                                </div>
                            ))}

                        </div>

                        {/* PROJECT DESCRIPTION */}

                        <div className="project-detail-description">

                            <span>
                                Description
                            </span>

                            <p>
                                {project.description ||
                                    'No description provided.'}
                            </p>

                        </div>

                    </section>
                )}

                {/* ==================================
                    FOOTER
                ================================== */}

                <p className="projects-footer">
                    DevTrack — Project Details
                </p>

            </div>

        </main>
    )
}
