
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import type {
    ComponentType,
} from 'react'

import {
    ArrowUpRight,
    Bug,
    CheckCircle2,
    ClipboardCheck,
    Clock3,
    FolderKanban,
    PackageCheck,
    RefreshCw,
    RotateCcw,
    Search,
} from 'lucide-react'

import {
    Link,
    Navigate,
    useLocation,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import type {
    ProjectResponse,
} from '../../types/project'

import './testerDashboard.css'

// ==========================================
// TYPES
// ==========================================

type TesterView =
    | 'overview'
    | 'defects'
    | 'releases'

type DefectStatus =
    | 'RESOLVED'
    | 'VERIFIED'
    | 'REOPENED'
    | 'CLOSED'

type StatusCounts = Record<
    DefectStatus,
    number
>

interface DefectCountResponse {
    totalElements: number
}

interface MetricConfig {
    status: DefectStatus
    title: string
    description: string
    className: string
    Icon: ComponentType<{
        size?: number
    }>
}

// ==========================================
// CONFIGURATION
// ==========================================

const STATUS_VALUES: DefectStatus[] = [
    'RESOLVED',
    'VERIFIED',
    'REOPENED',
    'CLOSED',
]

const METRICS: MetricConfig[] = [
    {
        status: 'RESOLVED',
        title: 'Awaiting Verification',
        description: 'Resolved fixes ready for testing',
        className: 'resolved',
        Icon: Clock3,
    },
    {
        status: 'VERIFIED',
        title: 'Verified Fixes',
        description: 'Passed testing, awaiting closure',
        className: 'verified',
        Icon: CheckCircle2,
    },
    {
        status: 'REOPENED',
        title: 'Reopened Defects',
        description: 'Fixes requiring further development',
        className: 'reopened',
        Icon: RotateCcw,
    },
    {
        status: 'CLOSED',
        title: 'Closed Defects',
        description: 'Completed defect workflows',
        className: 'closed',
        Icon: ClipboardCheck,
    },
]

const EMPTY_COUNTS: StatusCounts = {
    RESOLVED: 0,
    VERIFIED: 0,
    REOPENED: 0,
    CLOSED: 0,
}

// ==========================================
// HELPERS
// ==========================================

function getView(search: string): TesterView {
    const value = new URLSearchParams(
        search,
    ).get('view')

    if (
        value === 'defects' ||
        value === 'releases'
    ) {
        return value
    }

    return 'overview'
}

function formatStatus(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string): string {
    const date = new Date(value)

    if (Number.isNaN(date.getTime())) {
        return 'Not available'
    }

    return date.toLocaleDateString('en-IN', {
        day: 'numeric',
        month: 'short',
        year: 'numeric',
    })
}

function getErrorMessage(
    error: unknown,
): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred.'
}

// ==========================================
// API HELPERS
// ==========================================

async function requireSuccess(
    response: Response,
): Promise<void> {
    if (response.ok) {
        return
    }

    if (response.status === 401) {
        throw new Error(
            'Your session has expired. Sign in again.',
        )
    }

    if (response.status === 403) {
        throw new Error(
            'You do not have permission to view this data.',
        )
    }

    if (response.status === 404) {
        throw new Error(
            'A project is no longer available to your account.',
        )
    }

    throw new Error(
        `Server request failed (HTTP ${response.status}).`,
    )
}

function authHeaders(token: string) {
    return {
        Accept: 'application/json',
        Authorization: `Bearer ${token}`,
    }
}

// ==========================================
// GET ACCESSIBLE PROJECTS
// ==========================================

async function fetchProjects(
    token: string,
    signal: AbortSignal,
): Promise<ProjectResponse[]> {
    const response = await fetch(
        '/api/projects',
        {
            method: 'GET',
            headers: authHeaders(token),
            signal,
        },
    )

    await requireSuccess(response)

    const data: unknown =
        await response.json()

    if (!Array.isArray(data)) {
        throw new Error(
            'Invalid projects response.',
        )
    }

    return data as ProjectResponse[]
}

// ==========================================
// GET COUNT FOR ONE STATUS
// ==========================================

async function fetchDefectCount(
    token: string,
    projectId: number,
    status: DefectStatus,
    signal: AbortSignal,
): Promise<number> {
    const params = new URLSearchParams({
        status,
        page: '0',
        size: '1',
    })

    const response = await fetch(
        `/api/projects/${projectId}/defects?${params.toString()}`,
        {
            method: 'GET',
            headers: authHeaders(token),
            signal,
        },
    )

    await requireSuccess(response)

    const data: unknown =
        await response.json()

    if (
        !data ||
        typeof data !== 'object'
    ) {
        throw new Error(
            'Invalid defect statistics response.',
        )
    }

    const result =
        data as DefectCountResponse

    if (
        !Number.isSafeInteger(result.totalElements) ||
        result.totalElements < 0
    ) {
        throw new Error(
            'Invalid defect count returned by the server.',
        )
    }

    return result.totalElements
}

