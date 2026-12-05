
import type { ReactNode } from 'react'

import {
    Link,
    useLocation,
    useNavigate,
} from 'react-router'

import './devTrackShell.css'

// ==========================================
// TYPES
// ==========================================

type UserRole =
    | 'ADMIN'
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'

interface ShellUser {
    fullName: string
    email: string
    role: UserRole
}

interface Props {
    user: ShellUser
    onLogout: () => void
    children: ReactNode
}

type MenuId =
    | 'overview'
    | 'projects'
    | 'defects'
    | 'releases'
    | 'members'
    | 'assigned'
    | 'activity'
    | 'comments'
    | 'readiness'
    | 'admin'
    | 'adminUsers'
    | 'adminAudit'
    | 'tester'
    | 'testerProjects'
    | 'testerDefects'
    | 'testerVerification'
    | 'testerReleases'

interface MenuItem {
    id: MenuId
    label: string
    code: string
    href: string
}

// ==========================================
// GENERAL WORKSPACE NAVIGATION
// ==========================================

const workspaceItems: MenuItem[] = [
    {
        id: 'overview',
        label: 'Overview',
        code: 'O',
        href: '/dashboard',
    },
    {
        id: 'projects',
        label: 'Projects',
        code: 'P',
        href: '/projects',
    },
    {
        id: 'defects',
        label: 'Defects',
        code: 'D',
        href: '/dashboard?view=defects',
    },
    {
        id: 'releases',
        label: 'Releases',
        code: 'R',
        href: '/dashboard?view=releases',
    },
]

// ==========================================
// GENERAL MANAGEMENT
// ==========================================

const managementItems: MenuItem[] = [
    {
        id: 'members',
        label: 'Project Members',
        code: 'M',
        href: '/dashboard?view=members',
    },
    {
        id: 'assigned',
        label: 'Assigned to Me',
        code: 'A',
        href: '/assigned-to-me',
    },
    {
        id: 'activity',
        label: 'Activity History',
        code: 'H',
        href: '/dashboard?view=activity',
    },
    {
        id: 'comments',
        label: 'Comments',
        code: 'C',
        href: '/dashboard?view=comments',
    },
    {
        id: 'readiness',
        label: 'Release Readiness',
        code: '✓',
        href: '/dashboard?view=readiness',
    },
]

// ==========================================
// ADMIN NAVIGATION
// ==========================================

const adminItems: MenuItem[] = [
    {
        id: 'admin',
        label: 'Admin Dashboard',
        code: 'A',
        href: '/admin',
    },
    {
        id: 'adminUsers',
        label: 'User Directory',
        code: 'U',
        href: '/admin/users',
    },
    {
        id: 'adminAudit',
        label: 'Audit History',
        code: 'H',
        href: '/admin/audit-logs',
    },
]

const adminOversightItems: MenuItem[] = [
    {
        id: 'projects',
        label: 'All Projects',
        code: 'P',
        href: '/projects',
    },
    {
        id: 'defects',
        label: 'Defect Oversight',
        code: 'D',
        href: '/dashboard?view=defects',
    },
    {
        id: 'releases',
        label: 'Release Oversight',
        code: 'R',
        href: '/dashboard?view=releases',
    },
    {
        id: 'members',
        label: 'Project Members',
        code: 'M',
        href: '/dashboard?view=members',
    },
    {
        id: 'readiness',
        label: 'Release Readiness',
        code: '✓',
        href: '/dashboard?view=readiness',
    },
]

// ==========================================
// TESTER NAVIGATION
// ==========================================

const testerWorkspaceItems: MenuItem[] = [
    {
        id: 'tester',
        label: 'Tester Dashboard',
        code: 'T',
        href: '/tester',
    },
    {
        id: 'testerProjects',
        label: 'My Projects',
        code: 'P',
        href: '/projects',
    },
]

const testerWorkflowItems: MenuItem[] = [
    {
        id: 'testerDefects',
        label: 'Defect Testing',
        code: 'D',
        href: '/tester?view=defects',
    },
    {
        id: 'testerVerification',
        label: 'Verification Queue',
        code: 'V',
        href: '/tester/verification',
    },
    {
        id: 'testerReleases',
        label: 'Release Validation',
        code: 'R',
        href: '/tester?view=releases',
    },
]

// ==========================================
// ROLE-BASED MANAGEMENT NAVIGATION
// ==========================================

