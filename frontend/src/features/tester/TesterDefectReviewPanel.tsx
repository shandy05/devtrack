
import {
    useEffect,
    useState,
} from 'react'

import {
    History,
    MessageSquare,
    RefreshCw,
    Send,
} from 'lucide-react'

import './testerReviewPanel.css'

interface Props {
    projectId: number
    defectId: number
    token: string
}

interface PageData<T> {
    content: T[]
    totalElements: number
    totalPages: number
}

interface DefectComment {
    id: number
    authorName: string
    body: string
    createdAt: string
    editedAt: string | null
}

interface DefectActivity {
    id: number
    actorName: string
    eventType: string
    oldStatus: string | null
    newStatus: string | null
    occurredAt: string
}

const PAGE_SIZE = 5
const NOTE_PREFIX = '[QA VERIFICATION NOTE]\n'
const MAX_NOTE_LENGTH = 4800

function formatDate(value: string): string {
    const date = new Date(value)

    if (Number.isNaN(date.getTime())) {
        return 'Unknown date'
    }

    return date.toLocaleString('en-IN', {
        dateStyle: 'medium',
        timeStyle: 'short',
    })
}

function readable(value: string | null): string {
    return value
        ? value.replaceAll('_', ' ')
        : '—'
}

function messageFrom(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'An unexpected error occurred.'
}

async function checkResponse(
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
            'You do not have permission for this action.',
        )
    }

    if (response.status === 409) {
        throw new Error(
            'The project or defect no longer permits this action.',
        )
    }

    let message = `Request failed (HTTP ${response.status}).`

    try {
        const data: unknown = await response.json()

        if (data && typeof data === 'object') {
            const problem = data as {
                detail?: unknown
                message?: unknown
            }

            if (typeof problem.detail === 'string') {
                message = problem.detail
            } else if (
                typeof problem.message === 'string'
            ) {
                message = problem.message
            }
        }
    } catch {
        // Preserve the original HTTP error.
    }

    throw new Error(message)
}

