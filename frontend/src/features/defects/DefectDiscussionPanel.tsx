
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'

import {
    createDefectComment,
    deleteDefectComment,
    getDefectActivities,
    getDefectComments,
    updateDefectComment,
} from '../../services/defectDiscussionService'

import type {
    DefectActivityResponse,
    DefectCommentResponse,
    PaginatedResponse,
} from '../../types/defectDiscussion'

import './defectDiscussion.css'

type Props = {
    projectId: number
    defectId: number
    defectVersion: number
    token: string | null
    currentUserId: number | null
}

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function formatDate(value: string | null): string {
    if (!value) return 'Unknown date'

    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleString()
}

function getMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'The request failed.'
}

function describeActivity(
    activity: DefectActivityResponse,
): string {
    switch (activity.eventType) {
        case 'CREATED':
            return 'Created the defect'

        case 'ASSIGNED':
            return `Assigned to ${activity.newAssigneeName ?? 'a developer'
                }`

        case 'REASSIGNED':
            return `Reassigned from ${activity.oldAssigneeName ?? 'Unassigned'
                } to ${activity.newAssigneeName ?? 'Unassigned'
                }`

        case 'STATUS_CHANGED':
            return `Changed status from ${activity.oldStatus
                    ? readable(activity.oldStatus)
                    : 'Unknown'
                } to ${activity.newStatus
                    ? readable(activity.newStatus)
                    : 'Unknown'
                }`

        default:
            return readable(activity.eventType)
    }
}

