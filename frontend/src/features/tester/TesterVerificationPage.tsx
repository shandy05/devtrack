
import {
    useEffect,
    useState,
} from 'react'

import {
    ArrowLeft,
    CheckCircle2,
    ClipboardCheck,
    History,
    RefreshCw,
    RotateCcw,
} from 'lucide-react'

import { Link, Navigate } from 'react-router'

import { useAuth } from '../auth/AuthContext'
import TesterDefectReviewPanel from './TesterDefectReviewPanel'

import './testerVerification.css'

// ==========================================
// TYPES
// ==========================================

interface Project {
    id: number
    projectKey: string
    name: string
}

type QueueStatus =
    | 'RESOLVED'
    | 'VERIFIED'
    | 'REOPENED'
    | 'CLOSED'

type ReviewDecision =
    | 'VERIFIED'
    | 'REOPENED'

interface Defect {
    id: number
    title: string
    description: string | null
    status: QueueStatus
    priority: string
    severity: string
    assignedToName: string | null
    updatedAt: string
    version: number
}

interface DefectPage {
    content: Defect[]
    totalElements: number
    totalPages: number
}

interface Notice {
    kind: 'success' | 'error'
    message: string
}

const PAGE_SIZE = 10

const queues: {
    status: QueueStatus
    label: string
}[] = [
        {
            status: 'RESOLVED',
            label: 'Awaiting Verification',
        },
        {
            status: 'VERIFIED',
            label: 'Verified — Awaiting Closure',
        },
        {
            status: 'REOPENED',
            label: 'Reopened Defects',
        },
        {
            status: 'CLOSED',
            label: 'Closed Defects',
        },
    ]

// ==========================================
// HELPERS
// ==========================================

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string): string {
    const date = new Date(value)

    if (Number.isNaN(date.getTime())) {
        return 'Not available'
    }

    return date.toLocaleString('en-IN', {
        dateStyle: 'medium',
        timeStyle: 'short',
    })
}

function errorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred.'
}

async function ensureSuccess(
    response: Response,
): Promise<void> {
    if (response.ok) return

    if (response.status === 401) {
        throw new Error(
            'Your session has expired. Sign in again.',
        )
    }

    if (response.status === 403) {
        throw new Error(
            'You do not have permission for this operation.',
        )
    }

    if (response.status === 404) {
        throw new Error(
            'The requested project or defect was not found.',
        )
    }

    if (response.status === 409) {
        throw new Error(
            'This defect has changed or the requested status transition is no longer allowed. Refresh and retry.',
        )
    }

    throw new Error(
        `Request failed (HTTP ${response.status}).`,
    )
}

// ==========================================
// TESTER VERIFICATION QUEUE
// ==========================================

