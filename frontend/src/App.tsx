
import type { ReactNode } from 'react'

import {
  Navigate,
  Route,
  Routes,
  useLocation,
} from 'react-router'

import { useAuth } from './features/auth/AuthContext'
import LoginPage from './features/auth/LoginPage'

import DashboardPage from './pages/DashboardPage'

import AdminDashboardPage from './features/admin/AdminDashboardPage'
import AdminAuditHistoryPage from './features/admin/AdminAuditHistoryPage'

import TesterDashboardPage from './features/tester/TesterDashboardPage'
import TesterVerificationPage from './features/tester/TesterVerificationPage'

import ProjectsPage from './features/projects/ProjectsPage'
import ProjectCreatePage from './features/projects/ProjectCreatePage'
import ProjectDetailsPage from './features/projects/ProjectDetailsPage'
import ProjectEditPage from './features/projects/ProjectEditPage'
import ProjectMembersPage from './features/projects/ProjectMembersPage'

import ProjectDefectsPage from './features/defects/ProjectDefectsPage'
import AssignedToMePage from './features/assignments/AssignedToMePage'

import ReleasesPage from './features/releases/ReleasesPage'
import ReleaseCreatePage from './features/releases/ReleaseCreatePage'
import ReleaseDetailsPage from './features/releases/ReleaseDetailsPage'
import ReleaseEditPage from './features/releases/ReleaseEditPage'
import ReleaseLifecyclePage from './features/releases/ReleaseLifecyclePage'
import ReleaseDefectsPage from './features/releases/ReleaseDefectsPage'

import './features/releases/releases.css'
import './features/releases/releaseActions.css'
import './features/releases/releaseDefects.css'

// ==========================================
// TYPES
// ==========================================

type UserRole =
  | 'ADMIN'
  | 'PROJECT_MANAGER'
  | 'DEVELOPER'
  | 'TESTER'

interface ProtectedRouteProps {
  children: ReactNode
  allowedRoles?: readonly UserRole[]
}

// ==========================================
// ROLE-BASED HOME PATH
// ==========================================

function getHomePath(role: UserRole): string {
  switch (role) {
    case 'ADMIN':
      return '/admin'

    case 'TESTER':
      return '/tester'

    case 'PROJECT_MANAGER':
    case 'DEVELOPER':
      return '/dashboard'
  }
}

// ==========================================
// PROTECTED ROUTE
// ==========================================

function ProtectedRoute({
  children,
  allowedRoles,
}: ProtectedRouteProps) {
  const { user, initializing } = useAuth()

  if (initializing) {
    return (
      <div className="loading-screen" role="status">
        Verifying your DevTrack session...
      </div>
    )
  }

  if (!user) {
    return <Navigate to="/login" replace />
  }

  if (
    allowedRoles &&
    !allowedRoles.includes(user.role)
  ) {
    return (
      <Navigate
        to={getHomePath(user.role)}
        replace
      />
    )
  }

  return <>{children}</>
}

// ==========================================
// HOME
// ==========================================

function HomeRoute() {
  const { user, initializing } = useAuth()

  if (initializing) {
    return (
      <div className="loading-screen" role="status">
        Loading DevTrack...
      </div>
    )
  }

  if (!user) {
    return <Navigate to="/login" replace />
  }

  return (
    <Navigate
      to={getHomePath(user.role)}
      replace
    />
  )
}

// ==========================================
// GENERAL DASHBOARD
// ==========================================

function DashboardEntry() {
  const { user } = useAuth()
  const location = useLocation()

  const view = new URLSearchParams(
    location.search,
  ).get('view')

  if (user?.role === 'TESTER') {
    return <Navigate to="/tester" replace />
  }

  if (
    user?.role === 'ADMIN' &&
    (!view || view === 'overview')
  ) {
    return <Navigate to="/admin" replace />
  }

  if (view === 'assigned') {
    return (
      <Navigate
        to={
          user?.role === 'DEVELOPER'
            ? '/assigned-to-me'
            : getHomePath(
              user?.role ?? 'PROJECT_MANAGER',
            )
        }
        replace
      />
    )
  }

  return <DashboardPage />
}

