
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'

import { useAuth } from '../auth/AuthContext'
import DefectsWorkspaceView from './DefectsWorkspaceView'

import { getDashboardStats } from '../../services/dashboardService'

import type {
    DashboardProjectSummary,
} from '../../services/dashboardService'

import '../projects/projects.css'
import './defectsWorkspace.css'

export default function ProjectDefectsPage() {
    const { projectId: rawId } = useParams<'projectId'>()
    const projectId = Number(rawId)

    const validId =
        Number.isSafeInteger(projectId) && projectId > 0

    const { token, user } = useAuth()

    const [project, setProject] =
        useState<DashboardProjectSummary | null>(null)

    const [loading, setLoading] = useState(true)

    const [error, setError] =
        useState<string | null>(null)

    useEffect(() => {
        if (!validId || !token) {
            setLoading(false)
            return
        }

        const controller = new AbortController()

        setLoading(true)
        setError(null)
        setProject(null)

        void getDashboardStats(token, controller.signal)
            .then(result => {
                if (controller.signal.aborted) return

                const found = result.projects.find(
                    item => item.id === projectId,
                )

                if (!found) {
                    setError(
                        'Project not found or access denied.',
                    )
                    return
                }

                setProject(found)
            })
            .catch(caught => {
                if (!controller.signal.aborted) {
                    setError(
                        caught instanceof Error
                            ? caught.message
                            : 'Unable to load project.',
                    )
                }
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setLoading(false)
                }
            })

        return () => controller.abort()
    }, [projectId, validId, token])

    return (
        <main className="projects-page">
            <div className="projects-container">
                <nav className="projects-breadcrumbs">
                    <Link to="/dashboard">Dashboard</Link>
                    <span>/</span>
                    <Link to="/projects">Projects</Link>
                    <span>/</span>
                    <Link to={`/projects/${projectId}`}>
                        Project #{projectId}
                    </Link>
                    <span>/</span>
                    <strong>Defects</strong>
                </nav>

                <header className="projects-heading">
                    <div>
                        <p className="projects-eyebrow">
                            QUALITY MANAGEMENT
                        </p>

                        <h1>Defect Management</h1>

                        <p>
                            Create, assign, track, and resolve
                            project defects.
                        </p>
                    </div>
                </header>

                {!validId && (
                    <div className="projects-error" role="alert">
                        Invalid project ID.
                    </div>
                )}

                {validId && loading && (
                    <div className="projects-state" role="status">
                        Loading defect workspace...
                    </div>
                )}

                {validId && !loading && error && (
                    <div className="projects-error" role="alert">
                        {error}
                    </div>
                )}

                {validId &&
                    !loading &&
                    project &&
                    user && (
                        <DefectsWorkspaceView
                            projects={[project]}
                            token={token}
                            currentUserId={user.id}
                            platformRole={user.role}
                        />
                    )}
            </div>
        </main>
    )
}