export default function DefectDiscussionPanel({
    projectId,
    defectId,
    defectVersion,
    token,
    currentUserId,
}: Props) {
    // ==========================================
    // ACTIVITY STATE
    // ==========================================

    const [activityPage, setActivityPage] = useState(0)

    const [activities, setActivities] =
        useState<PaginatedResponse<DefectActivityResponse> | null>(null)

    const [completedActivityKey, setCompletedActivityKey] =
        useState<string | null>(null)

    const [activityError, setActivityError] =
        useState<string | null>(null)

    const [activityRefresh, setActivityRefresh] =
        useState(0)

    // ==========================================
    // COMMENT STATE
    // ==========================================

    const [commentPage, setCommentPage] = useState(0)

    const [comments, setComments] =
        useState<PaginatedResponse<DefectCommentResponse> | null>(null)

    const [completedCommentKey, setCompletedCommentKey] =
        useState<string | null>(null)

    const [commentError, setCommentError] =
        useState<string | null>(null)

    const [commentRefresh, setCommentRefresh] =
        useState(0)

    // Request identity changes whenever data must reload.
    const activityKey = JSON.stringify([
        token, projectId, defectId, defectVersion,
        activityPage, activityRefresh,
    ])

    const commentKey = JSON.stringify([
        token, projectId, defectId,
        commentPage, commentRefresh,
    ])

    const activityLoading =
        completedActivityKey !== activityKey

    const commentLoading =
        completedCommentKey !== commentKey

    const [newComment, setNewComment] = useState('')

    const [editingId, setEditingId] =
        useState<number | null>(null)

    const [editingBody, setEditingBody] = useState('')

    const [confirmDeleteId, setConfirmDeleteId] =
        useState<number | null>(null)

    const [busy, setBusy] = useState(false)

    const [notice, setNotice] =
        useState<string | null>(null)

    // ==========================================
    // LOAD ACTIVITY HISTORY
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()


        void getDefectActivities(
            token,
            projectId,
            defectId,
            activityPage,
            10,
            controller.signal,
        )
            .then(result => {
                if (!controller.signal.aborted) {
                    setActivities(result)
                    setActivityError(null)
                }
            })
            .catch(caught => {
                if (!controller.signal.aborted) {
                    setActivities(null)
                    setActivityError(getMessage(caught))
                }
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setCompletedActivityKey(activityKey)
                }
            })

        return () => controller.abort()
    }, [
        token,
        projectId,
        defectId,
        defectVersion,
        activityPage,
        activityRefresh,
        activityKey,
    ])

    // ==========================================
    // LOAD COMMENTS
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()


        void getDefectComments(
            token,
            projectId,
            defectId,
            commentPage,
            10,
            controller.signal,
        )
            .then(result => {
                if (!controller.signal.aborted) {
                    setComments(result)
                    setCommentError(null)
                }
            })
            .catch(caught => {
                if (!controller.signal.aborted) {
                    setComments(null)
                    setCommentError(getMessage(caught))
                }
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setCompletedCommentKey(commentKey)
                }
            })

        return () => controller.abort()
    }, [
        token,
        projectId,
        defectId,
        commentPage,
        commentRefresh,
        commentKey,
    ])

    function refreshActivities(): void {
        setActivityRefresh(value => value + 1)
    }

    function refreshComments(): void {
        setCommentRefresh(value => value + 1)
    }

    // ==========================================
    // CREATE COMMENT
    // ==========================================

    async function handleCreate(
        event: FormEvent<HTMLFormElement>,
    ): Promise<void> {
        event.preventDefault()

        if (busy) return

        const body = newComment.trim()

        if (!body || body.length > 5000) {
            setCommentError(
                'Enter a comment of 1 to 5000 characters.',
            )
            return
        }

        setBusy(true)
        setCommentError(null)
        setNotice(null)

        try {
            await createDefectComment(
                token,
                projectId,
                defectId,
                { body },
            )

            setNewComment('')
            setNotice('Comment added successfully.')

            setCommentPage(0)
            refreshComments()
        } catch (caught) {
            setCommentError(getMessage(caught))
        } finally {
            setBusy(false)
        }
    }

    // ==========================================
    // EDIT COMMENT
    // ==========================================

    function startEditing(
        comment: DefectCommentResponse,
    ): void {
        if (comment.authorId !== currentUserId) return

        setEditingId(comment.id)
        setEditingBody(comment.body)
        setConfirmDeleteId(null)
        setNotice(null)
        setCommentError(null)
    }

    async function handleEdit(
        event: FormEvent<HTMLFormElement>,
        comment: DefectCommentResponse,
    ): Promise<void> {
        event.preventDefault()

        if (
            busy ||
            comment.authorId !== currentUserId
        ) {
            return
        }

        const body = editingBody.trim()

        if (!body || body.length > 5000) {
            setCommentError(
                'Enter a comment of 1 to 5000 characters.',
            )
            return
        }

        setBusy(true)
        setCommentError(null)

        try {
            await updateDefectComment(
                token,
                projectId,
                defectId,
                comment.id,
                {
                    body,
                    expectedVersion: comment.version,
                },
            )

            setEditingId(null)
            setEditingBody('')
            setNotice('Comment updated successfully.')
            refreshComments()
        } catch (caught) {
            setCommentError(getMessage(caught))
        } finally {
            setBusy(false)
        }
    }

    // ==========================================
    // DELETE COMMENT
    // ==========================================

    async function handleDelete(
        comment: DefectCommentResponse,
    ): Promise<void> {
        if (
            busy ||
            comment.authorId !== currentUserId
        ) {
            return
        }

        setBusy(true)
        setCommentError(null)

        try {
            await deleteDefectComment(
                token,
                projectId,
                defectId,
                comment.id,
                comment.version,
            )

            setConfirmDeleteId(null)
            setNotice('Comment deleted successfully.')
            refreshComments()
        } catch (caught) {
            setCommentError(getMessage(caught))
        } finally {
            setBusy(false)
        }
    }

    // ==========================================
    // UI
    // ==========================================

    return (
        <div className="dt-discussion">

            {/* ACTIVITY HISTORY */}

            <section
                className="dt-discussion-card"
                aria-label="Defect activity history"
            >
                <div className="dt-discussion-heading">
                    <div>
                        <h3>Activity History</h3>
                        <p>
                            A chronological audit trail
                            of defect changes.
                        </p>
                    </div>

                    <button
                        type="button"
                        className="dt-defect-secondary-button"
                        onClick={refreshActivities}
                        disabled={activityLoading}
                    >
                        Refresh Activity
                    </button>
                </div>

                {activityLoading && (
                    <p role="status">
                        Loading activity history...
                    </p>
                )}

                {!activityLoading && activityError && (
                    <div
                        className="dt-defect-error"
                        role="alert"
                    >
                        {activityError}
                    </div>
                )}

                {!activityLoading &&
                    !activityError &&
                    activities && (
                        <>
                            {activities.content.length === 0 ? (
                                <p className="dt-defect-state">
                                    No activity recorded yet.
                                </p>
                            ) : (
                                <ol className="dt-activity-list">
                                    {activities.content.map(activity => (
                                        <li
                                            key={activity.id}
                                            className="dt-activity-item"
                                        >
                                            <span
                                                className="dt-activity-marker"
                                                aria-hidden="true"
                                            />

                                            <div>
                                                <strong>
                                                    {activity.actorName}
                                                </strong>

                                                <p>
                                                    {describeActivity(
                                                        activity,
                                                    )}
                                                </p>

                                                <time
                                                    dateTime={
                                                        activity.occurredAt
                                                    }
                                                >
                                                    {formatDate(
                                                        activity.occurredAt,
                                                    )}
                                                </time>
                                            </div>
                                        </li>
                                    ))}
                                </ol>
                            )}

                            {activities.totalPages > 1 && (
                                <div className="dt-defect-pagination">
                                    <button
                                        type="button"
                                        className="dt-defect-secondary-button"
                                        disabled={activityPage === 0}
                                        onClick={() =>
                                            setActivityPage(page =>
                                                Math.max(0, page - 1),
                                            )
                                        }
                                    >
                                        Previous
                                    </button>

                                    <span>
                                        Page {activityPage + 1}
                                        {' '}of {activities.totalPages}
                                    </span>

                                    <button
                                        type="button"
                                        className="dt-defect-secondary-button"
                                        disabled={
                                            activityPage + 1 >=
                                            activities.totalPages
                                        }
                                        onClick={() =>
                                            setActivityPage(page => page + 1)
                                        }
                                    >
                                        Next
                                    </button>
                                </div>
                            )}
                        </>
                    )}
            </section>

            {/* COMMENTS */}

            <section
                className="dt-discussion-card"
                aria-label="Defect comments"
            >
                <div className="dt-discussion-heading">
                    <div>
                        <h3>Defect Comments</h3>

                        <p>
                            Discuss investigation,
                            reproduction, fixes,
                            and verification.
                        </p>
                    </div>

                    <button
                        type="button"
                        className="dt-defect-secondary-button"
                        onClick={refreshComments}
                        disabled={commentLoading || busy}
                    >
                        Refresh Comments
                    </button>
                </div>

                {notice && (
                    <div
                        className="dt-defect-success"
                        role="status"
                    >
                        {notice}
                    </div>
                )}

                {!commentLoading && commentError && (
                    <div
                        className="dt-defect-error"
                        role="alert"
                    >
                        {commentError}
                    </div>
                )}

                {/* ADD COMMENT */}

                <form
                    className="dt-discussion-form"
                    onSubmit={event =>
                        void handleCreate(event)
                    }
                >
                    <label htmlFor="dt-new-comment">
                        Add a comment
                    </label>

                    <textarea
                        id="dt-new-comment"
                        rows={3}
                        required
                        maxLength={5000}
                        value={newComment}
                        disabled={busy}
                        placeholder="Describe your findings or provide an update..."
                        onChange={event =>
                            setNewComment(event.target.value)
                        }
                    />

                    <button
                        type="submit"
                        className="dt-defect-primary-button"
                        disabled={
                            busy ||
                            !newComment.trim()
                        }
                    >
                        {busy
                            ? 'Saving...'
                            : 'Post Comment'}
                    </button>
                </form>

                {/* COMMENT LIST */}

                {commentLoading && (
                    <p role="status">
                        Loading comments...
                    </p>
                )}

                {!commentLoading &&
                    comments &&
                    !commentError && (
                        <>
                            {comments.content.length === 0 ? (
                                <p className="dt-defect-state">
                                    No comments yet.
                                    Start the discussion above.
                                </p>
                            ) : (
                                <div className="dt-comment-list">
                                    {comments.content.map(comment => {
                                        const isAuthor =
                                            currentUserId !== null &&
                                            comment.authorId === currentUserId

                                        const isEditing =
                                            editingId === comment.id

                                        const isDeleting =
                                            confirmDeleteId === comment.id

                                        return (
                                            <article
                                                key={comment.id}
                                                className="dt-comment"
                                            >
                                                <div className="dt-comment-header">
                                                    <div>
                                                        <strong>
                                                            {comment.authorName}
                                                        </strong>

                                                        <span>
                                                            {formatDate(
                                                                comment.createdAt,
                                                            )}

                                                            {comment.editedAt &&
                                                                ' · Edited'}
                                                        </span>
                                                    </div>

                                                    {isAuthor &&
                                                        !isEditing &&
                                                        !isDeleting && (
                                                            <div className="dt-comment-actions">
                                                                <button
                                                                    type="button"
                                                                    onClick={() =>
                                                                        startEditing(comment)
                                                                    }
                                                                    disabled={busy}
                                                                >
                                                                    Edit
                                                                </button>

                                                                <button
                                                                    type="button"
                                                                    onClick={() => {
                                                                        setConfirmDeleteId(
                                                                            comment.id,
                                                                        )
                                                                        setEditingId(null)
                                                                    }}
                                                                    disabled={busy}
                                                                >
                                                                    Delete
                                                                </button>
                                                            </div>
                                                        )}
                                                </div>

                                                {isEditing ? (
                                                    <form
                                                        className="dt-discussion-form"
                                                        onSubmit={event =>
                                                            void handleEdit(
                                                                event,
                                                                comment,
                                                            )
                                                        }
                                                    >
                                                        <label
                                                            htmlFor={`edit-comment-${comment.id}`}
                                                        >
                                                            Edit comment
                                                        </label>

                                                        <textarea
                                                            id={`edit-comment-${comment.id}`}
                                                            value={editingBody}
                                                            rows={3}
                                                            maxLength={5000}
                                                            required
                                                            disabled={busy}
                                                            onChange={event =>
                                                                setEditingBody(
                                                                    event.target.value,
                                                                )
                                                            }
                                                        />

                                                        <div className="dt-comment-actions">
                                                            <button
                                                                type="submit"
                                                                className="dt-defect-primary-button"
                                                                disabled={
                                                                    busy ||
                                                                    !editingBody.trim()
                                                                }
                                                            >
                                                                Save Changes
                                                            </button>

                                                            <button
                                                                type="button"
                                                                className="dt-defect-secondary-button"
                                                                disabled={busy}
                                                                onClick={() =>
                                                                    setEditingId(null)
                                                                }
                                                            >
                                                                Cancel
                                                            </button>
                                                        </div>
                                                    </form>
                                                ) : (
                                                    <p className="dt-comment-body">
                                                        {comment.body}
                                                    </p>
                                                )}

                                                {isDeleting && (
                                                    <div className="dt-comment-confirm">
                                                        <p>
                                                            Delete this comment?
                                                        </p>

                                                        <button
                                                            type="button"
                                                            className="dt-comment-delete"
                                                            disabled={busy}
                                                            onClick={() =>
                                                                void handleDelete(
                                                                    comment,
                                                                )
                                                            }
                                                        >
                                                            Confirm Delete
                                                        </button>

                                                        <button
                                                            type="button"
                                                            className="dt-defect-secondary-button"
                                                            disabled={busy}
                                                            onClick={() =>
                                                                setConfirmDeleteId(null)
                                                            }
                                                        >
                                                            Cancel
                                                        </button>
                                                    </div>
                                                )}
                                            </article>
                                        )
                                    })}
                                </div>
                            )}

                            {comments.totalPages > 1 && (
                                <div className="dt-defect-pagination">
                                    <button
                                        type="button"
                                        className="dt-defect-secondary-button"
                                        disabled={commentPage === 0 || busy}
                                        onClick={() =>
                                            setCommentPage(page =>
                                                Math.max(0, page - 1),
                                            )
                                        }
                                    >
                                        Previous
                                    </button>

                                    <span>
                                        Page {commentPage + 1}
                                        {' '}of {comments.totalPages}
                                    </span>

                                    <button
                                        type="button"
                                        className="dt-defect-secondary-button"
                                        disabled={
                                            busy ||
                                            commentPage + 1 >=
                                            comments.totalPages
                                        }
                                        onClick={() =>
                                            setCommentPage(page => page + 1)
                                        }
                                    >
                                        Next
                                    </button>
                                </div>
                            )}
                        </>
                    )}
            </section>
        </div>
    )
}
