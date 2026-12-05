
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import {
    Link,
    useLocation,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import {
    getProjects,
} from '../../services/projectService'

import type {
    ProjectResponse,
} from '../../types/project'

import './projects.css'
import './projectDetails.css'

// ==========================================
// FORMAT DATE
// ==========================================

function formatDate(
    value: string | null,
): string {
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
        : date.toLocaleDateString()
}

// ==========================================
// ERROR HANDLING
// ==========================================

function errorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load projects'
}

// ==========================================
// PROJECT DIRECTORY
// ==========================================

export default function ProjectsPage() {
    const { token, user } = useAuth()
    const location = useLocation()

    const canCreate =
        user?.role === 'ADMIN' ||
        user?.role === 'PROJECT_MANAGER'

    const navigationState = location.state as
        | { notice?: string }
        | null

    const successNotice = navigationState?.notice

    const [projects, setProjects] =
        useState<ProjectResponse[]>([])

    const [search, setSearch] = useState('')
    const [loading, setLoading] = useState(true)

    const [error, setError] =
        useState<string | null>(null)

    const [refreshKey, setRefreshKey] =
        useState(0)

    // ==========================================
    // LOAD PROJECTS
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()

        async function loadProjects() {
            setLoading(true)
            setError(null)

            try {
                const result = await getProjects(
                    token,
                    controller.signal,
                )

                if (!controller.signal.aborted) {
                    setProjects(result)
                }
            } catch (caught) {
                if (!controller.signal.aborted) {
                    setProjects([])
                    setError(errorMessage(caught))
                }
            } finally {
                if (!controller.signal.aborted) {
                    setLoading(false)
                }
            }
        }

        void loadProjects()

        return () => controller.abort()
    }, [token, refreshKey])

    // ==========================================
    // FILTER PROJECTS
    // ==========================================

    const filteredProjects = useMemo(() => {
        const query = search.trim().toLowerCase()

        if (!query) {
            return projects
        }

        return projects.filter((project) =>
            [
                project.name,
                project.projectKey,
                project.description ?? '',
                project.status,
            ]
                .join(' ')
                .toLowerCase()
                .includes(query),
        )
    }, [projects, search])

    function handleRefresh() {
        setRefreshKey((value) => value + 1)
    }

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

                    <strong>Projects</strong>
                </nav>

                {/* HEADER */}

                <header className="projects-heading">
                    <div>
                        <p className="projects-eyebrow">
                            PROJECT MANAGEMENT
                        </p>

                        <h1>My Projects</h1>

                        <p>
                            Browse projects and access their
                            workspaces.
                        </p>
                    </div>

                    <div className="release-header-actions">
                        <button
                            type="button"
                            className="projects-refresh"
                            disabled={loading}
                            onClick={handleRefresh}
                        >
                            {loading
                                ? 'Loading...'
                                : 'Refresh'}
                        </button>

                        {canCreate && (
                            <Link
                                className="project-open-link"
                                to="/projects/create"
                            >
                                + Create Project
                            </Link>
                        )}
                    </div>
                </header>

                {/* SUCCESS MESSAGE */}

                {successNotice && (
                    <div
                        className="project-create-notice"
                        role="status"
                    >
                        {successNotice}
                    </div>
                )}

                {/* ACCOUNT */}

                <div className="projects-account">
                    <span>
                        Signed in as{' '}
                        <strong>
                            {user?.fullName ?? 'User'}
                        </strong>
                    </span>

                    <span>
                        {user?.role.replaceAll('_', ' ')}
                    </span>
                </div>

                {/* SEARCH */}

                <section className="projects-toolbar">
                    <div className="projects-search">
                        <label htmlFor="project-search">
                            Search projects
                        </label>

                        <input
                            id="project-search"
                            type="search"
                            value={search}
                            placeholder="Search by name, key, or status..."
                            onChange={(event) =>
                                setSearch(event.target.value)
                            }
                        />
                    </div>

                    <span className="projects-count">
                        {!loading && !error
                            ? `${filteredProjects.length} of ${projects.length} projects`
                            : 'Project directory'}
                    </span>
                </section>

                {/* LOADING */}

                {loading && (
                    <div
                        className="projects-state"
                        role="status"
                    >
                        Loading your projects...
                    </div>
                )}

                {/* ERROR */}

                {!loading && error && (
                    <div
                        className="projects-error"
                        role="alert"
                    >
                        <strong>
                            Unable to load projects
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

                {/* EMPTY LIST */}

                {!loading &&
                    !error &&
                    projects.length === 0 && (
                        <div className="projects-state">
                            <h2>No projects available</h2>

                            <p>
                                You are not currently assigned
                                to any accessible projects.
                            </p>
                        </div>
                    )}

                {/* NO SEARCH RESULTS */}

                {!loading &&
                    !error &&
                    projects.length > 0 &&
                    filteredProjects.length === 0 && (
                        <div className="projects-state">
                            <h2>No matching projects</h2>

                            <p>
                                Try another project name or key.
                            </p>
                        </div>
                    )}

                {/* PROJECT CARDS */}

                {!loading &&
                    !error &&
                    filteredProjects.length > 0 && (
                        <div className="projects-grid">
                            {filteredProjects.map((project) => (
                                <article
                                    className="project-card"
                                    key={project.id}
                                >
                                    <div className="project-card-header">
                                        <span className="project-key">
                                            {project.projectKey}
                                        </span>

                                        <span className="project-status">
                                            {project.status.replaceAll(
                                                '_',
                                                ' ',
                                            )}
                                        </span>
                                    </div>

                                    <h2>{project.name}</h2>

                                    <p className="project-description">
                                        {project.description ||
                                            'No description provided.'}
                                    </p>

                                    <div className="project-metadata">
                                        <div>
                                            <span>Project ID</span>

                                            <strong>
                                                #{project.id}
                                            </strong>
                                        </div>

                                        <div>
                                            <span>Created by</span>

                                            <strong>
                                                {project.createdByName}
                                            </strong>
                                        </div>

                                        <div>
                                            <span>Start date</span>

                                            <strong>
                                                {formatDate(project.startDate)}
                                            </strong>
                                        </div>

                                        <div>
                                            <span>Target end date</span>

                                            <strong>
                                                {formatDate(
                                                    project.targetEndDate,
                                                )}
                                            </strong>
                                        </div>
                                    </div>

                                    {/* PROJECT ACTIONS */}

                                    <div className="project-card-actions">

                                        <Link
                                            className="project-view-link"
                                            to={`/projects/${project.id}`}
                                        >
                                            View Project
                                        </Link>

                                        <Link
                                            className="project-open-link"
                                            to={
                                                `/projects/${project.id}/releases`
                                            }
                                        >
                                            Open Releases
                                        </Link>

                                    </div>
                                </article>
                            ))}
                        </div>
                    )}

                <p className="projects-footer">
                    DevTrack — Defect & Release Management
                </p>
            </div>
        </main>
    )
}
