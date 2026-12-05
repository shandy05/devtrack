
import { useEffect, useMemo, useState } from 'react'

import { Link } from 'react-router'

import { useAuth } from '../auth/AuthContext'

import { getDashboardStats } from '../../services/dashboardService'
import { getProjectDefects } from '../../services/defectService'

import {
    DEFECT_PRIORITIES,
    DEFECT_STATUSES,
} from '../../types/defect'

import type {
    DefectPriority,
    DefectResponse,
    DefectStatus,
} from '../../types/defect'

import type {
    DashboardProjectSummary,
} from '../../services/dashboardService'

import './assignedToMe.css'

// ==========================================
// CONSTANTS
// ==========================================

const PAGE_SIZE = 10
const API_PAGE_SIZE = 100

interface AssignedDefect extends DefectResponse {
    projectName: string
}

interface LoadResult {
    defects: AssignedDefect[]
    failedProjects: string[]
}

// ==========================================
// HELPERS
// ==========================================

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string | null): string {
    if (!value) {
        return 'Not specified'
    }

    const dateOnly = /^\d{4}-\d{2}-\d{2}$/.exec(
        value,
    )

    if (dateOnly) {
        const [year, month, day] = value.split('-')

        return `${day}/${month}/${year}`
    }

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleDateString()
}

function getMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load assigned defects.'
}

function isOpen(status: DefectStatus): boolean {
    return (
        status !== 'CLOSED' &&
        status !== 'REJECTED'
    )
}

// ==========================================
// LOAD ALL ASSIGNED DEFECTS
// ==========================================
//
// Existing backend endpoints are project-scoped.
//
// We retrieve all pages for each accessible
// project, then keep defects assigned to the
// authenticated user.
//
// A failed project is excluded rather than
// displaying an incorrect partial project list.
// ==========================================

async function loadAssignedDefects(
    token: string,
    userId: number,
    signal: AbortSignal,
): Promise<LoadResult> {
    const dashboard = await getDashboardStats(
        token,
        signal,
    )

    const defects: AssignedDefect[] = []

    const failedProjects: string[] = []

    for (
        const project of dashboard.projects as
        DashboardProjectSummary[]
    ) {
        if (signal.aborted) {
            throw new DOMException(
                'Request cancelled',
                'AbortError',
            )
        }

        const projectDefects: AssignedDefect[] = []

        try {
            let page = 0
            let totalPages = 1

            while (page < totalPages) {
                const result = await getProjectDefects(
                    token,
                    project.id,
                    {
                        page,
                        size: API_PAGE_SIZE,
                    },
                    signal,
                )

                totalPages = result.totalPages

                const assigned = result.content
                    .filter(
                        defect =>
                            defect.assignedToId === userId,
                    )
                    .map(defect => ({
                        ...defect,
                        projectName: project.name,
                    }))

                projectDefects.push(...assigned)

                page += 1
            }

            defects.push(...projectDefects)
        } catch (caught) {
            if (signal.aborted) {
                throw caught
            }

            failedProjects.push(project.projectKey)
        }
    }

    defects.sort(
        (first, second) => {
            const firstTime = new Date(
                first.updatedAt ?? first.createdAt,
            ).getTime()

            const secondTime = new Date(
                second.updatedAt ?? second.createdAt,
            ).getTime()

            return (
                (Number.isFinite(secondTime)
                    ? secondTime
                    : 0) -
                (Number.isFinite(firstTime)
                    ? firstTime
                    : 0)
            )
        },
    )

    return {
        defects,
        failedProjects,
    }
}

// ==========================================
// MAIN PAGE
// ==========================================

const EMPTY_ASSIGNED_DEFECTS: AssignedDefect[] = []
const EMPTY_FAILED_PROJECTS: string[] = []