// ==========================================
// AGGREGATE ACROSS PROJECTS
// ==========================================

async function fetchStatusCounts(
    token: string,
    projects: ProjectResponse[],
    signal: AbortSignal,
): Promise<StatusCounts> {
    const totals: StatusCounts = {
        ...EMPTY_COUNTS,
    }

    // Fetch at most three projects per batch.
    // Each project requires four status queries.

    const PROJECT_BATCH_SIZE = 3

    for (
        let start = 0;
        start < projects.length;
        start += PROJECT_BATCH_SIZE
    ) {
        if (signal.aborted) {
            throw new Error(
                'Request cancelled.',
            )
        }

        const batch = projects.slice(
            start,
            start + PROJECT_BATCH_SIZE,
        )

        const batchResults = await Promise.all(
            batch.map(async project => {
                const counts = await Promise.all(
                    STATUS_VALUES.map(status =>
                        fetchDefectCount(
                            token,
                            project.id,
                            status,
                            signal,
                        ),
                    ),
                )

                return counts
            }),
        )

        for (const counts of batchResults) {
            STATUS_VALUES.forEach((status, index) => {
                totals[status] += counts[index]
            })
        }
    }

    return totals
}

// ==========================================
// TESTER DASHBOARD
// ==========================================

export default function TesterDashboardPage() {
    const {
        user,
        token,
    } = useAuth()

    const location = useLocation()

    const view = getView(
        location.search,
    )

    // ==========================================
    // STATE
    // ==========================================

    const [projects, setProjects] =
        useState<ProjectResponse[]>([])

    const [counts, setCounts] =
        useState<StatusCounts | null>(null)

    const [finishedProjectsKey, setFinishedProjectsKey] = useState<string | null>(null)

    const [finishedStatsKey, setFinishedStatsKey] = useState<string | null>(null)

    const [projectError, setProjectError] =
        useState('')

    const [statsError, setStatsError] =
        useState('')

    const [search, setSearch] =
        useState('')

    const [refreshKey, setRefreshKey] = useState(0)

    const dashboardRequestKey = JSON.stringify([token, user?.role, refreshKey])
    const isTesterRequest = user?.role === 'TESTER' && Boolean(token)
    const projectsLoading = isTesterRequest && finishedProjectsKey !== dashboardRequestKey
    const statsLoading = isTesterRequest && finishedStatsKey !== dashboardRequestKey

    // ==========================================
    // LOAD PROJECTS AND ANALYTICS
    // ==========================================

    useEffect(() => {
        if (
            user?.role !== 'TESTER' ||
            !token
        ) {
            return
        }

        const controller =
            new AbortController()




        async function loadDashboard() {
            let projectsLoaded = false

            try {
                const available =
                    await fetchProjects(
                        token!,
                        controller.signal,
                    )

                if (controller.signal.aborted) {
                    return
                }

                setProjects(available)
                setProjectError('')
                setStatsError('')
                setCounts(null)
                setFinishedProjectsKey(dashboardRequestKey)

                projectsLoaded = true

                if (available.length === 0) {
                    setCounts({
                        ...EMPTY_COUNTS,
                    })
                    return
                }

                // Count all four statuses across
                // every accessible project.

                const totals =
                    await fetchStatusCounts(
                        token!,
                        available,
                        controller.signal,
                    )

                if (!controller.signal.aborted) {
                    setCounts(totals)
                }
            } catch (error) {
                if (controller.signal.aborted) {
                    return
                }

                if (projectsLoaded) {
                    setStatsError(
                        getErrorMessage(error),
                    )
                } else {
                    setProjectError(
                        getErrorMessage(error),
                    )
                    setProjects([])
                }
            } finally {
                if (!controller.signal.aborted) {
                    setFinishedProjectsKey(dashboardRequestKey)
                    setFinishedStatsKey(dashboardRequestKey)
                }
            }
        }

        void loadDashboard()

        return () => {
            controller.abort()
        }
    }, [
        token,
        user?.role,
        refreshKey,
        dashboardRequestKey,
    ])

    // ==========================================
    // PROJECT SEARCH
    // ==========================================

    const visibleProjects = useMemo(() => {
        const term = search
            .trim()
            .toLowerCase()

        return projects
            .filter(project => {
                return (
                    !term ||
                    project.name
                        .toLowerCase()
                        .includes(term) ||
                    project.projectKey
                        .toLowerCase()
                        .includes(term) ||
                    project.status
                        .toLowerCase()
                        .includes(term)
                )
            })
            .sort((a, b) => {
                const left =
                    new Date(a.updatedAt).getTime()

                const right =
                    new Date(b.updatedAt).getTime()

                return (
                    (Number.isFinite(right) ? right : 0) -
                    (Number.isFinite(left) ? left : 0)
                )
            })
    }, [
        projects,
        search,
    ])

    // ==========================================
    // ROLE ACCESS
    // ==========================================

    if (!user) {
        return null
    }

    if (user.role !== 'TESTER') {
        return (
            <Navigate
                to="/dashboard"
                replace
            />
        )
    }

    // ==========================================
    // PAGE CONTENT
    // ==========================================

    const title =
        view === 'defects'
            ? 'Defect Testing'
            : view === 'releases'
                ? 'Release Validation'
                : 'Tester Dashboard'

    const description =
        view === 'defects'
            ? 'Open a project to report, investigate, and track defects.'
            : view === 'releases'
                ? 'Review project releases and their readiness.'
                : 'Monitor your testing projects and defect verification workload.'

    const PageIcon =
        view === 'defects'
            ? Bug
            : view === 'releases'
                ? PackageCheck
                : ClipboardCheck

    const refreshing =
        projectsLoading || statsLoading

    return (
        <main className="dt-tester-page">

            {/* ==================================
                HEADER
            ================================== */}

            <header className="dt-tester-header">
                <div>
                    <p className="dt-tester-eyebrow">
                        DEVTRACK / QUALITY ASSURANCE
                    </p>

                    <h1>
                        <PageIcon size={28} />
                        {title}
                    </h1>

                    <p>
                        {description}
                    </p>

                    <span className="dt-tester-welcome">
                        Signed in as {user.fullName}
                    </span>
                </div>

                <button
                    type="button"
                    className="dt-tester-refresh"
                    disabled={refreshing}
                    onClick={() =>
                        setRefreshKey(previous =>
                            previous + 1,
                        )
                    }
                >
                    <RefreshCw size={16} />
                    {refreshing
                        ? 'Loading...'
                        : 'Refresh Data'}
                </button>
            </header>

            {/* ==================================
                TABS
            ================================== */}

            <nav
                className="dt-tester-tabs"
                aria-label="Tester workspace sections"
            >
                <Link
                    to="/tester"
                    className={
                        view === 'overview'
                            ? 'dt-tester-tab active'
                            : 'dt-tester-tab'
                    }
                >
                    Overview
                </Link>

                <Link
                    to="/tester?view=defects"
                    className={
                        view === 'defects'
                            ? 'dt-tester-tab active'
                            : 'dt-tester-tab'
                    }
                >
                    Defect Testing
                </Link>

                <Link
                    to="/tester?view=releases"
                    className={
                        view === 'releases'
                            ? 'dt-tester-tab active'
                            : 'dt-tester-tab'
                    }
                >
                    Release Validation
                </Link>
            </nav>

            {/* ==================================
                SUMMARY METRICS
            ================================== */}

            <section
                className="dt-tester-analytics"
                aria-label="Tester statistics"
            >
                <article className="dt-tester-analytics-card projects">
                    <div className="dt-tester-analytics-top">
                        <FolderKanban size={21} />
                        <span>Accessible Projects</span>
                    </div>

                    <strong>
                        {projectsLoading || projectError
                            ? '—'
                            : projects.length.toLocaleString()}
                    </strong>

                    <p>
                        Active project access for
                        your Tester account
                    </p>
                </article>

                {METRICS.map(metric => {
                    const Icon = metric.Icon

                    return (
                        <article
                            key={metric.status}
                            className={
                                'dt-tester-analytics-card ' +
                                metric.className
                            }
                        >
                            <div className="dt-tester-analytics-top">
                                <Icon size={21} />

                                <span>
                                    {metric.title}
                                </span>
                            </div>

                            <strong>
                                {statsLoading ||
                                    statsError ||
                                    !counts
                                    ? '—'
                                    : counts[
                                        metric.status
                                    ].toLocaleString()}
                            </strong>

                            <p>
                                {metric.description}
                            </p>
                        </article>
                    )
                })}
            </section>

            {statsLoading &&
                !projectsLoading &&
                !projectError && (
                    <p
                        className="dt-tester-analytics-message"
                        role="status"
                    >
                        Calculating defect counts across
                        your accessible projects...
                    </p>
                )}

            {!statsLoading && statsError && (
                <div
                    className="dt-tester-error"
                    role="alert"
                >
                    <strong>
                        Unable to calculate defect statistics
                    </strong>

                    <p>{statsError}</p>

                    <p>
                        You can still open your
                        available projects below.
                    </p>
                </div>
            )}

            {/* ==================================
                VERIFICATION SHORTCUT
            ================================== */}

            <section className="dt-tester-quick-action">
                <div>
                    <h2>
                        <ClipboardCheck size={21} />
                        Defect Verification
                    </h2>

                    <p>
                        Review resolved fixes, record QA
                        notes, and inspect verification history.
                    </p>
                </div>

                <Link
                    to="/tester/verification"
                    className="dt-tester-quick-link"
                >
                    Open Verification Queue
                    <ArrowUpRight size={16} />
                </Link>
            </section>

            {/* ==================================
                PROJECTS
            ================================== */}

            <section className="dt-tester-section">
                <div className="dt-tester-section-header">
                    <div>
                        <h2>
                            {view === 'overview'
                                ? 'Your Testing Projects'
                                : 'Select a Project'}
                        </h2>

                        <p>
                            Projects available to your
                            Tester account.
                        </p>
                    </div>

                    <label className="dt-tester-search">
                        <Search size={17} />

                        <input
                            type="search"
                            aria-label="Search testing projects"
                            placeholder="Search projects..."
                            value={search}
                            onChange={event =>
                                setSearch(
                                    event.target.value,
                                )
                            }
                        />
                    </label>
                </div>

                {/* LOADING */}

                {projectsLoading && (
                    <div
                        className="dt-tester-state"
                        role="status"
                    >
                        Loading your projects...
                    </div>
                )}

                {/* ERROR */}

                {!projectsLoading && projectError && (
                    <div
                        className="dt-tester-error"
                        role="alert"
                    >
                        <strong>
                            Unable to load projects
                        </strong>

                        <p>
                            {projectError}
                        </p>
                    </div>
                )}

                {/* PROJECT CARDS */}

                {!projectsLoading && !projectError && (
                    <>
                        {visibleProjects.length === 0 ? (
                            <div className="dt-tester-state">
                                <FolderKanban size={30} />

                                <h3>
                                    {projects.length === 0
                                        ? 'No testing projects assigned'
                                        : 'No matching projects'}
                                </h3>

                                <p>
                                    {projects.length === 0
                                        ? 'Ask a Project Manager or Administrator to assign you as an active project member.'
                                        : 'Try another project name or key.'}
                                </p>
                            </div>
                        ) : (
                            <div className="dt-tester-project-grid">
                                {visibleProjects.map(
                                    project => (
                                        <article
                                            key={project.id}
                                            className="dt-tester-project-card"
                                        >
                                            <div className="dt-tester-card-top">
                                                <span className="dt-tester-key">
                                                    {project.projectKey}
                                                </span>

                                                <span className="dt-tester-status">
                                                    {formatStatus(
                                                        project.status,
                                                    )}
                                                </span>
                                            </div>

                                            <h3>
                                                {project.name}
                                            </h3>

                                            <p className="dt-tester-description">
                                                {project.description ||
                                                    'No project description provided.'}
                                            </p>

                                            <p className="dt-tester-updated">
                                                Updated:{' '}
                                                {formatDate(
                                                    project.updatedAt,
                                                )}
                                            </p>

                                            <div className="dt-tester-card-actions">
                                                {view !== 'releases' && (
                                                    <Link
                                                        to={`/projects/${project.id}/defects`}
                                                        className="dt-tester-action-primary"
                                                    >
                                                        <Bug size={15} />
                                                        Open Defects
                                                        <ArrowUpRight size={15} />
                                                    </Link>
                                                )}

                                                {view !== 'defects' && (
                                                    <Link
                                                        to={`/projects/${project.id}/releases`}
                                                        className={
                                                            view === 'releases'
                                                                ? 'dt-tester-action-primary'
                                                                : 'dt-tester-action-secondary'
                                                        }
                                                    >
                                                        <PackageCheck size={15} />
                                                        Releases
                                                    </Link>
                                                )}

                                                <Link
                                                    to={`/projects/${project.id}`}
                                                    className="dt-tester-action-secondary"
                                                >
                                                    Project Details
                                                </Link>
                                            </div>
                                        </article>
                                    ),
                                )}
                            </div>
                        )}
                    </>
                )}
            </section>

            <p className="dt-tester-analytics-note">
                Counts show each defect's current status across
                accessible projects. Historical verification
                decisions can be viewed in Defect Activity History.
                Select the desired status inside Verification Queue.
            </p>
        </main>
    )
}