export default function TesterDefectReviewPanel({
    projectId,
    defectId,
    token,
}: Props) {
    const [note, setNote] = useState('')

    const [comments, setComments] =
        useState<PageData<DefectComment> | null>(null)

    const [activities, setActivities] =
        useState<PageData<DefectActivity> | null>(null)

    const [commentPage, setCommentPage] = useState(0)
    const [activityPage, setActivityPage] = useState(0)

    const [refreshKey, setRefreshKey] = useState(0)
    const [saving, setSaving] = useState(false)
    const [finishedCommentsKey, setFinishedCommentsKey] = useState<string | null>(null)

    const [finishedActivitiesKey, setFinishedActivitiesKey] = useState<string | null>(null)

    const [commentError, setCommentError] = useState('')
    const [activityError, setActivityError] = useState('')
    const [saveMessage, setSaveMessage] = useState('')

    const commentsRequestKey = JSON.stringify([projectId, defectId, token, commentPage, refreshKey])
    const activitiesRequestKey = JSON.stringify([projectId, defectId, token, activityPage, refreshKey])
    const loadingComments = finishedCommentsKey !== commentsRequestKey
    const loadingActivities = finishedActivitiesKey !== activitiesRequestKey

    // ==========================================
    // LOAD COMMENTS
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()


        async function loadComments() {
            try {
                const response = await fetch(
                    `/api/projects/${projectId}/defects/${defectId}/comments?page=${commentPage}&size=${PAGE_SIZE}`,
                    {
                        headers: {
                            Authorization: `Bearer ${token}`,
                            Accept: 'application/json',
                        },
                        signal: controller.signal,
                    },
                )

                await checkResponse(response)

                const data: unknown =
                    await response.json()

                if (
                    !data ||
                    typeof data !== 'object' ||
                    !Array.isArray(
                        (data as PageData<DefectComment>).content,
                    )
                ) {
                    throw new Error(
                        'Invalid comments response.',
                    )
                }

                if (!controller.signal.aborted) {
                    setComments(
                        data as PageData<DefectComment>,
                    )
                    setCommentError('')
                }
            } catch (error) {
                if (!controller.signal.aborted) {
                    setCommentError(messageFrom(error))
                }
            } finally {
                if (!controller.signal.aborted) {
                    setFinishedCommentsKey(commentsRequestKey)
                }
            }
        }

        void loadComments()

        return () => controller.abort()
    }, [
        projectId,
        defectId,
        token,
        commentPage,
        refreshKey,
        commentsRequestKey,
    ])

    // ==========================================
    // LOAD ACTIVITY HISTORY
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()


        async function loadActivities() {
            try {
                const response = await fetch(
                    `/api/projects/${projectId}/defects/${defectId}/activities?page=${activityPage}&size=${PAGE_SIZE}`,
                    {
                        headers: {
                            Authorization: `Bearer ${token}`,
                            Accept: 'application/json',
                        },
                        signal: controller.signal,
                    },
                )

                await checkResponse(response)

                const data: unknown =
                    await response.json()

                if (
                    !data ||
                    typeof data !== 'object' ||
                    !Array.isArray(
                        (data as PageData<DefectActivity>).content,
                    )
                ) {
                    throw new Error(
                        'Invalid history response.',
                    )
                }

                if (!controller.signal.aborted) {
                    setActivities(
                        data as PageData<DefectActivity>,
                    )
                    setActivityError('')
                }
            } catch (error) {
                if (!controller.signal.aborted) {
                    setActivityError(messageFrom(error))
                }
            } finally {
                if (!controller.signal.aborted) {
                    setFinishedActivitiesKey(activitiesRequestKey)
                }
            }
        }

        void loadActivities()

        return () => controller.abort()
    }, [
        projectId,
        defectId,
        token,
        activityPage,
        refreshKey,
        activitiesRequestKey,
    ])

    // ==========================================
    // SAVE VERIFICATION NOTE
    // ==========================================

    async function saveNote() {
        const trimmed = note.trim()

        if (
            !trimmed ||
            trimmed.length > MAX_NOTE_LENGTH ||
            saving
        ) {
            return
        }

        setSaving(true)
        setSaveMessage('')

        try {
            const response = await fetch(
                `/api/projects/${projectId}/defects/${defectId}/comments`,
                {
                    method: 'POST',
                    headers: {
                        Authorization: `Bearer ${token}`,
                        Accept: 'application/json',
                        'Content-Type': 'application/json',
                    },
                    body: JSON.stringify({
                        body: NOTE_PREFIX + trimmed,
                    }),
                },
            )

            await checkResponse(response)

            setNote('')
            setSaveMessage(
                'Verification note saved successfully.',
            )

            setCommentPage(0)
            setRefreshKey(previous => previous + 1)
        } catch (error) {
            setSaveMessage(
                'Could not save note: ' +
                messageFrom(error),
            )
        } finally {
            setSaving(false)
        }
    }

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <section className="dt-review-panel">

            <div className="dt-review-header">
                <h4>Verification Notes &amp; History</h4>

                <button
                    type="button"
                    onClick={() =>
                        setRefreshKey(previous => previous + 1)
                    }
                    disabled={saving}
                >
                    <RefreshCw size={15} />
                    Refresh
                </button>
            </div>

            {/* ADD VERIFICATION NOTE */}

            <div className="dt-review-note-editor">
                <div className="dt-review-section-title">
                    <MessageSquare size={17} />
                    <strong>Add Verification Note</strong>
                </div>

                <p>
                    Record the test scenario, actual result,
                    and whether the fix passed or failed.
                    Save your note before changing the defect status.
                </p>

                <textarea
                    aria-label="Verification note"
                    placeholder={
                        'Test scenario:\n' +
                        'Expected result:\n' +
                        'Actual result:\n' +
                        'Evidence or observations:'
                    }
                    value={note}
                    maxLength={MAX_NOTE_LENGTH}
                    onChange={event => {
                        setNote(event.target.value)
                        setSaveMessage('')
                    }}
                    disabled={saving}
                    rows={5}
                />

                <div className="dt-review-note-footer">
                    <span>
                        {note.length}/{MAX_NOTE_LENGTH}
                    </span>

                    <button
                        type="button"
                        className="dt-review-save"
                        disabled={
                            saving ||
                            note.trim().length === 0
                        }
                        onClick={() => void saveNote()}
                    >
                        <Send size={15} />
                        {saving ? 'Saving...' : 'Save Note'}
                    </button>
                </div>

                {saveMessage && (
                    <p
                        className="dt-review-feedback"
                        role="status"
                    >
                        {saveMessage}
                    </p>
                )}
            </div>

            {/* COMMENTS */}

            <div className="dt-review-section">
                <div className="dt-review-section-title">
                    <MessageSquare size={17} />
                    <strong>Defect Discussion</strong>
                </div>

                {loadingComments ? (
                    <p>Loading comments...</p>
                ) : commentError ? (
                    <p className="dt-review-error">
                        {commentError}
                    </p>
                ) : comments?.content.length ? (
                    <div className="dt-review-list">
                        {comments.content.map(comment => {
                            const isQaNote = comment.body
                                .startsWith(NOTE_PREFIX)

                            return (
                                <article
                                    key={comment.id}
                                    className="dt-review-entry"
                                >
                                    <div className="dt-review-entry-top">
                                        <strong>
                                            {comment.authorName}
                                        </strong>
                                        <span>
                                            {formatDate(
                                                comment.createdAt,
                                            )}
                                        </span>
                                    </div>

                                    {isQaNote && (
                                        <span className="dt-review-qa-tag">
                                            QA VERIFICATION NOTE
                                        </span>
                                    )}

                                    <p>
                                        {isQaNote
                                            ? comment.body.slice(
                                                NOTE_PREFIX.length,
                                            )
                                            : comment.body}
                                    </p>

                                    {comment.editedAt && (
                                        <small>Edited</small>
                                    )}
                                </article>
                            )
                        })}
                    </div>
                ) : (
                    <p>No comments recorded for this defect.</p>
                )}

                <div className="dt-review-pagination">
                    <button
                        type="button"
                        disabled={
                            loadingComments ||
                            commentPage === 0
                        }
                        onClick={() =>
                            setCommentPage(previous =>
                                Math.max(0, previous - 1),
                            )
                        }
                    >
                        Previous
                    </button>

                    <span>
                        Page {commentPage + 1} of{' '}
                        {Math.max(
                            comments?.totalPages ?? 1,
                            1,
                        )}
                    </span>

                    <button
                        type="button"
                        disabled={
                            loadingComments ||
                            commentPage + 1 >=
                            (comments?.totalPages ?? 0)
                        }
                        onClick={() =>
                            setCommentPage(previous =>
                                previous + 1,
                            )
                        }
                    >
                        Next
                    </button>
                </div>
            </div>

            {/* DEFECT ACTIVITY */}

            <div className="dt-review-section">
                <div className="dt-review-section-title">
                    <History size={17} />
                    <strong>Defect Activity History</strong>
                </div>

                {loadingActivities ? (
                    <p>Loading activity history...</p>
                ) : activityError ? (
                    <p className="dt-review-error">
                        {activityError}
                    </p>
                ) : activities?.content.length ? (
                    <div className="dt-review-list">
                        {activities.content.map(activity => (
                            <article
                                key={activity.id}
                                className="dt-review-entry"
                            >
                                <div className="dt-review-entry-top">
                                    <strong>
                                        {activity.actorName}
                                    </strong>

                                    <span>
                                        {formatDate(
                                            activity.occurredAt,
                                        )}
                                    </span>
                                </div>

                                <p>
                                    {readable(activity.eventType)}
                                </p>

                                {(
                                    activity.oldStatus ||
                                    activity.newStatus
                                ) && (
                                        <div className="dt-review-transition">
                                            <span>
                                                {readable(
                                                    activity.oldStatus,
                                                )}
                                            </span>

                                            <span>→</span>

                                            <strong>
                                                {readable(
                                                    activity.newStatus,
                                                )}
                                            </strong>
                                        </div>
                                    )}
                            </article>
                        ))}
                    </div>
                ) : (
                    <p>No activity history recorded.</p>
                )}

                <div className="dt-review-pagination">
                    <button
                        type="button"
                        disabled={
                            loadingActivities ||
                            activityPage === 0
                        }
                        onClick={() =>
                            setActivityPage(previous =>
                                Math.max(0, previous - 1),
                            )
                        }
                    >
                        Previous
                    </button>

                    <span>
                        Page {activityPage + 1} of{' '}
                        {Math.max(
                            activities?.totalPages ?? 1,
                            1,
                        )}
                    </span>

                    <button
                        type="button"
                        disabled={
                            loadingActivities ||
                            activityPage + 1 >=
                            (activities?.totalPages ?? 0)
                        }
                        onClick={() =>
                            setActivityPage(previous =>
                                previous + 1,
                            )
                        }
                    >
                        Next
                    </button>
                </div>
            </div>
        </section>
    )
}
