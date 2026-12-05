
import { useEffect, useState } from 'react'

import {
    Link,
    Navigate,
    useSearchParams,
} from 'react-router'

import { useAuth } from '../features/auth/AuthContext'

import {
    getDashboardStats,
} from '../services/dashboardService'

import type {
    DashboardProjectSummary,
    DashboardStatsResponse,
} from '../services/dashboardService'

import DefectsWorkspaceView from '../features/defects/DefectsWorkspaceView'

import './dashboardWorkspace.css'

// ==========================================
// DASHBOARD VIEWS
// ==========================================

type DashboardView =
    | 'overview'
    | 'projects'
    | 'defects'
    | 'releases'
    | 'members'
    | 'activity'
    | 'comments'
    | 'readiness'

interface ViewInfo {
    title: string
    description: string
    instruction: string
    action: string
}

const viewDetails: Record<DashboardView, ViewInfo> = {
    overview: {
        title: 'Workspace Overview',
        description:
            'Monitor project progress, defects, and releases.',
        instruction: '',
        action: 'Open Project',
    },

    projects: {
        title: 'Projects',
        description:
            'Access and manage your DevTrack projects.',
        instruction:
            'Select a project to manage its details.',
        action: 'Open Project',
    },

    defects: {
        title: 'Defect Management',
        description:
            'Create, assign, investigate, and resolve defects.',
        instruction: '',
        action: '',
    },

    releases: {
        title: 'Release Management',
        description:
            'Manage releases and linked defects.',
        instruction:
            'Select a project to open Release Management.',
        action: 'Manage Releases',
    },

    members: {
        title: 'Project Members',
        description:
            'Manage project access and responsibilities.',
        instruction:
            'Select a project to manage its members.',
        action: 'Manage Members',
    },

    activity: {
        title: 'Activity History',
        description:
            'Review changes throughout defect lifecycles.',
        instruction:
            'Select a project and open a defect to review its activity.',
        action: 'View Project',
    },

    comments: {
        title: 'Defect Comments',
        description:
            'Collaborate with teammates on defects.',
        instruction:
            'Select a project and open a defect to read or post comments.',
        action: 'View Project',
    },

    readiness: {
        title: 'Release Readiness',
        description:
            'Review release quality and blocking defects.',
        instruction:
            'Select a project to inspect release readiness.',
        action: 'View Releases',
    },
}

function isDashboardView(
    value: string,
): value is DashboardView {
    return Object.prototype.hasOwnProperty.call(
        viewDetails,
        value,
    )
}

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function getMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load dashboard statistics.'
}

// ==========================================
// DASHBOARD METRICS
// ==========================================

function DashboardMetrics({
    stats,
    showAssigned,
}: {
    stats: DashboardStatsResponse
    showAssigned: boolean
}) {
    const metrics = [
        {
            label: 'Total Projects',
            value: stats.totalProjects,
            note: 'Accessible projects',
        },
        {
            label: 'Total Defects',
            value: stats.totalDefects,
            note: 'Reported defects',
        },
        {
            label: 'Open Defects',
            value: stats.openDefects,
            note: 'Not closed or rejected',
        },
        {
            label: 'Total Releases',
            value: stats.totalReleases,
            note: 'Project releases',
        },
    ]

    // This metric is Developer-only.
    // Project Managers never see it.

    if (showAssigned) {
        metrics.push({
            label: 'Assigned to Me',
            value: stats.assignedToMe,
            note: 'My defect assignments',
        })
    }

    return (
        <div className="dt-workspace-metrics">
            {metrics.map(metric => (
                <article
                    key={metric.label}
                    className="dt-workspace-metric"
                >
                    <span>{metric.label}</span>

                    <strong>
                        {metric.value.toLocaleString()}
                    </strong>

                    <small>{metric.note}</small>
                </article>
            ))}
        </div>
    )
}

// ==========================================
// DEFECT DISTRIBUTION
// ==========================================

