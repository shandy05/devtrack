
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'

import { useAuth } from '../auth/AuthContext'
import { getProject } from '../../services/projectService'
import type { ProjectResponse } from '../../types/project'

import ProjectMembersSection from './ProjectMembersSection'

import './projects.css'
import './projectDetails.css'
import './projectMembers.css'

interface ProjectLoadState {
    requestKey: string
    project: ProjectResponse | null
    error: string | null
}

export default function ProjectMembersPage() {
    const { projectId: rawId } = useParams<'projectId'>()

    const projectId = Number(rawId)

    const validId =
        Number.isSafeInteger(projectId) &&
        projectId > 0

    const { token, user } = useAuth()

    const requestKey = `${projectId}:${token ?? ''}`

    const [loadState, setLoadState] =
        useState<ProjectLoadState | null>(null)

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

        void getProject(
            token,
            projectId,
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) {
                    return
                }

                setLoadState({
                    requestKey,
                    project: result,
                    error: null,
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

                    <strong>Members</strong>
                </nav>

                <header className="projects-heading">
                    <div>
                        <p className="projects-eyebrow">
                            PROJECT TEAM
                        </p>

                        <h1>Project Members</h1>

                        <p>
                            Manage team membership and
                            project responsibilities.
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
                        Loading project members...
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
                    project && (
                        <>
                            <section className="project-detail-panel">
                                <div className="project-detail-heading">
                                    <div>
                                        <p className="projects-eyebrow">
                                            CURRENT PROJECT
                                        </p>

                                        <h2>{project.name}</h2>

                                        <span className="project-key">
                                            {project.projectKey}
                                        </span>
                                    </div>

                                    <span className="project-status">
                                        {project.status.replaceAll(
                                            '_',
                                            ' ',
                                        )}
                                    </span>
                                </div>
                            </section>

                            <ProjectMembersSection
                                project={project}
                                token={token}
                                currentUserId={user?.id ?? null}
                                platformRole={user?.role ?? null}
                            />
                        </>
                    )}
            </div>
        </main>
    )
}
