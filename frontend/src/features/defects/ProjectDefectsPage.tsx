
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

interface ProjectLoadState {
    requestKey: string
    project: DashboardProjectSummary | null
    error: string | null
}

export default function ProjectDefectsPage() {
    const { projectId: rawId } = useParams<'projectId'>()

    const projectId = Number(rawId)

    const validId =
        Number.isSafeInteger(projectId) &&
        projectId > 0

    const { token, user } = useAuth()

    const requestKey = `${projectId}:${token ?? ''}`

    const [loadState, setLoadState] =
        useState<ProjectLoadState | null>(null)

    // A result belongs only to the project and
    // authentication token that requested it.
    const currentState =
        loadState?.requestKey === requestKey
            ? loadState
            : null

    const loading =
        validId &&
        Boolean(token) &&
        currentState === null

    const project = currentState?.project ?? null
    const error = currentState?.error ?? null

    useEffect(() => {
        if (!validId || !token) {
            return
        }

        const controller = new AbortController()

        void getDashboardStats(
            token,
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) {
                    return
                }

                const found =
                    result.projects.find(
                        item => item.id === projectId,
                    ) ?? null

                setLoadState({
                    requestKey,
                    project: found,
                    error: found
                        ? null
                        : 'Project not found or access denied.',
                })
            })
            .catch(caught => {
                if (controller.signal.aborted) {
                    return
                }

                setLoadState({
                    requestKey,
                    project: null,
                    error: caught instanceof Error
                        ? caught.message
                        : 'Unable to load project.',
                })
            })

        return () => {
            controller.abort()
        }
    }, [
        projectId,
        validId,
        token,
        requestKey,
    ])

    return (
        <main className="projects-page">
            <div className="projects-container">
                <nav className="projects-breadcrumbs">
                    <Link to="/dashboard">
                        Dashboard
                    </Link>

                    <span>/</span>

                    <Link to="/projects">
                        Projects
                    </Link>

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
                    <div
                        className="projects-error"
                        role="alert"
                    >
                        Invalid project ID.
                    </div>
                )}

                {validId && loading && (
                    <div
                        className="projects-state"
                        role="status"
                    >
                        Loading defect workspace...
                    </div>
                )}

                {validId && !loading && error && (
                    <div
                        className="projects-error"
                        role="alert"
                    >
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
