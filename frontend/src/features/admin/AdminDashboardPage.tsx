
import {
    useEffect,
    useMemo,
    useState,
} from 'react'

import {
    Link,
    Navigate,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import {
    getDashboardStats,
} from '../../services/dashboardService'

import type {
    DashboardStatsResponse,
} from '../../services/dashboardService'

import {
    getAdminUsers,
    updateAdminUserRole,
    updateAdminUserStatus,
} from '../../services/adminService'

import type {
    AdminUser,
    AdminUserRole,
    EditableUserRole,
} from '../../services/adminService'

import './adminDashboard.css'

// ==========================================
// TYPES
// ==========================================

type AdminMode = 'overview' | 'users'

interface Props {
    mode?: AdminMode
}

type StatusFilter =
    | 'ALL'
    | 'ACTIVE'
    | 'DISABLED'

// ==========================================
// ROLE OPTIONS
// ==========================================

const roles: AdminUserRole[] = [
    'ADMIN',
    'PROJECT_MANAGER',
    'DEVELOPER',
    'TESTER',
]

const editableRoles: EditableUserRole[] = [
    'PROJECT_MANAGER',
    'DEVELOPER',
    'TESTER',
]

// ==========================================
// HELPERS
// ==========================================

function readableRole(role: string): string {
    return role
        .replaceAll('_', ' ')
        .toLowerCase()
        .replace(/\b\w/g, letter =>
            letter.toUpperCase(),
        )
}

function getErrorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred.'
}

// ==========================================
// ADMIN DASHBOARD
// ==========================================

