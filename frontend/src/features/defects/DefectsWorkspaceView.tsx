
import { useEffect, useState } from 'react'

import {
    DEFECT_PRIORITIES,
    DEFECT_SEVERITIES,
    DEFECT_STATUSES,
} from '../../types/defect'

import type {
    DefectPageResponse,
    DefectPriority,
    DefectResponse,
    DefectSeverity,
    DefectStatus,
} from '../../types/defect'

import type {
    DashboardProjectSummary,
} from '../../services/dashboardService'

import {
    getProjectDefects,
} from '../../services/defectService'

import DefectCreatePage from './DefectCreatePage'
import DefectWorkflowPanel from './DefectWorkflowPanel'
import DefectDiscussionPanel from './DefectDiscussionPanel'

import './defects.css'
import './defectsWorkspace.css'

interface Props {
    projects: DashboardProjectSummary[]
    token: string | null
    currentUserId: number
    platformRole:
    | 'ADMIN'
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'
}

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string | null): string {
    if (!value) return '—'

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleDateString()
}

function getMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load defects.'
}

export default function DefectsWorkspaceView({
    projects,
    token,
    currentUserId,
    platformRole,
}: Props) {
    // ==========================================
    // PROJECT SELECTION
    // ==========================================

    const [requestedProjectId, setRequestedProjectId] =
        useState<number | null>(null)

    const activeProject =
        projects.find(
            project => project.id === requestedProjectId,
        ) ?? projects[0]

    const projectId = activeProject?.id ?? null

    // ==========================================
    // WORKSPACE STATE
    // ==========================================

    const [statusFilter, setStatusFilter] =
        useState<DefectStatus | ''>('')

    const [priorityFilter, setPriorityFilter] =
        useState<DefectPriority | ''>('')

    const [severityFilter, setSeverityFilter] =
        useState<DefectSeverity | ''>('')

    const [page, setPage] = useState(0)

    const [refreshKey, setRefreshKey] = useState(0)

    const [showCreate, setShowCreate] = useState(false)

    const [selectedDefect, setSelectedDefect] =
        useState<DefectResponse | null>(null)

    const [loadResult, setLoadResult] = useState<{
        requestKey: string
        data: DefectPageResponse | null
        error: string | null
    } | null>(null)

    const requestKey = JSON.stringify([
        projectId,
        token,
        statusFilter,
        priorityFilter,
        severityFilter,
        page,
        refreshKey,
    ])

    // A new project, filter, or refresh invalidates prior results.
    const currentResult =
        projectId != null && loadResult?.requestKey === requestKey
            ? loadResult
            : null

    const data = currentResult?.data ?? null
    const error = currentResult?.error ?? null
    const loading = projectId != null && currentResult === null

    const [notice, setNotice] =
        useState<string | null>(null)

    // ==========================================
    // LOAD PROJECT DEFECTS
    // ==========================================

    useEffect(() => {
        if (projectId == null) return

        const controller = new AbortController()

        void getProjectDefects(
            token,
            projectId,
            {
                status: statusFilter || undefined,
                priority: priorityFilter || undefined,
                severity: severityFilter || undefined,
                page,
                size: 10,
            },
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) return

                setLoadResult({
                    requestKey,
                    data: result,
                    error: null,
                })

                setSelectedDefect(current => {
                    if (!current) return null

                    const updated = result.content.find(
                        defect => defect.id === current.id,
                    )

                    return updated ?? current
                })
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setLoadResult({
                    requestKey,
                    data: null,
                    error: getMessage(caught),
                })
            })

        return () => controller.abort()
    }, [
        projectId,
        token,
        statusFilter,
        priorityFilter,
        severityFilter,
        page,
        requestKey,
    ])
    // ==========================================
    // HANDLERS
    // ==========================================

    function refresh(): void {
        setRefreshKey(value => value + 1)
    }

    function changeProject(id: number): void {
        setRequestedProjectId(id)
        setPage(0)
        setStatusFilter('')
        setPriorityFilter('')
        setSeverityFilter('')
        setSelectedDefect(null)
        setShowCreate(false)
        setNotice(null)
    }

    function clearFilters(): void {
        setPage(0)
        setStatusFilter('')
        setPriorityFilter('')
        setSeverityFilter('')
        setSelectedDefect(null)
    }

    function handleCreated(defect: DefectResponse): void {
        setShowCreate(false)
        setSelectedDefect(defect)

        setNotice(
            `Defect #${defect.id} created successfully.`,
        )

        setPage(0)
        setStatusFilter('')
        setPriorityFilter('')
        setSeverityFilter('')

        refresh()
    }

    function handleWorkflowUpdated(
        defect: DefectResponse,
    ): void {
        setSelectedDefect(defect)

        setNotice(
            `Defect #${defect.id} updated successfully.`,
        )

        refresh()
    }

    function manageDefect(
        defect: DefectResponse,
    ): void {
        setShowCreate(false)
        setNotice(null)

        setSelectedDefect(current =>
            current?.id === defect.id
                ? null
                : defect,
        )
    }

    // ==========================================
    // EMPTY PROJECT STATE
    // ==========================================

    if (!activeProject || projectId == null) {
        return (
            <section className="dt-defects-workspace-empty">
                <h2>No accessible projects</h2>

                <p>
                    You need access to a project before
                    you can manage its defects.
                </p>
            </section>
        )
    }

    // ==========================================
    // MAIN WORKSPACE
    // ==========================================

    return (
        <div className="dt-defects-workspace">

            {/* PROJECT SELECTOR */}

            <section className="dt-defects-workspace-top">
                <div>
                    <p className="dt-defects-workspace-eyebrow">
                        ACTIVE PROJECT
                    </p>

                    <h2>{activeProject.name}</h2>

                    <p>
                        {activeProject.projectKey}
                        {' · '}
                        {readable(activeProject.status)}
                    </p>
                </div>

                <div className="dt-defects-workspace-project-picker">
                    <label htmlFor="dt-defects-project">
                        Select Project
                    </label>

                    <select
                        id="dt-defects-project"
                        value={projectId}
                        onChange={event =>
                            changeProject(
                                Number(event.target.value),
                            )
                        }
                    >
                        {projects.map(project => (
                            <option
                                key={project.id}
                                value={project.id}
                            >
                                {project.projectKey}
                                {' — '}
                                {project.name}
                            </option>
                        ))}
                    </select>
                </div>
            </section>

            {/* TOOLBAR */}

            <section className="dt-defects-workspace-toolbar">
                <div>
                    <h2>Project Defects</h2>

                    <p>
                        {data
                            ? `${data.totalElements} matching defects`
                            : 'Report, assign, track and resolve issues'}
                    </p>
                </div>

                <div className="dt-defects-workspace-actions">
                    <button
                        type="button"
                        className="dt-defect-secondary-button"
                        onClick={refresh}
                        disabled={loading}
                    >
                        Refresh
                    </button>

                    <button
                        type="button"
                        className="dt-defect-primary-button"
                        onClick={() => {
                            setShowCreate(current => !current)
                            setSelectedDefect(null)
                            setNotice(null)
                        }}
                    >
                        {showCreate
                            ? 'Close Form'
                            : 'Create Defect'}
                    </button>
                </div>
            </section>

            {/* SUCCESS MESSAGE */}

            {notice && (
                <div
                    className="dt-defect-success"
                    role="status"
                >
                    {notice}
                </div>
            )}

            {/* CREATE FORM */}

            {showCreate && (
                <DefectCreatePage
                    projectId={projectId}
                    token={token}
                    onCreated={handleCreated}
                    onCancel={() => setShowCreate(false)}
                />
            )}

            {/* FILTERS */}

            <section className="dt-defects-workspace-filters">
                <div className="dt-defect-field">
                    <label htmlFor="workspace-status">
                        Status
                    </label>

                    <select
                        id="workspace-status"
                        value={statusFilter}
                        onChange={event => {
                            setStatusFilter(
                                event.target.value as
                                DefectStatus | '',
                            )
                            setPage(0)
                            setSelectedDefect(null)
                        }}
                    >
                        <option value="">
                            All Statuses
                        </option>

                        {DEFECT_STATUSES.map(status => (
                            <option
                                key={status}
                                value={status}
                            >
                                {readable(status)}
                            </option>
                        ))}
                    </select>
                </div>

                <div className="dt-defect-field">
                    <label htmlFor="workspace-priority">
                        Priority
                    </label>

                    <select
                        id="workspace-priority"
                        value={priorityFilter}
                        onChange={event => {
                            setPriorityFilter(
                                event.target.value as
                                DefectPriority | '',
                            )
                            setPage(0)
                            setSelectedDefect(null)
                        }}
                    >
                        <option value="">
                            All Priorities
                        </option>

                        {DEFECT_PRIORITIES.map(priority => (
                            <option
                                key={priority}
                                value={priority}
                            >
                                {priority}
                            </option>
                        ))}
                    </select>
                </div>

                <div className="dt-defect-field">
                    <label htmlFor="workspace-severity">
                        Severity
                    </label>

                    <select
                        id="workspace-severity"
                        value={severityFilter}
                        onChange={event => {
                            setSeverityFilter(
                                event.target.value as
                                DefectSeverity | '',
                            )
                            setPage(0)
                            setSelectedDefect(null)
                        }}
                    >
                        <option value="">
                            All Severities
                        </option>

                        {DEFECT_SEVERITIES.map(severity => (
                            <option
                                key={severity}
                                value={severity}
                            >
                                {severity}
                            </option>
                        ))}
                    </select>
                </div>

                <button
                    type="button"
                    className="dt-defect-secondary-button"
                    onClick={clearFilters}
                >
                    Clear Filters
                </button>
            </section>

            {/* LOADING STATE */}

            {loading && (
                <p
                    className="dt-defect-state"
                    role="status"
                >
                    Loading defects...
                </p>
            )}

            {/* ERROR STATE */}

            {!loading && error && (
                <div
                    className="dt-defect-error"
                    role="alert"
                >
                    <p>{error}</p>

                    <button
                        type="button"
                        className="dt-defect-secondary-button"
                        onClick={refresh}
                    >
                        Try Again
                    </button>
                </div>
            )}

            {/* DEFECT TABLE */}

            {!loading && !error && data && (
                <>
                    {data.content.length === 0 ? (
                        <div className="dt-defect-state">
                            No defects match the selected filters.
                        </div>
                    ) : (
                        <div className="dt-defect-table-wrap">
                            <table className="dt-defect-table">
                                <thead>
                                    <tr>
                                        <th>Defect</th>
                                        <th>Status</th>
                                        <th>Priority</th>
                                        <th>Severity</th>
                                        <th>Assigned To</th>
                                        <th>Created</th>
                                        <th>Actions</th>
                                    </tr>
                                </thead>

                                <tbody>
                                    {data.content.map(defect => (
                                        <tr key={defect.id}>
                                            <td>
                                                <span className="dt-defect-id">
                                                    #{defect.id}
                                                </span>

                                                <strong className="dt-defect-title">
                                                    {defect.title}
                                                </strong>

                                                <span className="dt-defect-description">
                                                    {defect.description}
                                                </span>
                                            </td>

                                            <td>
                                                <span className="dt-defect-status">
                                                    {readable(defect.status)}
                                                </span>
                                            </td>

                                            <td>{defect.priority}</td>
                                            <td>{defect.severity}</td>

                                            <td>
                                                {defect.assignedToName ??
                                                    'Unassigned'}
                                            </td>

                                            <td>
                                                {formatDate(defect.createdAt)}
                                            </td>

                                            <td>
                                                <button
                                                    type="button"
                                                    className="dt-defect-secondary-button"
                                                    onClick={() =>
                                                        manageDefect(defect)
                                                    }
                                                >
                                                    {selectedDefect?.id ===
                                                        defect.id
                                                        ? 'Close'
                                                        : 'Manage'}
                                                </button>
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}

                    {/* PAGINATION */}

                    {data.totalPages > 1 && (
                        <div className="dt-defect-pagination">
                            <button
                                type="button"
                                className="dt-defect-secondary-button"
                                disabled={page === 0}
                                onClick={() => {
                                    setSelectedDefect(null)
                                    setPage(value =>
                                        Math.max(0, value - 1),
                                    )
                                }}
                            >
                                Previous
                            </button>

                            <span>
                                Page {page + 1}
                                {' '}of {data.totalPages}
                            </span>

                            <button
                                type="button"
                                className="dt-defect-secondary-button"
                                disabled={
                                    page + 1 >= data.totalPages
                                }
                                onClick={() => {
                                    setSelectedDefect(null)
                                    setPage(value => value + 1)
                                }}
                            >
                                Next
                            </button>
                        </div>
                    )}
                </>
            )}

            {/* SELECTED DEFECT WORKSPACE */}

            {selectedDefect && (
                <section className="dt-defects-workspace-details">
                    <div className="dt-defects-workspace-selected-heading">
                        <h2>
                            Defect #{selectedDefect.id}
                            {' — '}
                            {selectedDefect.title}
                        </h2>

                        <button
                            type="button"
                            className="dt-defect-secondary-button"
                            onClick={() =>
                                setSelectedDefect(null)
                            }
                        >
                            Close Details
                        </button>
                    </div>

                    <DefectWorkflowPanel
                        key={selectedDefect.id}
                        projectId={projectId}
                        token={token}
                        defect={selectedDefect}
                        currentUserId={currentUserId}
                        platformRole={platformRole}
                        onUpdated={handleWorkflowUpdated}
                        onClose={() =>
                            setSelectedDefect(null)
                        }
                    />

                    <DefectDiscussionPanel
                        key={`discussion-${selectedDefect.id}`}
                        projectId={projectId}
                        defectId={selectedDefect.id}
                        defectVersion={selectedDefect.version}
                        token={token}
                        currentUserId={currentUserId}
                    />
                </section>
            )}
        </div>
    )
}