export default function AssignedToMePage() {
    const { user, token } = useAuth()

    const userId = user?.id

    const [loadState, setLoadState] = useState<{
        requestKey: string
        result: LoadResult | null
        error: string | null
    } | null>(null)

    const [refreshKey, setRefreshKey] = useState(0)

    const requestKey = JSON.stringify([
        token, userId, refreshKey,
    ])

    // Show data only for the current authenticated request.
    const currentLoad =
        token &&
        userId != null &&
        loadState?.requestKey === requestKey
            ? loadState
            : null

    const defects =
        currentLoad?.result?.defects ?? EMPTY_ASSIGNED_DEFECTS

    const failedProjects =
        currentLoad?.result?.failedProjects ?? EMPTY_FAILED_PROJECTS

    const error = currentLoad?.error ?? null

    const loading =
        Boolean(token) && userId != null && currentLoad === null

    // ==========================================
    // FILTERS
    // ==========================================

    const [search, setSearch] = useState('')

    const [statusFilter, setStatusFilter] =
        useState<DefectStatus | ''>('')

    const [priorityFilter, setPriorityFilter] =
        useState<DefectPriority | ''>('')

    const [page, setPage] = useState(0)

    // ==========================================
    // LOAD DATA
    // ==========================================
    useEffect(() => {
        if (!token || userId == null) return

        const controller = new AbortController()

        void loadAssignedDefects(
            token,
            userId,
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) return

                setLoadState({
                    requestKey,
                    result,
                    error: null,
                })

                setPage(0)
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setLoadState({
                    requestKey,
                    result: null,
                    error: getMessage(caught),
                })
            })

        return () => controller.abort()
    }, [token, userId, requestKey])

    // ==========================================
    // METRICS
    // ==========================================

    const metrics = useMemo(() => {
        return {
            total: defects.length,

            open: defects.filter(
                defect => isOpen(defect.status),
            ).length,

            resolved: defects.filter(
                defect => defect.status === 'RESOLVED',
            ).length,

            closed: defects.filter(
                defect => defect.status === 'CLOSED',
            ).length,
        }
    }, [defects])

    // ==========================================
    // FILTERED LIST
    // ==========================================

    const filtered = useMemo(() => {
        const term = search.trim().toLowerCase()

        return defects.filter(defect => {
            const matchesSearch =
                !term ||
                defect.title
                    .toLowerCase()
                    .includes(term) ||
                String(defect.id).includes(term) ||
                defect.projectName
                    .toLowerCase()
                    .includes(term) ||
                defect.projectKey
                    .toLowerCase()
                    .includes(term)

            const matchesStatus =
                !statusFilter ||
                defect.status === statusFilter

            const matchesPriority =
                !priorityFilter ||
                defect.priority === priorityFilter

            return (
                matchesSearch &&
                matchesStatus &&
                matchesPriority
            )
        })
    }, [
        defects,
        search,
        statusFilter,
        priorityFilter,
    ])

    const totalPages = Math.ceil(
        filtered.length / PAGE_SIZE,
    )

    const visibleDefects = filtered.slice(
        page * PAGE_SIZE,
        (page + 1) * PAGE_SIZE,
    )

    // ==========================================
    // HANDLERS
    // ==========================================

    function refresh(): void {
        setRefreshKey(value => value + 1)
    }

    function clearFilters(): void {
        setSearch('')
        setStatusFilter('')
        setPriorityFilter('')
        setPage(0)
    }

    if (!user) {
        return null
    }

    // ==========================================
    // UI
    // ==========================================

    return (
        <main className="dt-assigned-page">

            {/* HEADER */}

            <header className="dt-assigned-header">
                <div>
                    <p className="dt-assigned-eyebrow">
                        MY WORKSPACE
                    </p>

                    <h1>Assigned to Me</h1>

                    <p>
                        Track defects assigned to you
                        across accessible projects.
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-assigned-refresh"
                    onClick={refresh}
                    disabled={loading}
                >
                    {loading
                        ? 'Loading...'
                        : 'Refresh Assignments'}
                </button>
            </header>

            {/* LOADING */}

            {loading && (
                <div
                    className="dt-assigned-message"
                    role="status"
                >
                    Loading assigned defects...
                </div>
            )}

            {/* ERROR */}

            {!loading && error && (
                <div
                    className="dt-assigned-error"
                    role="alert"
                >
                    <strong>
                        Unable to load assignments
                    </strong>

                    <p>{error}</p>

                    <button
                        type="button"
                        className="dt-assigned-refresh"
                        onClick={refresh}
                    >
                        Try Again
                    </button>
                </div>
            )}

            {/* LOADED DATA */}

            {!loading && !error && (
                <>
                    {failedProjects.length > 0 && (
                        <div
                            className="dt-assigned-warning"
                            role="status"
                        >
                            Some projects could not be read:
                            {' '}
                            {failedProjects.join(', ')}.
                            {' '}
                            The totals below exclude
                            those projects.
                        </div>
                    )}

                    {/* METRICS */}

                    <section
                        className="dt-assigned-metrics"
                        aria-label="Assignment statistics"
                    >
                        {[
                            {
                                label: 'Total Assigned',
                                value: metrics.total,
                            },
                            {
                                label: 'Open Defects',
                                value: metrics.open,
                            },
                            {
                                label: 'Resolved',
                                value: metrics.resolved,
                            },
                            {
                                label: 'Closed',
                                value: metrics.closed,
                            },
                        ].map(metric => (
                            <article
                                className="dt-assigned-metric"
                                key={metric.label}
                            >
                                <span>{metric.label}</span>

                                <strong>
                                    {metric.value}
                                </strong>
                            </article>
                        ))}
                    </section>

                    {/* FILTERS */}

                    <section className="dt-assigned-panel">
                        <div className="dt-assigned-section-heading">
                            <div>
                                <h2>My Defects</h2>

                                <p>
                                    {filtered.length}
                                    {' '}matching assignments
                                </p>
                            </div>
                        </div>

                        <div className="dt-assigned-filters">

                            <div className="dt-assigned-field">
                                <label htmlFor="assigned-search">
                                    Search
                                </label>

                                <input
                                    id="assigned-search"
                                    type="search"
                                    value={search}
                                    placeholder="Defect ID, title, or project..."
                                    onChange={event => {
                                        setSearch(
                                            event.target.value,
                                        )

                                        setPage(0)
                                    }}
                                />
                            </div>

                            <div className="dt-assigned-field">
                                <label htmlFor="assigned-status">
                                    Status
                                </label>

                                <select
                                    id="assigned-status"
                                    value={statusFilter}
                                    onChange={event => {
                                        setStatusFilter(
                                            event.target.value as
                                            DefectStatus | '',
                                        )

                                        setPage(0)
                                    }}
                                >
                                    <option value="">
                                        All Statuses
                                    </option>

                                    {DEFECT_STATUSES.map(
                                        status => (
                                            <option
                                                key={status}
                                                value={status}
                                            >
                                                {readable(status)}
                                            </option>
                                        ),
                                    )}
                                </select>
                            </div>

                            <div className="dt-assigned-field">
                                <label htmlFor="assigned-priority">
                                    Priority
                                </label>

                                <select
                                    id="assigned-priority"
                                    value={priorityFilter}
                                    onChange={event => {
                                        setPriorityFilter(
                                            event.target.value as
                                            DefectPriority | '',
                                        )

                                        setPage(0)
                                    }}
                                >
                                    <option value="">
                                        All Priorities
                                    </option>

                                    {DEFECT_PRIORITIES.map(
                                        priority => (
                                            <option
                                                key={priority}
                                                value={priority}
                                            >
                                                {priority}
                                            </option>
                                        ),
                                    )}
                                </select>
                            </div>

                            <button
                                type="button"
                                className="dt-assigned-refresh"
                                onClick={clearFilters}
                            >
                                Clear Filters
                            </button>

                        </div>

                        {/* TABLE */}

                        {visibleDefects.length === 0 ? (
                            <div className="dt-assigned-empty">
                                <h3>No assigned defects found</h3>

                                <p>
                                    No defects match your
                                    current filters or assignments.
                                </p>

                                <Link to="/projects">
                                    View Projects
                                </Link>
                            </div>
                        ) : (
                            <div className="dt-assigned-table-wrap">
                                <table className="dt-assigned-table">

                                    <thead>
                                        <tr>
                                            <th>Defect</th>
                                            <th>Project</th>
                                            <th>Status</th>
                                            <th>Priority</th>
                                            <th>Severity</th>
                                            <th>Due Date</th>
                                            <th>Action</th>
                                        </tr>
                                    </thead>

                                    <tbody>
                                        {visibleDefects.map(
                                            defect => (
                                                <tr key={defect.id}>
                                                    <td>
                                                        <span className="dt-assigned-id">
                                                            #{defect.id}
                                                        </span>

                                                        <strong>
                                                            {defect.title}
                                                        </strong>
                                                    </td>

                                                    <td>
                                                        <strong>
                                                            {defect.projectKey}
                                                        </strong>

                                                        <span className="dt-assigned-subtitle">
                                                            {defect.projectName}
                                                        </span>
                                                    </td>

                                                    <td>
                                                        <span className="dt-assigned-status">
                                                            {readable(
                                                                defect.status,
                                                            )}
                                                        </span>
                                                    </td>

                                                    <td>
                                                        {defect.priority}
                                                    </td>

                                                    <td>
                                                        {defect.severity}
                                                    </td>

                                                    <td>
                                                        {formatDate(
                                                            defect.dueDate,
                                                        )}
                                                    </td>

                                                    <td>
                                                        <Link
                                                            className="dt-assigned-link"
                                                            to={
                                                                `/projects/${defect.projectId}/defects`
                                                            }
                                                        >
                                                            Manage
                                                        </Link>
                                                    </td>
                                                </tr>
                                            ),
                                        )}
                                    </tbody>
                                </table>
                            </div>
                        )}

                        {/* PAGINATION */}

                        {totalPages > 1 && (
                            <div className="dt-assigned-pagination">
                                <button
                                    type="button"
                                    disabled={page === 0}
                                    onClick={() =>
                                        setPage(value =>
                                            Math.max(0, value - 1),
                                        )
                                    }
                                >
                                    Previous
                                </button>

                                <span>
                                    Page {page + 1}
                                    {' '}of {totalPages}
                                </span>

                                <button
                                    type="button"
                                    disabled={
                                        page + 1 >= totalPages
                                    }
                                    onClick={() =>
                                        setPage(value => value + 1)
                                    }
                                >
                                    Next
                                </button>
                            </div>
                        )}
                    </section>
                </>
            )}
        </main>
    )
}
