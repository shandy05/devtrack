
import { useMemo, useState } from 'react'
import type { FormEvent } from 'react'

import {
    Link,
    useNavigate,
    useParams,
} from 'react-router'

import { useAuth } from '../auth/AuthContext'
import { createReleaseApi } from '../../services/releaseService'
import type { CreateReleaseRequest } from '../../types/release'

export default function ReleaseCreatePage() {
    const navigate = useNavigate()
    const { projectId: rawProjectId } = useParams<'projectId'>()

    const projectId = Number(rawProjectId)

    const validProjectId =
        Number.isSafeInteger(projectId) && projectId > 0

    const { user, token } = useAuth()

    const api = useMemo(
        () =>
            createReleaseApi({
                getAccessToken: () => token,
            }),
        [token],
    )

    const [name, setName] = useState('')
    const [versionLabel, setVersionLabel] = useState('')
    const [description, setDescription] = useState('')
    const [plannedDate, setPlannedDate] = useState('')

    const [submitting, setSubmitting] = useState(false)
    const [error, setError] = useState<string | null>(null)

    const canManage =
        user?.role === 'ADMIN' ||
        user?.role === 'PROJECT_MANAGER'

    // ==========================================
    // CREATE RELEASE
    // ==========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (submitting || !validProjectId || !canManage) {
            return
        }

        setError(null)

        const trimmedName = name.trim()
        const trimmedVersion = versionLabel.trim()

        if (!trimmedName || !trimmedVersion) {
            setError('Release name and version label are required.')
            return
        }

        let plannedReleaseAt: string | null = null

        if (plannedDate) {
            const date = new Date(plannedDate)

            if (
                Number.isNaN(date.getTime()) ||
                date.getTime() <= Date.now()
            ) {
                setError('Choose a valid future planned release date.')
                return
            }

            plannedReleaseAt = date.toISOString()
        }

        const request: CreateReleaseRequest = {
            name: trimmedName,
            versionLabel: trimmedVersion,
            description: description.trim() || null,
            plannedReleaseAt,
        }

        setSubmitting(true)

        try {
            const created = await api.createRelease(
                projectId,
                request,
            )

            navigate(
                `/projects/${projectId}/releases/${created.id}`,
                { replace: true },
            )
        } catch (caught) {
            setError(
                caught instanceof Error
                    ? caught.message
                    : 'Unable to create release',
            )
        } finally {
            setSubmitting(false)
        }
    }

    if (!validProjectId) {
        return (
            <main className="releases-page">
                <h1>Invalid project ID</h1>
                <Link to="/dashboard">Back to dashboard</Link>
            </main>
        )
    }

    if (!canManage) {
        return (
            <main className="releases-page">
                <div className="releases-container">
                    <h1>Release management restricted</h1>

                    <p>
                        Only Project Managers and Administrators
                        can create releases.
                    </p>

                    <Link to={`/projects/${projectId}/releases`}>
                        Back to releases
                    </Link>
                </div>
            </main>
        )
    }

    return (
        <main className="releases-page">
            <div className="releases-container">

                <nav className="releases-breadcrumbs">
                    <Link to="/dashboard">Dashboard</Link>
                    <span>/</span>

                    <Link to={`/projects/${projectId}/releases`}>
                        Releases
                    </Link>

                    <span>/</span>
                    <strong>Create Release</strong>
                </nav>

                <div className="releases-heading">
                    <div>
                        <p className="releases-eyebrow">
                            RELEASE MANAGEMENT
                        </p>

                        <h1>Create New Release</h1>

                        <p>
                            Create a release version for Project #{projectId}.
                        </p>
                    </div>
                </div>

                <section className="releases-panel release-action-panel">
                    <div className="releases-panel-header">
                        <div>
                            <h2>Release Information</h2>
                            <p>New releases begin in DRAFT status.</p>
                        </div>
                    </div>

                    <form
                        className="release-action-form"
                        onSubmit={handleSubmit}
                    >
                        <label htmlFor="release-name">
                            Release name
                        </label>

                        <input
                            id="release-name"
                            value={name}
                            onChange={(event) =>
                                setName(event.target.value)
                            }
                            placeholder="DevTrack Version 1.1"
                            maxLength={150}
                            required
                        />

                        <label htmlFor="release-version">
                            Version label
                        </label>

                        <input
                            id="release-version"
                            value={versionLabel}
                            onChange={(event) =>
                                setVersionLabel(event.target.value)
                            }
                            placeholder="1.1.0"
                            maxLength={64}
                            required
                        />

                        <p className="release-field-help">
                            Version labels must be unique within the project.
                        </p>

                        <label htmlFor="release-description">
                            Description
                        </label>

                        <textarea
                            id="release-description"
                            value={description}
                            onChange={(event) =>
                                setDescription(event.target.value)
                            }
                            placeholder="Describe the purpose of this release..."
                            maxLength={10000}
                            rows={4}
                        />

                        <label htmlFor="release-planned-date">
                            Planned release date (optional)
                        </label>

                        <input
                            id="release-planned-date"
                            type="datetime-local"
                            value={plannedDate}
                            onChange={(event) =>
                                setPlannedDate(event.target.value)
                            }
                        />

                        <p className="release-field-help">
                            You can also specify a planned date when
                            scheduling the release.
                        </p>

                        {error && (
                            <div
                                className="releases-error release-inline-error"
                                role="alert"
                            >
                                {error}
                            </div>
                        )}

                        <div className="release-form-actions">
                            <Link
                                className="release-secondary-link"
                                to={`/projects/${projectId}/releases`}
                            >
                                Cancel
                            </Link>

                            <button
                                className="releases-button"
                                type="submit"
                                disabled={submitting}
                            >
                                {submitting
                                    ? 'Creating...'
                                    : 'Create Release'}
                            </button>
                        </div>
                    </form>
                </section>
            </div>
        </main>
    )
}