export default function TesterVerificationPage() {
    const { user, token } = useAuth()

    const [projects, setProjects] =
        useState<Project[]>([])

    const [projectId, setProjectId] =
        useState<number | null>(null)

    const [finishedProjectsKey, setFinishedProjectsKey] = useState<string | null>(null)

    const [projectError, setProjectError] =
        useState('')

    const [status, setStatus] =
        useState<QueueStatus>('RESOLVED')

    const [page, setPage] = useState(0)

    const [defectPage, setDefectPage] =
        useState<DefectPage | null>(null)

    const [finishedQueueKey, setFinishedQueueKey] = useState<string | null>(null)

    const [defectsError, setDefectsError] =
        useState('')

    const [projectsRefreshKey, setProjectsRefreshKey] =
        useState(0)

    const [queueRefreshKey, setQueueRefreshKey] =
        useState(0)

    const [savingId, setSavingId] =
        useState<number | null>(null)

    const [expandedId, setExpandedId] =
        useState<number | null>(null)

    const [notice, setNotice] = useState<Notice | null>(null)

    const projectsRequestKey = JSON.stringify([token, user?.role, projectsRefreshKey])
    const queueRequestKey = JSON.stringify([token, user?.role, projectId, status, page, queueRefreshKey])
    const validTester = user?.role === 'TESTER' && Boolean(token)
    const projectLoading = validTester && finishedProjectsKey !== projectsRequestKey
    const defectsLoading = validTester && projectId != null && finishedQueueKey !== queueRequestKey

    // ==========================================
    // LOAD ACCESSIBLE PROJECTS
    // ==========================================

    useEffect(() => {
        if (!token || user?.role !== 'TESTER') {
            return
        }

        const controller = new AbortController()


        async function loadProjects() {
            try {
                const response = await fetch(
                    '/api/projects',
                    {
                        headers: {
                            Accept: 'application/json',
                            Authorization: `Bearer ${token}`,
                        },
                        signal: controller.signal,
                    },
                )

                await ensureSuccess(response)

                const data: unknown =
                    await response.json()

                if (!Array.isArray(data)) {
                    throw new Error(
                        'Invalid projects response.',
                    )
                }

                if (controller.signal.aborted) return

                const available = data as Project[]

                setProjects(available)
                setProjectError('')

                setProjectId(previous => {
                    if (
                        available.some(
                            project => project.id === previous,
                        )
                    ) {
                        return previous
                    }

                    return available[0]?.id ?? null
                })
            } catch (error) {
                if (controller.signal.aborted) return

                setProjectError(errorMessage(error))
                setProjects([])
                setProjectId(null)
            } finally {
                if (!controller.signal.aborted) {
                    setFinishedProjectsKey(projectsRequestKey)
                }
            }
        }

        void loadProjects()

        return () => controller.abort()
    }, [
        token,
        user?.role,
        projectsRefreshKey,
        projectsRequestKey,
    ])

    // ==========================================
    // LOAD PAGINATED DEFECTS
    // ==========================================

    useEffect(() => {
        if (
            !token ||
            !projectId ||
            user?.role !== 'TESTER'
        ) {
            return
        }

        const controller = new AbortController()


        async function loadDefects() {
            try {
                const params = new URLSearchParams({
                    status,
                    page: String(page),
                    size: String(PAGE_SIZE),
                })

                const response = await fetch(
                    `/api/projects/${projectId}/defects?${params.toString()}`,
                    {
                        headers: {
                            Accept: 'application/json',
                            Authorization: `Bearer ${token}`,
                        },
                        signal: controller.signal,
                    },
                )

                await ensureSuccess(response)

                const data: unknown =
                    await response.json()

                if (
                    !data ||
                    typeof data !== 'object'
                ) {
                    throw new Error(
                        'Invalid defect queue response.',
                    )
                }

                const result = data as DefectPage

                if (
                    !Array.isArray(result.content) ||
                    typeof result.totalElements !== 'number' ||
                    typeof result.totalPages !== 'number'
                ) {
                    throw new Error(
                        'Invalid paginated defect response.',
                    )
                }

                if (!controller.signal.aborted) {
                    setDefectPage(result)
                    setDefectsError('')
                }
            } catch (error) {
                if (!controller.signal.aborted) {
                    setDefectPage(null)
                    setDefectsError(errorMessage(error))
                }
            } finally {
                if (!controller.signal.aborted) {
                    setFinishedQueueKey(queueRequestKey)
                }
            }
        }

        void loadDefects()

        return () => controller.abort()
    }, [
        token,
        user?.role,
        projectId,
        status,
        page,
        queueRefreshKey,
        queueRequestKey,
    ])

    // ==========================================
    // PROJECT / QUEUE SELECTION
    // ==========================================

    function changeProject(nextId: number) {
        setProjectId(nextId)
        setPage(0)
        setExpandedId(null)
        setNotice(null)
    }

    function changeStatus(next: QueueStatus) {
        setStatus(next)
        setPage(0)
        setExpandedId(null)
        setNotice(null)
    }

    function refresh() {
        setNotice(null)
        setProjectsRefreshKey(previous => previous + 1)
        setQueueRefreshKey(previous => previous + 1)
    }

    // ==========================================
    // VERIFY OR REOPEN
    // ==========================================

    async function makeDecision(
        defect: Defect,
        decision: ReviewDecision,
    ) {
        if (
            !token ||
            !projectId ||
            savingId !== null ||
            !Number.isSafeInteger(defect.version)
        ) {
            return
        }

        const action =
            decision === 'VERIFIED'
                ? 'verify'
                : 'reopen'

        if (
            !window.confirm(
                `Are you sure you want to ${action} ` +
                `Defect #${defect.id}?\n\n` +
                `${defect.title}\n\n` +
                'Save any verification notes before continuing.',
            )
        ) {
            return
        }

        setSavingId(defect.id)
        setNotice(null)

        try {
            const response = await fetch(
                `/api/projects/${projectId}/defects/${defect.id}/status`,
                {
                    method: 'PATCH',
                    headers: {
                        Accept: 'application/json',
                        'Content-Type': 'application/json',
                        Authorization: `Bearer ${token}`,
                    },
                    body: JSON.stringify({
                        status: decision,
                        expectedVersion: defect.version,
                    }),
                },
            )

            await ensureSuccess(response)

            setNotice({
                kind: 'success',
                message:
                    `Defect #${defect.id} moved to ` +
                    `${readable(decision)}.`,
            })

            setExpandedId(null)
            setPage(0)
            setQueueRefreshKey(previous => previous + 1)
        } catch (error) {
            setNotice({
                kind: 'error',
                message: errorMessage(error),
            })
        } finally {
            setSavingId(null)
        }
    }

    // ==========================================
    // ROLE PROTECTION
    // ==========================================

    if (!user) {
        return null
    }

    if (user.role !== 'TESTER') {
        return (
            <Navigate
                to="/dashboard"
                replace
            />
        )
    }

    const selectedProject = projects.find(
        project => project.id === projectId,
    )

    const totalPages = Math.max(
        1,
        defectPage?.totalPages ?? 1,
    )

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <main className="dt-verification-page">

            {/* HEADER */}

            <header className="dt-verification-header">
                <div>
                    <Link
                        to="/tester"
                        className="dt-verification-back"
                    >
                        <ArrowLeft size={16} />
                        Tester Dashboard
                    </Link>

                    <p className="dt-verification-eyebrow">
                        DEVTRACK / QUALITY ASSURANCE
                    </p>

                    <h1>
                        <ClipboardCheck size={28} />
                        Defect Verification Queue
                    </h1>

                    <p>
                        Verify fixes, reopen failed defects,
                        and inspect testing notes and history.
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-verification-button"
                    disabled={
                        projectLoading ||
                        defectsLoading ||
                        savingId !== null
                    }
                    onClick={refresh}
                >
                    <RefreshCw size={16} />
                    Refresh
                </button>
            </header>

            {/* SELECTION */}

            <section className="dt-verification-toolbar">
                <div className="dt-verification-field">
                    <label htmlFor="verification-project">
                        Select Project
                    </label>

                    <select
                        id="verification-project"
                        value={projectId ?? ''}
                        disabled={
                            projectLoading ||
                            savingId !== null
                        }
                        onChange={event =>
                            changeProject(
                                Number(event.target.value),
                            )
                        }
                    >
                        {projects.length === 0 && (
                            <option value="">
                                No assigned projects
                            </option>
                        )}

                        {projects.map(project => (
                            <option
                                key={project.id}
                                value={project.id}
                            >
                                {project.projectKey}
                                {' — '}
                                {project.name}
                            </option>
                        ))}
                    </select>
                </div>

                <div className="dt-verification-field">
                    <label htmlFor="verification-status">
                        Review Queue
                    </label>

                    <select
                        id="verification-status"
                        value={status}
                        disabled={savingId !== null}
                        onChange={event =>
                            changeStatus(
                                event.target.value as QueueStatus,
                            )
                        }
                    >
                        {queues.map(queue => (
                            <option
                                key={queue.status}
                                value={queue.status}
                            >
                                {queue.label}
                            </option>
                        ))}
                    </select>
                </div>
            </section>

            {/* ACTION FEEDBACK */}

            {notice && (
                <div
                    className={
                        notice.kind === 'success'
                            ? 'dt-verification-notice success'
                            : 'dt-verification-notice error'
                    }
                    role={
                        notice.kind === 'error'
                            ? 'alert'
                            : 'status'
                    }
                >
                    {notice.message}
                </div>
            )}

            {projectError && (
                <div
                    className="dt-verification-notice error"
                    role="alert"
                >
                    {projectError}
                </div>
            )}

            {/* QUEUE PANEL */}

            <section className="dt-verification-panel">
                <div className="dt-verification-panel-header">
                    <div>
                        <h2>
                            {queues.find(
                                queue => queue.status === status,
                            )?.label}
                        </h2>

                        <p>
                            {selectedProject
                                ? selectedProject.name
                                : 'Select an assigned project'}
                        </p>
                    </div>

                    <span className="dt-verification-count">
                        {defectPage?.totalElements ?? 0}
                        {' '}defects
                    </span>
                </div>

                {/* LOADING */}

                {projectLoading && (
                    <div
                        className="dt-verification-empty"
                        role="status"
                    >
                        Loading projects...
                    </div>
                )}

                {!projectLoading &&
                    !projectError &&
                    projects.length === 0 && (
                        <div className="dt-verification-empty">
                            <ClipboardCheck size={30} />
                            <h3>No assigned projects</h3>

                            <p>
                                Ask an Administrator or Project
                                Manager to add you as a Tester
                                member of a project.
                            </p>
                        </div>
                    )}

                {defectsLoading &&
                    !projectLoading && (
                        <div
                            className="dt-verification-empty"
                            role="status"
                        >
                            Loading defects...
                        </div>
                    )}

                {!defectsLoading && defectsError && (
                    <div
                        className="dt-verification-notice error"
                        role="alert"
                    >
                        {defectsError}
                    </div>
                )}

                {!defectsLoading &&
                    !defectsError &&
                    defectPage?.content.length === 0 && (
                        <div className="dt-verification-empty">
                            <CheckCircle2 size={30} />

                            <h3>No defects in this queue</h3>

                            <p>
                                Choose another status or
                                refresh the results.
                            </p>
                        </div>
                    )}

                {/* DEFECT LIST */}

                {!defectsLoading &&
                    !defectsError &&
                    defectPage &&
                    defectPage.content.length > 0 && (
                        <div className="dt-verification-list">
                            {defectPage.content.map(defect => (
                                <article
                                    key={defect.id}
                                    className="dt-verification-defect"
                                >
                                    <div className="dt-verification-defect-header">
                                        <span className="dt-verification-id">
                                            DEFECT #{defect.id}
                                        </span>

                                        <span className="dt-verification-status">
                                            {readable(defect.status)}
                                        </span>
                                    </div>

                                    <h3>{defect.title}</h3>

                                    <p className="dt-verification-description">
                                        {defect.description ||
                                            'No description provided.'}
                                    </p>

                                    <div className="dt-verification-meta">
                                        <span>
                                            Priority:{' '}
                                            {readable(defect.priority)}
                                        </span>

                                        <span>
                                            Severity:{' '}
                                            {readable(defect.severity)}
                                        </span>

                                        <span>
                                            Developer:{' '}
                                            {defect.assignedToName ||
                                                'Unassigned'}
                                        </span>

                                        <span>
                                            Updated:{' '}
                                            {formatDate(
                                                defect.updatedAt,
                                            )}
                                        </span>
                                    </div>

                                    {/* ACTIONS */}

                                    <div className="dt-verification-actions">
                                        {defect.status === 'RESOLVED' && (
                                            <button
                                                type="button"
                                                className="dt-verification-pass"
                                                disabled={savingId !== null}
                                                onClick={() =>
                                                    void makeDecision(
                                                        defect,
                                                        'VERIFIED',
                                                    )
                                                }
                                            >
                                                <CheckCircle2 size={16} />
                                                Pass — Verify
                                            </button>
                                        )}

                                        {(
                                            defect.status === 'RESOLVED' ||
                                            defect.status === 'VERIFIED'
                                        ) && (
                                                <button
                                                    type="button"
                                                    className="dt-verification-reopen"
                                                    disabled={savingId !== null}
                                                    onClick={() =>
                                                        void makeDecision(
                                                            defect,
                                                            'REOPENED',
                                                        )
                                                    }
                                                >
                                                    <RotateCcw size={16} />
                                                    Fail — Reopen
                                                </button>
                                            )}

                                        <button
                                            type="button"
                                            className="dt-verification-button"
                                            disabled={savingId !== null}
                                            aria-expanded={
                                                expandedId === defect.id
                                            }
                                            onClick={() =>
                                                setExpandedId(previous =>
                                                    previous === defect.id
                                                        ? null
                                                        : defect.id,
                                                )
                                            }
                                        >
                                            <History size={16} />
                                            {expandedId === defect.id
                                                ? 'Hide Notes & History'
                                                : 'Review Notes & History'}
                                        </button>

                                        <Link
                                            className="dt-verification-details"
                                            to={`/projects/${projectId}/defects`}
                                        >
                                            Project Defects
                                        </Link>
                                    </div>

                                    {/* EXPANDABLE NOTES & HISTORY */}

                                    {expandedId === defect.id &&
                                        projectId !== null &&
                                        token && (
                                            <TesterDefectReviewPanel
                                                key={`${projectId}-${defect.id}`}
                                                projectId={projectId}
                                                defectId={defect.id}
                                                token={token}
                                            />
                                        )}
                                </article>
                            ))}
                        </div>
                    )}

                {/* PAGINATION */}

                {!defectsLoading &&
                    !defectsError &&
                    defectPage && (
                        <footer className="dt-verification-footer">
                            <span>
                                Page {page + 1} of {totalPages}
                                {' · '}
                                {defectPage.totalElements} total
                            </span>

                            <div>
                                <button
                                    type="button"
                                    className="dt-verification-button"
                                    disabled={
                                        page === 0 ||
                                        savingId !== null
                                    }
                                    onClick={() => {
                                        setExpandedId(null)
                                        setPage(previous =>
                                            Math.max(
                                                0,
                                                previous - 1,
                                            ),
                                        )
                                    }}
                                >
                                    Previous
                                </button>

                                <button
                                    type="button"
                                    className="dt-verification-button"
                                    disabled={
                                        page + 1 >= totalPages ||
                                        savingId !== null
                                    }
                                    onClick={() => {
                                        setExpandedId(null)
                                        setPage(previous =>
                                            previous + 1,
                                        )
                                    }}
                                >
                                    Next
                                </button>
                            </div>
                        </footer>
                    )}
            </section>

            <p className="dt-verification-hint">
                Verification notes are stored as defect comments.
                Save your note before changing a defect status.
                Project Managers handle final closure.
            </p>
        </main>
    )
}
