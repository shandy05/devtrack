
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import { Link, Navigate } from 'react-router'

import {
    ArrowLeft,
    ChevronLeft,
    ChevronRight,
    RefreshCw,
    Search,
    ShieldCheck,
} from 'lucide-react'

import { useAuth } from '../auth/AuthContext'

import './adminAuditHistory.css'

// ==========================================
// TYPES
// ==========================================

type AuditAction =
    | 'ROLE_CHANGED'
    | 'ACCOUNT_ENABLED'
    | 'ACCOUNT_DISABLED'

interface AdminAuditEntry {
    id: number
    actorUserId: number
    actorEmail: string
    targetUserId: number
    targetEmail: string
    actionType: AuditAction
    previousValue: string
    newValue: string
    createdAt: string
}

interface AdminAuditPage {
    entries: AdminAuditEntry[]
    totalEntries: number
    page: number
    size: number
    hasNext: boolean
}

type ActionFilter = AuditAction | 'ALL'

const PAGE_SIZE = 10

// ==========================================
// HELPERS
// ==========================================

function formatAction(action: AuditAction): string {
    switch (action) {
        case 'ROLE_CHANGED':
            return 'Role Changed'

        case 'ACCOUNT_ENABLED':
            return 'Account Enabled'

        case 'ACCOUNT_DISABLED':
            return 'Account Disabled'
    }
}

function formatValue(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string): string {
    const date = new Date(value)

    if (Number.isNaN(date.getTime())) {
        return 'Unknown date'
    }

    return date.toLocaleString('en-IN', {
        dateStyle: 'medium',
        timeStyle: 'medium',
    })
}

function getErrorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to load audit history.'
}

// ==========================================
// ADMIN AUDIT HISTORY PAGE
// ==========================================