// ==========================================
// APPLICATION ROUTES
// ==========================================

export default function App() {
  return (
    <Routes>

      <Route
        path="/"
        element={<HomeRoute />}
      />

      <Route
        path="/login"
        element={<LoginPage />}
      />

      {/* GENERAL DASHBOARD */}

      <Route
        path="/dashboard"
        element={
          <ProtectedRoute>
            <DashboardEntry />
          </ProtectedRoute>
        }
      />

      {/* ADMIN DASHBOARD */}

      <Route
        path="/admin"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminDashboardPage mode="overview" />
          </ProtectedRoute>
        }
      />

      {/* ADMIN USERS */}

      <Route
        path="/admin/users"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminDashboardPage mode="users" />
          </ProtectedRoute>
        }
      />

      {/* ADMIN AUDIT HISTORY */}

      <Route
        path="/admin/audit-logs"
        element={
          <ProtectedRoute allowedRoles={['ADMIN']}>
            <AdminAuditHistoryPage />
          </ProtectedRoute>
        }
      />

      {/* TESTER DASHBOARD */}

      <Route
        path="/tester"
        element={
          <ProtectedRoute allowedRoles={['TESTER']}>
            <TesterDashboardPage />
          </ProtectedRoute>
        }
      />

      {/* TESTER VERIFICATION QUEUE */}

      <Route
        path="/tester/verification"
        element={
          <ProtectedRoute allowedRoles={['TESTER']}>
            <TesterVerificationPage />
          </ProtectedRoute>
        }
      />

      {/* DEVELOPER ASSIGNMENTS */}

      <Route
        path="/assigned-to-me"
        element={
          <ProtectedRoute allowedRoles={['DEVELOPER']}>
            <AssignedToMePage />
          </ProtectedRoute>
        }
      />

      {/* PROJECTS */}

      <Route
        path="/projects"
        element={
          <ProtectedRoute>
            <ProjectsPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/create"
        element={
          <ProtectedRoute
            allowedRoles={[
              'ADMIN',
              'PROJECT_MANAGER',
            ]}
          >
            <ProjectCreatePage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId"
        element={
          <ProtectedRoute>
            <ProjectDetailsPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/edit"
        element={
          <ProtectedRoute
            allowedRoles={[
              'ADMIN',
              'PROJECT_MANAGER',
            ]}
          >
            <ProjectEditPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/members"
        element={
          <ProtectedRoute>
            <ProjectMembersPage />
          </ProtectedRoute>
        }
      />

      {/* DEFECTS */}

      <Route
        path="/projects/:projectId/defects"
        element={
          <ProtectedRoute>
            <ProjectDefectsPage />
          </ProtectedRoute>
        }
      />

      {/* RELEASES */}

      <Route
        path="/projects/:projectId/releases"
        element={
          <ProtectedRoute>
            <ReleasesPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/releases/create"
        element={
          <ProtectedRoute
            allowedRoles={[
              'ADMIN',
              'PROJECT_MANAGER',
            ]}
          >
            <ReleaseCreatePage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/releases/:releaseId"
        element={
          <ProtectedRoute>
            <ReleaseDetailsPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/releases/:releaseId/edit"
        element={
          <ProtectedRoute
            allowedRoles={[
              'ADMIN',
              'PROJECT_MANAGER',
            ]}
          >
            <ReleaseEditPage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/releases/:releaseId/lifecycle"
        element={
          <ProtectedRoute>
            <ReleaseLifecyclePage />
          </ProtectedRoute>
        }
      />

      <Route
        path="/projects/:projectId/releases/:releaseId/defects"
        element={
          <ProtectedRoute>
            <ReleaseDefectsPage />
          </ProtectedRoute>
        }
      />

      {/* FALLBACK */}

      <Route
        path="*"
        element={<HomeRoute />}
      />

    </Routes>
  )
}
