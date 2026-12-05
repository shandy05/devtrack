
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'

import {
    assignDefect,
    updateDefectStatus,
} from '../../services/defectService'

import {
    getProjectMembers,
} from '../../services/projectMemberService'

import type {
    DefectResponse,
    DefectStatus,
} from '../../types/defect'

import type {
    ProjectMemberResponse,
    ProjectMemberRole,
} from '../../types/project'

// ==========================================
// COMPONENT PROPS
// ==========================================

type Props = {
    projectId: number
    token: string | null
    defect: DefectResponse

    currentUserId: number | null
    platformRole: string | null

    onUpdated: (defect: DefectResponse) => void
    onClose: () => void
}

// ==========================================
// HELPERS
// ==========================================

function readable(value: string): string {
    return value.replaceAll('_', ' ')
}

function errorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Unable to update defect.'
}

// ==========================================
// DEFECT WORKFLOW
// ==========================================

export default function DefectWorkflowPanel({
    projectId,
    token,
    defect,
    currentUserId,
    platformRole,
    onUpdated,
    onClose,
}: Props) {
    const [memberLoad, setMemberLoad] = useState<{
        requestKey: string
        members: ProjectMemberResponse[]
        error: string | null
    } | null>(null)

    const memberRequestKey = JSON.stringify([
        projectId,
        token,
    ])

    // Ignore data belonging to another project or token.
    const currentMemberLoad =
        memberLoad?.requestKey === memberRequestKey
            ? memberLoad
            : null

    const members = currentMemberLoad?.members ?? []
    const membersError = currentMemberLoad?.error ?? null
    const loadingMembers = currentMemberLoad === null

    const [busy, setBusy] = useState(false)

    const [error, setError] =
        useState<string | null>(null)

    const [developerId, setDeveloperId] =
        useState('')

    const [nextStatus, setNextStatus] =
        useState<DefectStatus | ''>('')

    // ==========================================
    // LOAD PROJECT MEMBERS
    // ==========================================

    useEffect(() => {
        const controller = new AbortController()

        void getProjectMembers(
            token,
            projectId,
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) return

                setMemberLoad({
                    requestKey: memberRequestKey,
                    members: result,
                    error: null,
                })
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setMemberLoad({
                    requestKey: memberRequestKey,
                    members: [],
                    error: errorMessage(caught),
                })
            })

        return () => controller.abort()
    }, [token, projectId, memberRequestKey])

    // ==========================================
    // ACTIVE MEMBERSHIP CHECK
    // ==========================================

    function hasMembership(
        role: ProjectMemberRole,
    ): boolean {
        if (currentUserId === null) {
            return false
        }

        return members.some(member =>
            member.active &&
            member.userId === currentUserId &&
            member.memberRole === role,
        )
    }

    const isAdmin = platformRole === 'ADMIN'

    const isProjectManager =
        platformRole === 'PROJECT_MANAGER' &&
        hasMembership('PROJECT_MANAGER')

    const isTester =
        platformRole === 'TESTER' &&
        hasMembership('TESTER')

    const isAssignedDeveloper =
        platformRole === 'DEVELOPER' &&
        currentUserId !== null &&
        defect.assignedToId === currentUserId &&
        hasMembership('DEVELOPER')

    const canManageWorkflow =
        isAdmin || isProjectManager

    const canReview =
        canManageWorkflow || isTester

    // ==========================================
    // ASSIGNMENT PERMISSIONS
    // ==========================================

    const assignableStatuses: DefectStatus[] = [
        'NEW',
        'TRIAGED',
        'ASSIGNED',
        'REOPENED',
    ]

    const canAssign =
        canManageWorkflow &&
        assignableStatuses.includes(defect.status)

    const eligibleDevelopers = members.filter(
        member =>
            member.active &&
            member.memberRole === 'DEVELOPER',
    )

    // ==========================================
    // ALLOWED STATUS TRANSITIONS
    // ==========================================

    const statusOptions: DefectStatus[] = []

    switch (defect.status) {
        case 'NEW':
            if (canManageWorkflow) {
                statusOptions.push(
                    'TRIAGED',
                    'REJECTED',
                )
            }
            break

        case 'ASSIGNED':
            if (isAssignedDeveloper) {
                statusOptions.push('IN_PROGRESS')
            }
            break

        case 'IN_PROGRESS':
            if (isAssignedDeveloper) {
                statusOptions.push('RESOLVED')
            }
            break

        case 'RESOLVED':
            if (canReview) {
                statusOptions.push(
                    'VERIFIED',
                    'REOPENED',
                )
            }
            break

        case 'VERIFIED':
            if (canManageWorkflow) {
                statusOptions.push('CLOSED')
            }

            if (canReview) {
                statusOptions.push('REOPENED')
            }
            break

        case 'REOPENED':
            if (isAssignedDeveloper) {
                statusOptions.push('IN_PROGRESS')
            }
            break

        case 'TRIAGED':
        case 'CLOSED':
        case 'REJECTED':
            break
    }

    // ==========================================
    // ASSIGN DEFECT
    // ==========================================

    async function handleAssignment(
        event: FormEvent<HTMLFormElement>,
    ): Promise<void> {
        event.preventDefault()

        if (busy || !canAssign) {
            return
        }

        const normalizedId = developerId.trim()
        const assigneeId = Number(normalizedId)

        if (
            !/^[1-9]\d*$/.test(normalizedId) ||
            !Number.isSafeInteger(assigneeId)
        ) {
            setError('Select a valid developer.')
            return
        }

        const isEligible = eligibleDevelopers.some(
            member => member.userId === assigneeId,
        )

        if (!isEligible) {
            setError(
                'Select an active project developer.',
            )
            return
        }

        if (defect.assignedToId === assigneeId) {
            setError(
                'This defect is already assigned to that developer.',
            )
            return
        }

        setBusy(true)
        setError(null)

        try {
            const updated = await assignDefect(
                token,
                projectId,
                defect.id,
                {
                    assigneeId,
                    expectedVersion: defect.version,
                },
            )

            setDeveloperId('')
            setNextStatus('')

            onUpdated(updated)
        } catch (caught) {
            setError(errorMessage(caught))
        } finally {
            setBusy(false)
        }
    }

    // ==========================================
    // UPDATE DEFECT STATUS
    // ==========================================

    async function handleStatusUpdate(
        event: FormEvent<HTMLFormElement>,
    ): Promise<void> {
        event.preventDefault()

        if (busy) {
            return
        }

        if (
            !nextStatus ||
            !statusOptions.includes(nextStatus)
        ) {
            setError(
                'Select an allowed status transition.',
            )
            return
        }

        setBusy(true)
        setError(null)

        try {
            const updated = await updateDefectStatus(
                token,
                projectId,
                defect.id,
                {
                    status: nextStatus,
                    expectedVersion: defect.version,
                },
            )

            setNextStatus('')
            setDeveloperId('')

            onUpdated(updated)
        } catch (caught) {
            setError(errorMessage(caught))
        } finally {
            setBusy(false)
        }
    }

    // ==========================================
    // RENDER
    // ==========================================

    return (
        <section
            className="dt-defect-create"
            aria-label={`Defect ${defect.id} workflow`}
        >
            <div className="dt-defect-toolbar">
                <div>
                    <p className="projects-eyebrow">
                        DEFECT WORKFLOW
                    </p>

                    <h3>
                        Defect #{defect.id}: {defect.title}
                    </h3>

                    <p>
                        Current status: {' '}
                        <strong>
                            {readable(defect.status)}
                        </strong>
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-defect-secondary-button"
                    onClick={onClose}
                    disabled={busy}
                >
                    Close Workflow
                </button>
            </div>

            <div className="dt-defect-state">
                <p>
                    <strong>Assigned to: </strong>
                    {defect.assignedToName ??
                        'Unassigned'}
                </p>

                <p>
                    <strong>Priority: </strong>
                    {defect.priority}
                </p>

                <p>
                    <strong>Severity: </strong>
                    {defect.severity}
                </p>

                <p>
                    <strong>Version: </strong>
                    {defect.version}
                </p>
            </div>

            {loadingMembers && (
                <p
                    className="dt-defect-state"
                    role="status"
                >
                    Checking project memberships...
                </p>
            )}

            {membersError && (
                <div
                    className="dt-defect-error"
                    role="alert"
                >
                    Unable to verify project members:
                    {' '}{membersError}
                </div>
            )}

            {error && (
                <div
                    className="dt-defect-error"
                    role="alert"
                >
                    {error}
                </div>
            )}

            {/* ==================================
                ASSIGN DEVELOPER
                ================================== */}

            {!loadingMembers && canAssign && (
                <form
                    className="dt-defect-form"
                    onSubmit={event =>
                        void handleAssignment(event)
                    }
                >
                    <div>
                        <h3>Assign Developer</h3>

                        <p>
                            Select an active Developer
                            from this project's members.
                            Assignment automatically sets
                            the defect status to ASSIGNED.
                        </p>
                    </div>

                    {eligibleDevelopers.length === 0 ? (
                        <div className="dt-defect-state">
                            No active project developers
                            are available. Add a Developer
                            in Project Members first.
                        </div>
                    ) : (
                        <div className="dt-defect-form-grid">
                            <div className="dt-defect-field">
                                <label htmlFor="workflow-developer">
                                    Developer
                                </label>

                                <select
                                    id="workflow-developer"
                                    value={developerId}
                                    disabled={busy}
                                    required
                                    onChange={event =>
                                        setDeveloperId(
                                            event.target.value,
                                        )
                                    }
                                >
                                    <option value="">
                                        Select Developer
                                    </option>

                                    {eligibleDevelopers.map(
                                        member => (
                                            <option
                                                key={member.membershipId}
                                                value={member.userId}
                                                disabled={
                                                    member.userId ===
                                                    defect.assignedToId
                                                }
                                            >
                                                {member.fullName}
                                                {' '}— ID {member.userId}
                                            </option>
                                        ),
                                    )}
                                </select>
                            </div>

                            <div className="dt-defect-field">
                                <label>
                                    Assignment Action
                                </label>

                                <button
                                    type="submit"
                                    className="dt-defect-primary-button"
                                    disabled={busy || !developerId}
                                >
                                    {busy
                                        ? 'Updating...'
                                        : 'Assign Developer'}
                                </button>
                            </div>
                        </div>
                    )}
                </form>
            )}

            {/* ==================================
                CHANGE STATUS
                ================================== */}

            {!loadingMembers &&
                statusOptions.length > 0 && (
                    <form
                        className="dt-defect-form"
                        onSubmit={event =>
                            void handleStatusUpdate(event)
                        }
                    >
                        <div>
                            <h3>Update Defect Status</h3>

                            <p>
                                Available transitions depend
                                on your project role and the
                                current workflow state.
                            </p>
                        </div>

                        <div className="dt-defect-form-grid">
                            <div className="dt-defect-field">
                                <label htmlFor="workflow-status">
                                    Next Status
                                </label>

                                <select
                                    id="workflow-status"
                                    value={nextStatus}
                                    required
                                    disabled={busy}
                                    onChange={event =>
                                        setNextStatus(
                                            event.target.value as
                                            DefectStatus | '',
                                        )
                                    }
                                >
                                    <option value="">
                                        Select Next Status
                                    </option>

                                    {statusOptions.map(
                                        status => (
                                            <option
                                                key={status}
                                                value={status}
                                            >
                                                {readable(status)}
                                            </option>
                                        ),
                                    )}
                                </select>
                            </div>

                            <div className="dt-defect-field">
                                <label>
                                    Status Action
                                </label>

                                <button
                                    type="submit"
                                    className="dt-defect-primary-button"
                                    disabled={busy || !nextStatus}
                                >
                                    {busy
                                        ? 'Updating...'
                                        : 'Update Status'}
                                </button>
                            </div>
                        </div>
                    </form>
                )}

            {/* ==================================
                READ-ONLY MESSAGE
                ================================== */}

            {!loadingMembers &&
                !canAssign &&
                statusOptions.length === 0 && (
                    <p className="dt-defect-state">
                        No workflow actions are available
                        for your role and this defect's
                        current status.
                    </p>
                )}

            {defect.status === 'TRIAGED' && (
                <p className="dt-defect-state">
                    A triaged defect moves to ASSIGNED
                    through the Assign Developer action.
                </p>
            )}

            <p className="dt-defect-state">
                Updates use the current defect version.
                If another user has modified this defect,
                refresh the list before retrying.
            </p>
        </section>
    )
}
