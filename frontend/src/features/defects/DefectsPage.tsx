
import { useEffect, useState } from 'react'

import { useAuth } from '../auth/AuthContext'

import { getProjectDefects } from '../../services/defectService'

import {
    DEFECT_PRIORITIES,
    DEFECT_SEVERITIES,
    DEFECT_STATUSES,
} from '../../types/defect'

import type {
    DefectPageResponse,
    DefectPriority,
    DefectSeverity,
    DefectStatus,
    DefectResponse,
} from '../../types/defect'

import DefectCreatePage from './DefectCreatePage'
import DefectWorkflowPanel from './DefectWorkflowPanel'
import DefectDiscussionPanel from './DefectDiscussionPanel'

import './defects.css'

type Props = {
    projectId: number
    token: string | null
}

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string | null): string {
    if (!value) return 'Not specified'

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleDateString()
}

function getErrorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load defects.'
}

export default function DefectsPage({
    projectId,
    token,
}: Props) {
    const { user } = useAuth()

    const currentUserId =
        user?.id == null
            ? null
            : Number(user.id)

    const platformRole = user?.role ?? null

    // ==========================================
    // DISPLAY STATE
    // ==========================================

    const [expanded, setExpanded] = useState(false)
    const [showCreate, setShowCreate] = useState(false)

    const [selectedDefect, setSelectedDefect] =
        useState<DefectResponse | null>(null)

    // ==========================================
    // FILTERS
    // ==========================================

    const [statusFilter, setStatusFilter] =
        useState<DefectStatus | ''>('')

    const [priorityFilter, setPriorityFilter] =
        useState<DefectPriority | ''>('')

    const [severityFilter, setSeverityFilter] =
        useState<DefectSeverity | ''>('')

    const [page, setPage] = useState(0)
    const [refreshKey, setRefreshKey] = useState(0)

    // ==========================================
    // API DATA
    // ==========================================

    const [loadResult, setLoadResult] = useState<{
        requestKey: string
        data: DefectPageResponse | null
        error: string | null
    } | null>(null)

    const requestKey = JSON.stringify([
        token,
        projectId,
        statusFilter,
        priorityFilter,
        severityFilter,
        page,
        refreshKey,
    ])

    // Ignore results belonging to another request.
    const currentResult =
        loadResult?.requestKey === requestKey
            ? loadResult
            : null

    const data = currentResult?.data ?? null
    const error = currentResult?.error ?? null
    const loading = expanded && currentResult === null

    const [notice, setNotice] =
        useState<string | null>(null)

    // ==========================================
    // LOAD DEFECTS
    // ==========================================

    useEffect(() => {
        if (!expanded) return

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

                // Refresh the selected defect if present.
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
                    error: getErrorMessage(caught),
                })
            })

        return () => controller.abort()
    }, [
        expanded,
        token,
        projectId,
        statusFilter,
        priorityFilter,
        severityFilter,
        page,
        requestKey,
    ])

    // ==========================================
    // EVENT HANDLERS
    // ==========================================

    function refresh(): void {
        setRefreshKey(value => value + 1)
    }

    function resetFilters(): void {
        setStatusFilter('')
        setPriorityFilter('')
        setSeverityFilter('')
        setPage(0)
        setSelectedDefect(null)
    }

    function handleCreated(
        defect: DefectResponse,
    ): void {
        setShowCreate(false)

        setNotice(
            `Defect #${defect.id} created successfully.`,
        )

        resetFilters()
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

    function toggleWorkflow(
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

    function toggleExpanded(): void {
        // Fetch fresh defects when reopening the panel.
        if (!expanded) {
            setRefreshKey(value => value + 1)
        }
        setExpanded(current => !current)
        setSelectedDefect(null)
        setShowCreate(false)
    }

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <section className="project-detail-panel dt-defect-panel">

            {/* DEFECT MANAGEMENT HEADER */}

            <div className="project-detail-section-heading dt-defect-heading">
                <div>
                    <p className="projects-eyebrow">
                        QUALITY MANAGEMENT
                    </p>

                    <h2>Defect Management</h2>

                    <p>
                        Report issues, assign developers,
                        manage statuses, review activity,
                        and collaborate through comments.
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-defect-primary-button"
                    aria-expanded={expanded}
                    onClick={toggleExpanded}
                >
                    {expanded
                        ? 'Hide Defects'
                        : 'View Defects'}
                </button>
            </div>

            {expanded && (
                <div className="dt-defect-content">

                    {/* TOOLBAR */}

                    <div className="dt-defect-toolbar">
                        <div>
                            <strong>Project Defects</strong>

                            {data && (
                                <p>
                                    {data.totalElements}
                                    {' '}matching defects
                                </p>
                            )}
                        </div>

                        <div className="dt-defect-toolbar-actions">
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
                                    setShowCreate(
                                        value => !value,
                                    )

                                    setSelectedDefect(null)
                                    setNotice(null)
                                }}
                            >
                                {showCreate
                                    ? 'Close Form'
                                    : 'Create Defect'}
                            </button>
                        </div>
                    </div>

                    {/* SUCCESS NOTICE */}

                    {notice && (
                        <div
                            className="dt-defect-success"
                            role="status"
                        >
                            {notice}
                        </div>
                    )}

                    {/* CREATE DEFECT */}

                    {showCreate && (
                        <DefectCreatePage
                            projectId={projectId}
                            token={token}
                            onCreated={handleCreated}
                            onCancel={() =>
                                setShowCreate(false)
                            }
                        />
                    )}

                    {/* SELECTED DEFECT WORKSPACE */}

                    {selectedDefect && (
                        <div>

                            {/* ASSIGNMENT AND STATUS */}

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

                            {/* ACTIVITY HISTORY + COMMENTS */}

                            <DefectDiscussionPanel
                                key={`discussion-${selectedDefect.id}`}
                                projectId={projectId}
                                defectId={selectedDefect.id}
                                defectVersion={selectedDefect.version}
                                token={token}
                                currentUserId={currentUserId}
                            />
                        </div>
                    )}

                    {/* FILTERS */}

                    <div className="dt-defect-filters">

                        <div className="dt-defect-field">
                            <label htmlFor="filter-status">
                                Status
                            </label>

                            <select
                                id="filter-status"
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
                            <label htmlFor="filter-priority">
                                Priority
                            </label>

                            <select
                                id="filter-priority"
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
                            <label htmlFor="filter-severity">
                                Severity
                            </label>

                            <select
                                id="filter-severity"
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
                            onClick={resetFilters}
                        >
                            Clear Filters
                        </button>
                    </div>

                    {/* LOADING */}

                    {loading && (
                        <p
                            className="dt-defect-state"
                            role="status"
                        >
                            Loading project defects...
                        </p>
                    )}

                    {/* ERROR */}

                    {!loading && error && (
                        <div
                            className="dt-defect-error"
                            role="alert"
                        >
                            <strong>
                                Unable to load defects
                            </strong>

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
                                    No defects match the
                                    selected filters.
                                </div>
                            ) : (
                                <div className="dt-defect-table-wrap">
                                    <table className="dt-defect-table">
                                        <thead>
                                            <tr>
                                                <th scope="col">Defect</th>
                                                <th scope="col">Status</th>
                                                <th scope="col">Priority</th>
                                                <th scope="col">Severity</th>
                                                <th scope="col">Assigned To</th>
                                                <th scope="col">Created</th>
                                                <th scope="col">Actions</th>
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
                                                        {defect.assignedToName ??
                                                            'Unassigned'}
                                                    </td>

                                                    <td>
                                                        {formatDate(
                                                            defect.createdAt,
                                                        )}
                                                    </td>

                                                    <td>
                                                        <button
                                                            type="button"
                                                            className="dt-defect-secondary-button"
                                                            aria-label={
                                                                `Manage workflow for defect ${defect.id}`
                                                            }
                                                            onClick={() =>
                                                                toggleWorkflow(
                                                                    defect,
                                                                )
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

                            {data.totalPages > 0 && (
                                <div className="dt-defect-pagination">
                                    <button
                                        type="button"
                                        className="dt-defect-secondary-button"
                                        disabled={
                                            page === 0 ||
                                            loading
                                        }
                                        onClick={() => {
                                            setSelectedDefect(null)

                                            setPage(value =>
                                                Math.max(
                                                    0,
                                                    value - 1,
                                                ),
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
                                            page + 1 >=
                                            data.totalPages ||
                                            loading
                                        }
                                        onClick={() => {
                                            setSelectedDefect(null)

                                            setPage(
                                                value => value + 1,
                                            )
                                        }}
                                    >
                                        Next
                                    </button>
                                </div>
                            )}
                        </>
                    )}
                </div>
            )}
        </section>
    )
}