function DefectStatusSummary({
    stats,
}: {
    stats: DashboardStatsResponse
}) {
    const entries = Object.entries(
        stats.defectsByStatus,
    )

    const maxCount = Math.max(
        1,
        ...entries.map(([, count]) => count),
    )

    return (
        <section className="dt-workspace-card">
            <h2>Defect Status Distribution</h2>

            <p>
                Defects across accessible projects.
            </p>

            <div className="dt-workspace-status-list">
                {entries.length === 0 && (
                    <p>No defect statistics available.</p>
                )}

                {entries.map(([status, count]) => (
                    <div
                        key={status}
                        className="dt-workspace-status-item"
                    >
                        <div className="dt-workspace-status-heading">
                            <span>{readable(status)}</span>

                            <strong>{count}</strong>
                        </div>

                        <div className="dt-workspace-track">
                            <div
                                className="dt-workspace-track-fill"
                                style={{
                                    width: `${(count / maxCount) * 100
                                        }%`,
                                }}
                            />
                        </div>
                    </div>
                ))}
            </div>
        </section>
    )
}

// ==========================================
// PROJECT DIRECTORY
// ==========================================

function ProjectDirectory({
    projects,
    actionLabel,
    view,
}: {
    projects: DashboardProjectSummary[]
    actionLabel: string
    view: DashboardView
}) {
    function projectHref(
        projectId: number,
    ): string {
        switch (view) {
            case 'defects':
            case 'activity':
            case 'comments':
                return `/projects/${projectId}/defects`

            case 'releases':
            case 'readiness':
                return `/projects/${projectId}/releases`

            case 'members':
                return `/projects/${projectId}/members`

            default:
                return `/projects/${projectId}`
        }
    }

    return (
        <section className="dt-workspace-card">
            <div className="dt-workspace-card-top">
                <div>
                    <h2>Project Workspaces</h2>

                    <p>
                        Select a project to continue.
                    </p>
                </div>

                <Link
                    to="/projects"
                    className="dt-workspace-link"
                >
                    All Projects
                </Link>
            </div>

            {projects.length === 0 ? (
                <p className="dt-workspace-empty">
                    No accessible projects found.
                </p>
            ) : (
                <div className="dt-workspace-projects">
                    {projects.map(project => (
                        <article
                            key={project.id}
                            className="dt-workspace-project"
                        >
                            <div className="dt-workspace-project-info">
                                <strong>
                                    {project.name}
                                </strong>

                                <span>
                                    {project.projectKey}
                                    {' · '}
                                    {readable(project.status)}
                                </span>

                                <small>
                                    {project.totalDefects}
                                    {' '}defects
                                    {' · '}
                                    {project.openDefects}
                                    {' '}open
                                    {' · '}
                                    {project.totalReleases}
                                    {' '}releases
                                </small>
                            </div>

                            <Link
                                to={projectHref(project.id)}
                                className="dt-workspace-link"
                            >
                                {actionLabel}
                            </Link>
                        </article>
                    ))}
                </div>
            )}
        </section>
    )
}

// ==========================================
// MAIN DASHBOARD
// ==========================================