function getManagementItems(
    role: UserRole,
): MenuItem[] {
    return managementItems.filter(item =>
        item.id !== 'assigned' ||
        role === 'DEVELOPER',
    )
}

// ==========================================
// ACTIVE MENU ITEM
// ==========================================

function getActiveItem(
    pathname: string,
    search: string,
    role: UserRole,
): MenuId {

    // Administrator.

    if (pathname === '/admin') {
        return 'admin'
    }

    if (
        pathname === '/admin/users' ||
        pathname.startsWith('/admin/users/')
    ) {
        return 'adminUsers'
    }

    if (
        pathname === '/admin/audit-logs' ||
        pathname.startsWith('/admin/audit-logs/')
    ) {
        return 'adminAudit'
    }

    // Tester verification queue.

    if (pathname === '/tester/verification') {
        return 'testerVerification'
    }

    // Tester dashboard views.

    if (pathname === '/tester') {
        const view = new URLSearchParams(
            search,
        ).get('view')

        if (view === 'defects') {
            return 'testerDefects'
        }

        if (view === 'releases') {
            return 'testerReleases'
        }

        return 'tester'
    }

    // Developer assignments.

    if (pathname === '/assigned-to-me') {
        return 'assigned'
    }

    // Dashboard sections.

    if (pathname === '/dashboard') {
        const view = new URLSearchParams(
            search,
        ).get('view')

        const availableViews: MenuId[] = [
            'overview',
            'projects',
            'defects',
            'releases',
            'members',
            'activity',
            'comments',
            'readiness',
        ]

        if (
            view &&
            availableViews.includes(view as MenuId)
        ) {
            return view as MenuId
        }

        return role === 'ADMIN'
            ? 'admin'
            : role === 'TESTER'
                ? 'tester'
                : 'overview'
    }

    // Project release pages.

    if (
        /^\/projects\/\d+\/releases(?:\/|$)/.test(
            pathname,
        )
    ) {
        return role === 'TESTER'
            ? 'testerReleases'
            : 'releases'
    }

    // Project defect pages.

    if (
        /^\/projects\/\d+\/defects(?:\/|$)/.test(
            pathname,
        )
    ) {
        return role === 'TESTER'
            ? 'testerDefects'
            : 'defects'
    }

    // Project members.

    if (
        /^\/projects\/\d+\/members(?:\/|$)/.test(
            pathname,
        )
    ) {
        return role === 'TESTER'
            ? 'testerProjects'
            : 'members'
    }

    // Projects.

    if (
        pathname === '/projects' ||
        pathname.startsWith('/projects/')
    ) {
        return role === 'TESTER'
            ? 'testerProjects'
            : 'projects'
    }

    return role === 'ADMIN'
        ? 'admin'
        : role === 'TESTER'
            ? 'tester'
            : 'overview'
}

// ==========================================
// DETECT CURRENT PROJECT
// ==========================================

function getCurrentProjectId(
    pathname: string,
): number | null {
    const match =
        /^\/projects\/(\d+)(?:\/|$)/.exec(
            pathname,
        )

    if (!match) {
        return null
    }

    const id = Number(match[1])

    return Number.isSafeInteger(id) && id > 0
        ? id
        : null
}

// ==========================================
// PROJECT-AWARE DESTINATIONS
// ==========================================

function getNavigationHref(
    item: MenuItem,
    projectId: number | null,
): string {
    if (projectId !== null) {
        switch (item.id) {
            case 'defects':
            case 'testerDefects':
                return `/projects/${projectId}/defects`

            case 'releases':
            case 'testerReleases':
                return `/projects/${projectId}/releases`

            case 'members':
                return `/projects/${projectId}/members`

            default:
                break
        }
    }

    return item.href
}

// ==========================================
// NAVIGATION GROUP
// ==========================================

function NavigationGroup({
    heading,
    items,
    activeItem,
    projectId,
}: {
    heading: string
    items: MenuItem[]
    activeItem: MenuId
    projectId: number | null
}) {
    if (items.length === 0) {
        return null
    }

    return (
        <div className="dt-shell-nav-group">
            <p className="dt-shell-nav-heading">
                {heading}
            </p>

            {items.map(item => {
                const active = activeItem === item.id

                return (
                    <Link
                        key={item.id}
                        to={getNavigationHref(
                            item,
                            projectId,
                        )}
                        title={item.label}
                        className={
                            'dt-shell-nav-link' +
                            (
                                active
                                    ? ' dt-shell-nav-link-active'
                                    : ''
                            )
                        }
                        aria-current={
                            active ? 'page' : undefined
                        }
                    >
                        <span
                            className="dt-shell-nav-icon"
                            aria-hidden="true"
                        >
                            {item.code}
                        </span>

                        <span className="dt-shell-nav-label">
                            {item.label}
                        </span>
                    </Link>
                )
            })}
        </div>
    )
}