export default function AdminDashboardPage({
    mode = 'overview',
}: Props) {
    const { user, token } = useAuth()

    // ==========================================
    // PLATFORM STATE
    // ==========================================

    const [users, setUsers] = useState<AdminUser[]>([])

    const [stats, setStats] =
        useState<DashboardStatsResponse | null>(null)

    const [completedUsersKey, setCompletedUsersKey] =
        useState<string | null>(null)

    const [completedStatsKey, setCompletedStatsKey] =
        useState<string | null>(null)

    const [error, setError] = useState('')

    const [statsError, setStatsError] =
        useState('')

    const [refreshKey, setRefreshKey] =
        useState(0)

    // A refresh or authentication change makes old results stale.
    const usersRequestKey = JSON.stringify([
        token, user?.id, user?.role, refreshKey,
    ])
    const statsRequestKey = JSON.stringify([
        mode, token, user?.id, user?.role, refreshKey,
    ])
    const loading =
        user?.role === 'ADMIN' &&
        Boolean(token) &&
        completedUsersKey !== usersRequestKey
    const statsLoading =
        mode === 'overview' &&
        user?.role === 'ADMIN' &&
        Boolean(token) &&
        completedStatsKey !== statsRequestKey

    // ==========================================
    // USER MANAGEMENT STATE
    // ==========================================

    const [search, setSearch] = useState('')

    const [roleFilter, setRoleFilter] =
        useState<AdminUserRole | ''>('')

    const [statusFilter, setStatusFilter] =
        useState<StatusFilter>('ALL')

    const [savingUserId, setSavingUserId] =
        useState<number | null>(null)

    const [actionError, setActionError] =
        useState('')

    const [actionSuccess, setActionSuccess] =
        useState('')

    // ==========================================
    // LOAD USERS
    // ==========================================

    useEffect(() => {
        if (user?.role !== 'ADMIN' || !token) {
            return
        }

        const controller = new AbortController()

        void getAdminUsers(token, controller.signal)
            .then(data => {
                if (controller.signal.aborted) return

                setUsers(data)
                setError('')
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setError(getErrorMessage(caught))
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setCompletedUsersKey(usersRequestKey)
                }
            })

        return () => controller.abort()
    }, [token, user?.role, usersRequestKey])

    // ==========================================
    // LOAD PLATFORM STATISTICS
    // ==========================================

    useEffect(() => {
        if (
            mode !== 'overview' ||
            user?.role !== 'ADMIN' ||
            !token
        ) {
            return
        }

        const controller = new AbortController()

        void getDashboardStats(token, controller.signal)
            .then(data => {
                if (controller.signal.aborted) return

                setStats(data)
                setStatsError('')
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setStatsError(getErrorMessage(caught))
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setCompletedStatsKey(statsRequestKey)
                }
            })

        return () => controller.abort()
    }, [mode, token, user?.role, statsRequestKey])

    // ==========================================
    // FILTER USERS
    // ==========================================

    const filteredUsers = useMemo(() => {
        const term = search
            .trim()
            .toLowerCase()

        return users.filter(account => {
            const matchesSearch =
                !term ||
                account.fullName
                    .toLowerCase()
                    .includes(term) ||
                account.email
                    .toLowerCase()
                    .includes(term) ||
                String(account.id).includes(term)

            const matchesRole =
                !roleFilter ||
                account.role === roleFilter

            const matchesStatus =
                statusFilter === 'ALL' ||
                (
                    statusFilter === 'ACTIVE' &&
                    account.enabled
                ) ||
                (
                    statusFilter === 'DISABLED' &&
                    !account.enabled
                )

            return (
                matchesSearch &&
                matchesRole &&
                matchesStatus
            )
        })
    }, [
        users,
        search,
        roleFilter,
        statusFilter,
    ])

    // ==========================================
    // USER STATISTICS
    // ==========================================

    const activeUsers = users.filter(
        account => account.enabled,
    ).length

    const disabledUsers =
        users.length - activeUsers

    const roleCounts = roles.map(role => ({
        role,
        count: users.filter(
            account => account.role === role,
        ).length,
    }))

    // ==========================================
    // REFRESH DATA
    // ==========================================

    function refreshData(): void {
        setActionError('')
        setActionSuccess('')

        setRefreshKey(previous => previous + 1)
    }

    // ==========================================
    // UPDATE ROLE
    // ==========================================

    async function handleRoleChange(
        account: AdminUser,
        newRole: EditableUserRole,
    ): Promise<void> {
        if (
            !token ||
            account.role === 'ADMIN' ||
            account.id === user?.id ||
            savingUserId !== null ||
            newRole === account.role
        ) {
            return
        }

        const confirmed = window.confirm(
            `Change ${account.fullName}'s role from ` +
            `${readableRole(account.role)} to ` +
            `${readableRole(newRole)}?\n\n` +
            'Users with active project memberships ' +
            'cannot have their platform role changed.',
        )

        if (!confirmed) {
            return
        }

        setSavingUserId(account.id)
        setActionError('')
        setActionSuccess('')

        try {
            const updated = await updateAdminUserRole(
                token,
                account.id,
                newRole,
            )

            setUsers(previous =>
                previous.map(existing =>
                    existing.id === updated.id
                        ? updated
                        : existing,
                ),
            )

            setActionSuccess(
                `${account.fullName}'s role was updated to ` +
                `${readableRole(updated.role)}.`,
            )
        } catch (caught) {
            setActionError(
                getErrorMessage(caught),
            )
        } finally {
            setSavingUserId(null)
        }
    }

    // ==========================================
    // ENABLE / DISABLE ACCOUNT
    // ==========================================

    async function handleStatusChange(
        account: AdminUser,
    ): Promise<void> {
        if (
            !token ||
            account.role === 'ADMIN' ||
            account.id === user?.id ||
            savingUserId !== null
        ) {
            return
        }

        const newStatus = !account.enabled

        const action = newStatus
            ? 'enable'
            : 'disable'

        const confirmed = window.confirm(
            `Are you sure you want to ${action} ` +
            `${account.fullName}'s account?\n\n` +
            (
                newStatus
                    ? 'The user will regain account access.'
                    : 'The user will lose access to authenticated application features.'
            ),
        )

        if (!confirmed) {
            return
        }

        setSavingUserId(account.id)
        setActionError('')
        setActionSuccess('')

        try {
            const updated =
                await updateAdminUserStatus(
                    token,
                    account.id,
                    newStatus,
                )

            setUsers(previous =>
                previous.map(existing =>
                    existing.id === updated.id
                        ? updated
                        : existing,
                ),
            )

            setActionSuccess(
                `${account.fullName}'s account was ` +
                `${updated.enabled ? 'enabled' : 'disabled'}.`,
            )
        } catch (caught) {
            setActionError(
                getErrorMessage(caught),
            )
        } finally {
            setSavingUserId(null)
        }
    }

    // ==========================================
    // ROLE ACCESS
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
    // METRICS
    // ==========================================

    const metrics = [
        {
            label: 'Total Users',
            value: users.length,
        },
        {
            label: 'Total Projects',
            value: stats?.totalProjects,
        },
        {
            label: 'Total Defects',
            value: stats?.totalDefects,
        },
        {
            label: 'Open Defects',
            value: stats?.openDefects,
        },
        {
            label: 'Total Releases',
            value: stats?.totalReleases,
        },
    ]

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <main className="dt-admin-page">

            {/* HEADER */}

            <header className="dt-admin-header">
                <div>
                    <p className="dt-admin-eyebrow">
                        DEVTRACK ADMINISTRATION
                    </p>

                    <h1>
                        {mode === 'overview'
                            ? 'Admin Dashboard'
                            : 'User Management'}
                    </h1>

                    <p>
                        {mode === 'overview'
                            ? 'Monitor platform users, projects, defects, and releases.'
                            : 'Manage user roles and account access.'}
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-admin-secondary-button"
                    onClick={refreshData}
                    disabled={
                        loading ||
                        statsLoading ||
                        savingUserId !== null
                    }
                >
                    Refresh Data
                </button>
            </header>

            {/* NAVIGATION */}

            <nav
                className="dt-admin-tabs"
                aria-label="Admin sections"
            >
                <Link
                    to="/admin"
                    className={
                        mode === 'overview'
                            ? 'dt-admin-tab dt-admin-tab-active'
                            : 'dt-admin-tab'
                    }
                >
                    Platform Overview
                </Link>

                <Link
                    to="/admin/users"
                    className={
                        mode === 'users'
                            ? 'dt-admin-tab dt-admin-tab-active'
                            : 'dt-admin-tab'
                    }
                >
                    User Directory
                </Link>
            </nav>

            {/* LOADING */}

            {loading && (
                <div
                    className="dt-admin-message"
                    role="status"
                >
                    Loading registered users...
                </div>
            )}

            {/* USER API ERROR */}

            {!loading && error && (
                <div
                    className="dt-admin-error"
                    role="alert"
                >
                    <strong>
                        Unable to load Admin User Directory
                    </strong>

                    <p>{error}</p>

                    <button
                        type="button"
                        className="dt-admin-secondary-button"
                        onClick={refreshData}
                    >
                        Try Again
                    </button>
                </div>
            )}

            {!loading && !error && (
                <>
                    {/* PLATFORM METRICS */}

                    {mode === 'overview' && (
                        <>
                            <section
                                className="dt-admin-metrics"
                                aria-label="Platform statistics"
                            >
                                {metrics.map(metric => (
                                    <article
                                        className="dt-admin-metric"
                                        key={metric.label}
                                    >
                                        <span>
                                            {metric.label}
                                        </span>

                                        <strong>
                                            {metric.value ?? '—'}
                                        </strong>
                                    </article>
                                ))}
                            </section>

                            {statsLoading && (
                                <p role="status">
                                    Loading platform statistics...
                                </p>
                            )}

                            {!statsLoading && statsError && (
                                <div
                                    className="dt-admin-error"
                                    role="alert"
                                >
                                    Platform statistics could not be loaded:
                                    {' '}
                                    {statsError}
                                </div>
                            )}

                            {/* ACCOUNT OVERVIEW */}

                            <section className="dt-admin-panels">
                                <article className="dt-admin-card">
                                    <h2>
                                        Users by Role
                                    </h2>

                                    <p>
                                        Current registered user roles.
                                    </p>

                                    <div className="dt-admin-role-list">
                                        {roleCounts.map(item => (
                                            <div
                                                key={item.role}
                                                className="dt-admin-role-row"
                                            >
                                                <span>
                                                    {readableRole(
                                                        item.role,
                                                    )}
                                                </span>

                                                <strong>
                                                    {item.count}
                                                </strong>
                                            </div>
                                        ))}
                                    </div>
                                </article>

                                <article className="dt-admin-card">
                                    <h2>
                                        Account Status
                                    </h2>

                                    <p>
                                        Current account availability.
                                    </p>

                                    <div className="dt-admin-role-list">
                                        <div className="dt-admin-role-row">
                                            <span>Active Users</span>
                                            <strong>{activeUsers}</strong>
                                        </div>

                                        <div className="dt-admin-role-row">
                                            <span>Disabled Users</span>
                                            <strong>{disabledUsers}</strong>
                                        </div>

                                        <div className="dt-admin-role-row">
                                            <span>Total Users</span>
                                            <strong>{users.length}</strong>
                                        </div>
                                    </div>
                                </article>
                            </section>

                            <section className="dt-admin-card">
                                <h2>
                                    Platform Administration
                                </h2>

                                <p>
                                    Manage user permissions and
                                    inspect project activity.
                                </p>

                                <div className="dt-admin-action-links">
                                    <Link
                                        className="dt-admin-primary-link"
                                        to="/admin/users"
                                    >
                                        Manage Users
                                    </Link>

                                    <Link
                                        className="dt-admin-secondary-link"
                                        to="/projects"
                                    >
                                        View Projects
                                    </Link>
                                </div>
                            </section>
                        </>
                    )}

                    {/* USER DIRECTORY */}

                    {mode === 'users' && (
                        <section className="dt-admin-card">

                            <div className="dt-admin-section-top">
                                <div>
                                    <h2>
                                        Registered Users
                                    </h2>

                                    <p>
                                        {filteredUsers.length} matching
                                        {' '}accounts
                                    </p>
                                </div>
                            </div>

                            {/* ACTION MESSAGES */}

                            {actionSuccess && (
                                <div
                                    className="dt-admin-message"
                                    role="status"
                                    style={{
                                        background: '#ecfdf5',
                                        color: '#166534',
                                        borderColor: '#a7f3d0',
                                    }}
                                >
                                    {actionSuccess}
                                </div>
                            )}

                            {actionError && (
                                <div
                                    className="dt-admin-error"
                                    role="alert"
                                >
                                    <strong>
                                        Unable to save changes
                                    </strong>

                                    <p>{actionError}</p>
                                </div>
                            )}

                            {/* SEARCH AND FILTERS */}

                            <div className="dt-admin-filters">

                                <div className="dt-admin-field">
                                    <label htmlFor="admin-user-search">
                                        Search Users
                                    </label>

                                    <input
                                        id="admin-user-search"
                                        type="search"
                                        value={search}
                                        placeholder="Name, email, or user ID"
                                        onChange={event =>
                                            setSearch(
                                                event.target.value,
                                            )
                                        }
                                    />
                                </div>

                                <div className="dt-admin-field">
                                    <label htmlFor="admin-role-filter">
                                        Role
                                    </label>

                                    <select
                                        id="admin-role-filter"
                                        value={roleFilter}
                                        onChange={event =>
                                            setRoleFilter(
                                                event.target.value as
                                                AdminUserRole | '',
                                            )
                                        }
                                    >
                                        <option value="">
                                            All Roles
                                        </option>

                                        {roles.map(role => (
                                            <option
                                                key={role}
                                                value={role}
                                            >
                                                {readableRole(role)}
                                            </option>
                                        ))}
                                    </select>
                                </div>

                                <div className="dt-admin-field">
                                    <label htmlFor="admin-status-filter">
                                        Status
                                    </label>

                                    <select
                                        id="admin-status-filter"
                                        value={statusFilter}
                                        onChange={event =>
                                            setStatusFilter(
                                                event.target.value as
                                                StatusFilter,
                                            )
                                        }
                                    >
                                        <option value="ALL">
                                            All Accounts
                                        </option>

                                        <option value="ACTIVE">
                                            Active
                                        </option>

                                        <option value="DISABLED">
                                            Disabled
                                        </option>
                                    </select>
                                </div>

                            </div>

                            {/* USER TABLE */}

                            <div className="dt-admin-table-wrap">
                                <table className="dt-admin-table">
                                    <thead>
                                        <tr>
                                            <th>User ID</th>
                                            <th>Name</th>
                                            <th>Email</th>
                                            <th>Role</th>
                                            <th>Status</th>
                                            <th>Actions</th>
                                        </tr>
                                    </thead>

                                    <tbody>
                                        {filteredUsers.map(account => {
                                            const protectedAccount =
                                                account.role === 'ADMIN' ||
                                                account.id === user.id

                                            const saving =
                                                savingUserId === account.id

                                            return (
                                                <tr key={account.id}>

                                                    <td>
                                                        #{account.id}
                                                    </td>

                                                    <td>
                                                        <strong>
                                                            {account.fullName}
                                                        </strong>
                                                    </td>

                                                    <td>
                                                        {account.email}
                                                    </td>

                                                    {/* EDIT ROLE */}

                                                    <td>
                                                        {protectedAccount ? (
                                                            <strong>
                                                                {readableRole(
                                                                    account.role,
                                                                )}
                                                            </strong>
                                                        ) : (
                                                            <select
                                                                aria-label={
                                                                    `Change role for ${account.fullName}`
                                                                }
                                                                value={account.role}
                                                                disabled={
                                                                    savingUserId !== null
                                                                }
                                                                onChange={event => {
                                                                    void handleRoleChange(
                                                                        account,
                                                                        event.target.value as
                                                                        EditableUserRole,
                                                                    )
                                                                }}
                                                                style={{
                                                                    padding: '0.55rem',
                                                                    border: '1px solid #cbd5e1',
                                                                    borderRadius: '0.5rem',
                                                                    background: '#fff',
                                                                    color: '#334155',
                                                                    maxWidth: '190px',
                                                                }}
                                                            >
                                                                {editableRoles.map(
                                                                    role => (
                                                                        <option
                                                                            key={role}
                                                                            value={role}
                                                                        >
                                                                            {readableRole(
                                                                                role,
                                                                            )}
                                                                        </option>
                                                                    ),
                                                                )}
                                                            </select>
                                                        )}
                                                    </td>

                                                    {/* ACCOUNT STATUS */}

                                                    <td>
                                                        <span
                                                            className={
                                                                account.enabled
                                                                    ? 'dt-admin-status dt-admin-status-active'
                                                                    : 'dt-admin-status dt-admin-status-disabled'
                                                            }
                                                        >
                                                            {account.enabled
                                                                ? 'Active'
                                                                : 'Disabled'}
                                                        </span>
                                                    </td>

                                                    {/* ACCOUNT ACTION */}

                                                    <td>
                                                        {protectedAccount ? (
                                                            <span
                                                                style={{
                                                                    color: '#94a3b8',
                                                                    fontSize: '0.8rem',
                                                                }}
                                                            >
                                                                Protected
                                                            </span>
                                                        ) : (
                                                            <button
                                                                type="button"
                                                                className="dt-admin-secondary-button"
                                                                disabled={
                                                                    savingUserId !== null
                                                                }
                                                                onClick={() => {
                                                                    void handleStatusChange(
                                                                        account,
                                                                    )
                                                                }}
                                                            >
                                                                {saving
                                                                    ? 'Saving...'
                                                                    : account.enabled
                                                                        ? 'Disable Account'
                                                                        : 'Enable Account'}
                                                            </button>
                                                        )}
                                                    </td>

                                                </tr>
                                            )
                                        })}
                                    </tbody>
                                </table>
                            </div>

                            {filteredUsers.length === 0 && (
                                <div className="dt-admin-empty">
                                    No users match the selected filters.
                                </div>
                            )}

                            <p className="dt-admin-readonly-note">
                                Administrator accounts are protected.
                                Role changes are restricted when a
                                user has active project memberships.
                                All changes are validated by the
                                Spring Boot backend.
                            </p>

                        </section>
                    )}
                </>
            )}
        </main>
    )
}
