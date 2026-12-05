
import { useState } from 'react'
import type { FormEvent } from 'react'

import {
    Link,
    useNavigate,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'

import {
    createProject,
    ProjectApiError,
} from '../../services/projectService'

import type {
    ProjectCreateRequest,
} from '../../types/project'

import './projectCreate.css'

// ==========================================
// CREATE PROJECT FORM
// ==========================================

export default function ProjectCreatePage() {
    const navigate = useNavigate()
    const { token, user } = useAuth()

    const canCreate =
        user?.role === 'ADMIN' ||
        user?.role === 'PROJECT_MANAGER'

    const [projectKey, setProjectKey] = useState('')
    const [name, setName] = useState('')
    const [description, setDescription] = useState('')
    const [startDate, setStartDate] = useState('')
    const [targetEndDate, setTargetEndDate] = useState('')

    const [saving, setSaving] = useState(false)

    const [error, setError] =
        useState<string | null>(null)

    // ==========================================
    // CREATE PROJECT
    // ==========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (!canCreate || saving) {
            return
        }

        setError(null)

        const cleanKey = projectKey.trim().toUpperCase()
        const cleanName = name.trim()
        const cleanDescription = description.trim()

        // Key: starts with a letter, 2–20
        // alphanumeric characters.
        if (!/^[A-Z][A-Z0-9]{1,19}$/.test(cleanKey)) {
            setError(
                'Project key must be 2–20 letters or numbers and start with a letter.',
            )
            return
        }

        if (
            cleanName.length < 3 ||
            cleanName.length > 150
        ) {
            setError(
                'Project name must contain 3–150 characters.',
            )
            return
        }

        if (cleanDescription.length > 2000) {
            setError(
                'Description cannot exceed 2000 characters.',
            )
            return
        }

        if (
            startDate &&
            targetEndDate &&
            targetEndDate < startDate
        ) {
            setError(
                'Target end date cannot be earlier than the start date.',
            )
            return
        }

        const payload: ProjectCreateRequest = {
            projectKey: cleanKey,
            name: cleanName,
            description: cleanDescription || null,
            startDate: startDate || null,
            targetEndDate: targetEndDate || null,
        }

        setSaving(true)

        try {
            const created = await createProject(
                token,
                payload,
            )

            navigate('/projects', {
                replace: true,
                state: {
                    notice:
                        `Project "${created.name}" created successfully.`,
                },
            })
        } catch (caught) {
            if (
                caught instanceof ProjectApiError &&
                caught.status === 409
            ) {
                setError(
                    'A project with this key already exists. Please choose another key.',
                )
            } else {
                setError(
                    caught instanceof Error
                        ? caught.message
                        : 'Unable to create project.',
                )
            }
        } finally {
            setSaving(false)
        }
    }

    // ==========================================
    // ROLE RESTRICTION
    // ==========================================

    if (!canCreate) {
        return (
            <main className="projects-page">
                <div className="projects-container">
                    <nav className="projects-breadcrumbs">
                        <Link to="/projects">Projects</Link>
                        <span>/</span>
                        <strong>Create Project</strong>
                    </nav>

                    <section className="projects-state">
                        <h1>Access Restricted</h1>

                        <p>
                            Only Project Managers and Administrators
                            can create new projects.
                        </p>

                        <Link to="/projects">
                            Return to Projects
                        </Link>
                    </section>
                </div>
            </main>
        )
    }

    // ==========================================
    // PAGE
    // ==========================================

    return (
        <main className="projects-page">
            <div className="projects-container">

                <nav className="projects-breadcrumbs">
                    <Link to="/dashboard">Dashboard</Link>
                    <span>/</span>
                    <Link to="/projects">Projects</Link>
                    <span>/</span>
                    <strong>Create Project</strong>
                </nav>

                <header className="projects-heading">
                    <div>
                        <p className="projects-eyebrow">
                            PROJECT MANAGEMENT
                        </p>

                        <h1>Create New Project</h1>

                        <p>
                            Set up a new DevTrack project.
                            New projects start in PLANNING status.
                        </p>
                    </div>
                </header>

                <section className="project-create-panel">
                    <div className="project-create-panel-heading">
                        <h2>Project Information</h2>

                        <p>
                            Fields marked with * are required.
                        </p>
                    </div>

                    <form
                        className="project-create-form"
                        onSubmit={handleSubmit}
                        noValidate
                    >
                        {/* PROJECT KEY */}

                        <label htmlFor="project-key">
                            Project key *
                        </label>

                        <input
                            id="project-key"
                            type="text"
                            value={projectKey}
                            onChange={(event) =>
                                setProjectKey(
                                    event.target.value.toUpperCase(),
                                )
                            }
                            placeholder="WEBAPP"
                            maxLength={20}
                            autoComplete="off"
                            required
                            disabled={saving}
                        />

                        <p className="project-create-help">
                            2–20 letters or numbers, starting
                            with a letter. Keys must be unique.
                        </p>

                        {/* NAME */}

                        <label htmlFor="project-name">
                            Project name *
                        </label>

                        <input
                            id="project-name"
                            type="text"
                            value={name}
                            onChange={(event) =>
                                setName(event.target.value)
                            }
                            placeholder="Customer Portal"
                            maxLength={150}
                            required
                            disabled={saving}
                        />

                        {/* DESCRIPTION */}

                        <label htmlFor="project-description">
                            Description
                        </label>

                        <textarea
                            id="project-description"
                            rows={5}
                            value={description}
                            onChange={(event) =>
                                setDescription(event.target.value)
                            }
                            placeholder="Describe your project..."
                            maxLength={2000}
                            disabled={saving}
                        />

                        {/* PROJECT DATES */}

                        <div className="project-create-dates">
                            <div>
                                <label htmlFor="project-start-date">
                                    Start date
                                </label>

                                <input
                                    id="project-start-date"
                                    type="date"
                                    value={startDate}
                                    onChange={(event) =>
                                        setStartDate(event.target.value)
                                    }
                                    disabled={saving}
                                />
                            </div>

                            <div>
                                <label htmlFor="project-end-date">
                                    Target end date
                                </label>

                                <input
                                    id="project-end-date"
                                    type="date"
                                    value={targetEndDate}
                                    onChange={(event) =>
                                        setTargetEndDate(event.target.value)
                                    }
                                    disabled={saving}
                                />
                            </div>
                        </div>

                        <p className="project-create-help">
                            Dates are optional. The target end date
                            cannot be earlier than the start date.
                        </p>

                        {/* ERROR MESSAGE */}

                        {error && (
                            <div
                                className="project-create-error"
                                role="alert"
                            >
                                {error}
                            </div>
                        )}

                        {/* ACTIONS */}

                        <div className="project-create-actions">
                            <Link
                                className="project-create-cancel"
                                to="/projects"
                            >
                                Cancel
                            </Link>

                            <button
                                type="submit"
                                className="project-create-submit"
                                disabled={saving}
                            >
                                {saving
                                    ? 'Creating Project...'
                                    : 'Create Project'}
                            </button>
                        </div>
                    </form>
                </section>
            </div>
        </main>
    )
}