export default function AdminAuditHistoryPage() {
    const { user, token } = useAuth()

    const [page, setPage] = useState(0)

    const [auditData, setAuditData] =
        useState<AdminAuditPage | null>(null)

    const [loading, setLoading] = useState(true)

    const [error, setError] = useState('')

    const [refreshKey, setRefreshKey] = useState(0)

    const [search, setSearch] = useState('')

    const [actionFilter, setActionFilter] =
        useState<ActionFilter>('ALL')

    // ==========================================
    // FETCH PAGINATED AUDIT HISTORY
    // ==========================================

    useEffect(() => {
        if (
            !token ||
            user?.role !== 'ADMIN'
        ) {
            return
        }

        const controller = new AbortController()

        async function loadAuditHistory() {
            setLoading(true)
            setError('')

            try {
                const response = await fetch(
                    `/api/admin/audit-logs?page=${page}&size=${PAGE_SIZE}`,
                    {
                        method: 'GET',
                        headers: {
                            Accept: 'application/json',
                            Authorization: `Bearer ${token}`,
                        },
                        signal: controller.signal,
                    },
                )

                if (!response.ok) {
                    if (response.status === 401) {
                        throw new Error(
                            'Your session has expired. Please sign in again.',
                        )
                    }

                    if (response.status === 403) {
                        throw new Error(
                            'Administrator access is required.',
                        )
                    }

                    throw new Error(
                        `Unable to load audit history (HTTP ${response.status}).`,
                    )
                }

                const data =
                    await response.json() as AdminAuditPage

                if (
                    !Array.isArray(data.entries) ||
                    typeof data.totalEntries !== 'number'
                ) {
                    throw new Error(
                        'Invalid audit history response.',
                    )
                }

                if (!controller.signal.aborted) {
                    setAuditData(data)
                }
            } catch (caught) {
                if (!controller.signal.aborted) {
                    setError(getErrorMessage(caught))
                }
            } finally {
                if (!controller.signal.aborted) {
                    setLoading(false)
                }
            }
        }

        void loadAuditHistory()

        return () => {
            controller.abort()
        }
    }, [
        token,
        user?.role,
        page,
        refreshKey,
    ])

    // ==========================================
    // FILTER THE CURRENT PAGE
    // ==========================================

    const filteredEntries = useMemo(() => {
        const term = search.trim().toLowerCase()

        return (auditData?.entries ?? []).filter(entry => {
            const matchesAction =
                actionFilter === 'ALL' ||
                entry.actionType === actionFilter

            const matchesSearch =
                !term ||
                entry.actorEmail
                    .toLowerCase()
                    .includes(term) ||
                entry.targetEmail
                    .toLowerCase()
                    .includes(term) ||
                String(entry.id).includes(term) ||
                entry.previousValue
                    .toLowerCase()
                    .includes(term) ||
                entry.newValue
                    .toLowerCase()
                    .includes(term)

            return matchesAction && matchesSearch
        })
    }, [
        auditData,
        actionFilter,
        search,
    ])

    const totalEntries = auditData?.totalEntries ?? 0

    const totalPages = Math.max(
        1,
        Math.ceil(totalEntries / PAGE_SIZE),
    )

    // ==========================================
    // ACCESS CONTROL
    // ==========================================

    if (!user) {
        return null
    }

    if (user.role !== 'ADMIN') {
        return (
            <Navigate
                to="/dashboard"
                replace
            />
        )
    }

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <main className="dt-audit-page">

            {/* PAGE HEADER */}

            <header className="dt-audit-header">
                <div>
                    <Link
                        to="/admin"
                        className="dt-audit-back"
                    >
                        <ArrowLeft size={16} />
                        Admin Dashboard
                    </Link>

                    <p className="dt-audit-eyebrow">
                        DEVTRACK ADMINISTRATION
                    </p>

                    <h1>Admin Audit History</h1>

                    <p>
                        Review account and role changes
                        performed by administrators.
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-audit-button"
                    disabled={loading}
                    onClick={() =>
                        setRefreshKey(value => value + 1)
                    }
                >
                    <RefreshCw size={16} />
                    Refresh
                </button>
            </header>

            {/* SUMMARY */}

            <section className="dt-audit-summary">
                <div className="dt-audit-summary-icon">
                    <ShieldCheck size={23} />
                </div>

                <div>
                    <span>Recorded Administrative Actions</span>

                    <strong>
                        {loading && !auditData
                            ? '—'
                            : totalEntries.toLocaleString()}
                    </strong>
                </div>
            </section>

            {/* MAIN CARD */}

            <section className="dt-audit-card">

                <div className="dt-audit-card-heading">
                    <div>
                        <h2>Activity Log</h2>

                        <p>
                            Most recent administrative
                            actions appear first.
                        </p>
                    </div>
                </div>

                {/* FILTERS */}

                <div className="dt-audit-filters">

                    <div className="dt-audit-field">
                        <label htmlFor="audit-search">
                            Search Current Page
                        </label>

                        <div className="dt-audit-search">
                            <Search size={17} />

                            <input
                                id="audit-search"
                                type="search"
                                placeholder="Admin, user, ID, or value"
                                value={search}
                                onChange={event =>
                                    setSearch(
                                        event.target.value,
                                    )
                                }
                            />
                        </div>
                    </div>

                    <div className="dt-audit-field">
                        <label htmlFor="audit-action">
                            Action Type
                        </label>

                        <select
                            id="audit-action"
                            value={actionFilter}
                            onChange={event =>
                                setActionFilter(
                                    event.target.value as ActionFilter,
                                )
                            }
                        >
                            <option value="ALL">
                                All Actions
                            </option>

                            <option value="ROLE_CHANGED">
                                Role Changed
                            </option>

                            <option value="ACCOUNT_ENABLED">
                                Account Enabled
                            </option>

                            <option value="ACCOUNT_DISABLED">
                                Account Disabled
                            </option>
                        </select>
                    </div>

                </div>

                <p className="dt-audit-filter-hint">
                    Search and action filters apply to
                    the current page of results.
                </p>

                {/* LOADING */}

                {loading && (
                    <div
                        className="dt-audit-state"
                        role="status"
                    >
                        Loading audit records...
                    </div>
                )}

                {/* ERROR */}

                {!loading && error && (
                    <div
                        className="dt-audit-error"
                        role="alert"
                    >
                        <strong>
                            Unable to load audit history
                        </strong>

                        <p>{error}</p>

                        <button
                            type="button"
                            className="dt-audit-button"
                            onClick={() =>
                                setRefreshKey(value => value + 1)
                            }
                        >
                            Retry
                        </button>
                    </div>
                )}

                {/* TABLE */}

                {!loading && !error && (
                    <>
                        <div className="dt-audit-table-wrap">
                            <table className="dt-audit-table">
                                <thead>
                                    <tr>
                                        <th>Audit ID</th>
                                        <th>Administrator</th>
                                        <th>Affected User</th>
                                        <th>Action</th>
                                        <th>Previous</th>
                                        <th>New</th>
                                        <th>Date &amp; Time</th>
                                    </tr>
                                </thead>

                                <tbody>
                                    {filteredEntries.map(entry => (
                                        <tr key={entry.id}>
                                            <td>
                                                #{entry.id}
                                            </td>

                                            <td>
                                                <span className="dt-audit-email">
                                                    {entry.actorEmail}
                                                </span>
                                            </td>

                                            <td>
                                                <span className="dt-audit-email">
                                                    {entry.targetEmail}
                                                </span>
                                            </td>

                                            <td>
                                                <span
                                                    className={
                                                        'dt-audit-action ' +
                                                        (
                                                            entry.actionType === 'ROLE_CHANGED'
                                                                ? 'dt-audit-role'
                                                                : entry.actionType === 'ACCOUNT_ENABLED'
                                                                    ? 'dt-audit-enabled'
                                                                    : 'dt-audit-disabled'
                                                        )
                                                    }
                                                >
                                                    {formatAction(
                                                        entry.actionType,
                                                    )}
                                                </span>
                                            </td>

                                            <td>
                                                {formatValue(
                                                    entry.previousValue,
                                                )}
                                            </td>

                                            <td>
                                                <strong>
                                                    {formatValue(
                                                        entry.newValue,
                                                    )}
                                                </strong>
                                            </td>

                                            <td>
                                                {formatDate(
                                                    entry.createdAt,
                                                )}
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>

                        {filteredEntries.length === 0 && (
                            <div className="dt-audit-state">
                                {totalEntries === 0
                                    ? 'No administrative actions have been recorded yet.'
                                    : 'No records on this page match the selected filters.'}
                            </div>
                        )}

                        {/* PAGINATION */}

                        <footer className="dt-audit-footer">
                            <div>
                                <strong>
                                    Page {page + 1} of {totalPages}
                                </strong>

                                <span>
                                    {totalEntries} total records
                                </span>
                            </div>

                            <div className="dt-audit-pagination">
                                <button
                                    type="button"
                                    className="dt-audit-button"
                                    disabled={page === 0}
                                    onClick={() =>
                                        setPage(previous =>
                                            Math.max(0, previous - 1),
                                        )
                                    }
                                >
                                    <ChevronLeft size={16} />
                                    Previous
                                </button>

                                <button
                                    type="button"
                                    className="dt-audit-button"
                                    disabled={
                                        !auditData?.hasNext
                                    }
                                    onClick={() =>
                                        setPage(previous =>
                                            previous + 1,
                                        )
                                    }
                                >
                                    Next
                                    <ChevronRight size={16} />
                                </button>
                            </div>
                        </footer>
                    </>
                )}
            </section>
        </main>
    )
}