// ==========================================
// MAIN APPLICATION SHELL
// ==========================================

export default function DevTrackShell({
    user,
    onLogout,
    children,
}: Props) {
    const location = useLocation()
    const navigate = useNavigate()

    const isAdmin = user.role === 'ADMIN'
    const isTester = user.role === 'TESTER'

    const activeItem = getActiveItem(
        location.pathname,
        location.search,
        user.role,
    )

    const projectId = getCurrentProjectId(
        location.pathname,
    )

    const workspaceName = isAdmin
        ? 'Administration'
        : isTester
            ? 'Quality Assurance'
            : 'Project Workspace'

    function handleLogout(): void {
        onLogout()

        navigate('/login', {
            replace: true,
        })
    }

    return (
        <div className="dt-app-shell">

            {/* FIXED SIDEBAR */}

            <aside
                className="dt-shell-sidebar"
                aria-label={
                    isAdmin
                        ? 'DevTrack Admin sidebar'
                        : isTester
                            ? 'DevTrack Tester sidebar'
                            : 'DevTrack workspace sidebar'
                }
            >
                {/* BRAND */}

                <div className="dt-shell-brand">
                    <span className="dt-shell-brand-mark">
                        D
                    </span>

                    <div className="dt-shell-brand-text">
                        <strong>DevTrack</strong>
                        <span>{workspaceName}</span>
                    </div>
                </div>

                {/* ADMIN SIDEBAR */}

                {isAdmin ? (
                    <nav
                        className="dt-shell-navigation"
                        aria-label="Admin navigation"
                    >
                        <NavigationGroup
                            heading="ADMINISTRATION"
                            items={adminItems}
                            activeItem={activeItem}
                            projectId={projectId}
                        />

                        <NavigationGroup
                            heading="PLATFORM OVERSIGHT"
                            items={adminOversightItems}
                            activeItem={activeItem}
                            projectId={projectId}
                        />
                    </nav>
                ) : isTester ? (

                    /* TESTER SIDEBAR */

                    <nav
                        className="dt-shell-navigation"
                        aria-label="Tester navigation"
                    >
                        <NavigationGroup
                            heading="TESTING WORKSPACE"
                            items={testerWorkspaceItems}
                            activeItem={activeItem}
                            projectId={projectId}
                        />

                        <NavigationGroup
                            heading="QUALITY ASSURANCE"
                            items={testerWorkflowItems}
                            activeItem={activeItem}
                            projectId={projectId}
                        />
                    </nav>
                ) : (

                    /* MANAGER AND DEVELOPER SIDEBAR */

                    <nav
                        className="dt-shell-navigation"
                        aria-label="Workspace navigation"
                    >
                        <NavigationGroup
                            heading="WORKSPACE"
                            items={workspaceItems}
                            activeItem={activeItem}
                            projectId={projectId}
                        />

                        <NavigationGroup
                            heading="MANAGEMENT"
                            items={getManagementItems(
                                user.role,
                            )}
                            activeItem={activeItem}
                            projectId={projectId}
                        />
                    </nav>
                )}

                {/* ACCOUNT SECTION */}

                <div className="dt-shell-account">
                    <div className="dt-shell-account-details">
                        <strong>
                            {user.fullName}
                        </strong>

                        <span>
                            {user.role.replaceAll(
                                '_',
                                ' ',
                            )}
                        </span>
                    </div>

                    <button
                        type="button"
                        className="dt-shell-logout"
                        onClick={handleLogout}
                        title="Sign out"
                        aria-label="Sign out"
                    >
                        <span aria-hidden="true">
                            ↪
                        </span>

                        <span className="dt-shell-logout-label">
                            Sign out
                        </span>
                    </button>
                </div>
            </aside>

            {/* MAIN CONTENT */}

            <div
                className="dt-shell-main-scroll"
                id="devtrack-main-content"
            >
                {children}
            </div>
        </div>
    )
}