export default function DashboardPage() {
    const { user, token } = useAuth()

    const [searchParams] = useSearchParams()

    const requestedView =
        searchParams.get('view') ?? 'overview'

    const activeView: DashboardView =
        isDashboardView(requestedView)
            ? requestedView
            : 'overview'

    const details = viewDetails[activeView]

    const [stats, setStats] =
        useState<DashboardStatsResponse | null>(null)

    const [completedStatsKey, setCompletedStatsKey] = useState<string | null>(null)

    const [error, setError] =
        useState<string | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const userId = user?.id
    const statsRequestKey = JSON.stringify([token, userId, refreshKey])
    const loading = Boolean(token) && userId != null && completedStatsKey !== statsRequestKey

    // ==========================================
    // LOAD DASHBOARD DATA
    // ==========================================

    useEffect(() => {
        if (!token || userId == null) {
            return
        }

        const controller = new AbortController()


        void getDashboardStats(
            token,
            controller.signal,
        )
            .then(result => {
                if (!controller.signal.aborted) {
                    setStats(result)
                    setError(null)
                }
            })
            .catch(caught => {
                if (!controller.signal.aborted) {
                    setStats(null)
                    setError(getMessage(caught))
                }
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setCompletedStatsKey(statsRequestKey)
                }
            })

        return () => controller.abort()
    }, [
        token,
        userId,
        refreshKey,
        statsRequestKey,
    ])

    if (!user) {
        return null
    }

    // ==========================================
    // BLOCK LEGACY ASSIGNED DASHBOARD VIEW
    // ==========================================

    if (requestedView === 'assigned') {
        return (
            <Navigate
                to={
                    user.role === 'DEVELOPER'
                        ? '/assigned-to-me'
                        : '/dashboard'
                }
                replace
            />
        )
    }

    // Only Developers may see personal
    // assignment statistics.

    const showAssigned =
        user.role === 'DEVELOPER'

    return (
        <main className="dt-dashboard-workspace">

            {/* HEADER */}

            <header className="dt-workspace-page-header">
                <div>
                    <p className="dt-workspace-eyebrow">
                        DEVTRACK WORKSPACE
                    </p>

                    <h1>{details.title}</h1>

                    <p>{details.description}</p>
                </div>

                <button
                    type="button"
                    className="dt-workspace-refresh"
                    disabled={loading}
                    onClick={() =>
                        setRefreshKey(value => value + 1)
                    }
                >
                    {loading
                        ? 'Loading...'
                        : 'Refresh Data'}
                </button>
            </header>

            {/* WELCOME */}

            {activeView === 'overview' && (
                <div className="dt-workspace-welcome">
                    Welcome back,{' '}

                    <strong>
                        {user.fullName}
                    </strong>

                    <span>
                        {readable(user.role)}
                    </span>
                </div>
            )}

            {/* LOADING */}

            {loading && (
                <div
                    className="dt-workspace-message"
                    role="status"
                >
                    Loading dashboard statistics...
                </div>
            )}

            {/* ERROR */}

            {!loading && error && (
                <div
                    className="dt-workspace-error"
                    role="alert"
                >
                    <strong>
                        Unable to load dashboard data
                    </strong>

                    <p>{error}</p>

                    <button
                        type="button"
                        className="dt-workspace-refresh"
                        onClick={() =>
                            setRefreshKey(value => value + 1)
                        }
                    >
                        Try Again
                    </button>
                </div>
            )}

            {/* MAIN CONTENT */}

            {!loading && !error && stats && (
                <>
                    {activeView === 'overview' && (
                        <>
                            <DashboardMetrics
                                stats={stats}
                                showAssigned={showAssigned}
                            />

                            <div className="dt-workspace-columns">
                                <DefectStatusSummary
                                    stats={stats}
                                />

                                <ProjectDirectory
                                    projects={stats.projects}
                                    actionLabel="Open Project"
                                    view="overview"
                                />
                            </div>
                        </>
                    )}

                    {activeView === 'defects' && (
                        <DefectsWorkspaceView
                            projects={stats.projects}
                            token={token}
                            currentUserId={user.id}
                            platformRole={user.role}
                        />
                    )}

                    {activeView !== 'overview' &&
                        activeView !== 'defects' && (
                            <>
                                <div className="dt-workspace-info">
                                    <h2>{details.title}</h2>

                                    <p>
                                        {details.instruction}
                                    </p>
                                </div>

                                {activeView === 'releases' && (
                                    <div className="dt-workspace-highlight">
                                        <span>
                                            Total Releases
                                        </span>

                                        <strong>
                                            {stats.totalReleases}
                                        </strong>
                                    </div>
                                )}

                                <ProjectDirectory
                                    projects={stats.projects}
                                    actionLabel={details.action}
                                    view={activeView}
                                />
                            </>
                        )}
                </>
            )}
        </main>
    )
}
