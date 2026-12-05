
import { useEffect, useId, useState } from 'react'
import type { FormEvent } from 'react'

import {
    addProjectMember,
    getProjectMembers,
    removeProjectMember,
} from '../../services/projectMemberService'

import type {
    ProjectMemberResponse,
    ProjectMemberRole,
    ProjectResponse,
} from '../../types/project'

import './projectMembers.css'

type Props = {
    project: ProjectResponse
    token: string | null
    currentUserId: number | null
    platformRole: string | null
}

function messageFrom(error: unknown): string {
    return error instanceof Error
        ? error.message
        : 'Project members could not be updated.'
}

function formatRole(role: ProjectMemberRole): string {
    return role.replaceAll('_', ' ')
}

function formatJoinedAt(value: string): string {
    const date = new Date(value)

    return Number.isNaN(date.getTime())
        ? 'Date unavailable'
        : date.toLocaleDateString()
}

export default function ProjectMembersSection({
    project,
    token,
    currentUserId,
    platformRole,
}: Props) {
    const userIdInputId = useId()
    const memberRoleSelectId = useId()

    const [expanded, setExpanded] = useState(false)

    const [memberResult, setMemberResult] = useState<{
        requestKey: string
        members: ProjectMemberResponse[]
        hasLoaded: boolean
        error: string | null
    } | null>(null)

    const [saving, setSaving] = useState(false)
    const [error, setError] = useState<string | null>(null)
    const [notice, setNotice] = useState<string | null>(null)
    const [refreshVersion, setRefreshVersion] = useState(0)

    const memberRequestKey = JSON.stringify([
        project.id, token, refreshVersion,
    ])

    const currentMemberResult =
        memberResult?.requestKey === memberRequestKey
            ? memberResult
            : null

    const members = currentMemberResult?.members ?? []
    const hasLoaded = currentMemberResult?.hasLoaded ?? false
    const loading = expanded && currentMemberResult === null
    const displayError =
        error ?? currentMemberResult?.error ?? null

    const [memberUserId, setMemberUserId] = useState('')

    const [memberRole, setMemberRole] =
        useState<ProjectMemberRole>('DEVELOPER')

    const [confirmRemovalId, setConfirmRemovalId] =
        useState<number | null>(null)

    // ==========================================
    // PERMISSIONS
    // ==========================================

    const archived = project.status === 'ARCHIVED'
    const isAdmin = platformRole === 'ADMIN'

    const isProjectManager =
        platformRole === 'PROJECT_MANAGER' &&
        currentUserId !== null &&
        members.some(
            member =>
                member.active &&
                member.userId === currentUserId &&
                member.memberRole === 'PROJECT_MANAGER',
        )

    const canManage = isAdmin || isProjectManager
    const canModify = canManage && !archived

    // ==========================================
    // LOAD PROJECT MEMBERS
    // ==========================================

    useEffect(() => {
        if (!expanded) return

        const controller = new AbortController()

        void getProjectMembers(
            token,
            project.id,
            controller.signal,
        )
            .then(result => {
                if (controller.signal.aborted) return

                setMemberResult({
                    requestKey: memberRequestKey,
                    members: result,
                    hasLoaded: true,
                    error: null,
                })
            })
            .catch(caught => {
                if (controller.signal.aborted) return

                setMemberResult({
                    requestKey: memberRequestKey,
                    members: [],
                    hasLoaded: false,
                    error: messageFrom(caught),
                })
            })

        return () => controller.abort()
    }, [expanded, token, project.id, memberRequestKey])

    function reloadMembers(): void {
        setNotice(null)
        setConfirmRemovalId(null)
        setRefreshVersion(version => version + 1)
    }

    // ==========================================
    // ADD PROJECT MEMBER
    // ==========================================

    async function handleAdd(
        event: FormEvent<HTMLFormElement>,
    ): Promise<void> {
        event.preventDefault()

        if (!canModify || saving) return

        const trimmed = memberUserId.trim()
        const targetId = Number(trimmed)

        if (
            !/^[1-9]\d*$/.test(trimmed) ||
            !Number.isSafeInteger(targetId)
        ) {
            setError('Enter a valid positive user ID.')
            return
        }

        setError(null)
        setNotice(null)
        setSaving(true)

        try {
            await addProjectMember(token, project.id, {
                userId: targetId,
                memberRole,
            })

            setMemberUserId('')

            setNotice(
                'Member added successfully. An inactive membership is reactivated if it exists.',
            )

            setRefreshVersion(version => version + 1)
        } catch (caught) {
            setError(messageFrom(caught))
        } finally {
            setSaving(false)
        }
    }

    // ==========================================
    // REMOVE PROJECT MEMBER
    // ==========================================

    async function handleRemove(
        membershipId: number,
    ): Promise<void> {
        if (!canModify || saving) return

        setSaving(true)
        setError(null)
        setNotice(null)

        try {
            await removeProjectMember(
                token,
                project.id,
                membershipId,
            )

            setConfirmRemovalId(null)
            setNotice('Project member removed successfully.')

            setRefreshVersion(version => version + 1)
        } catch (caught) {
            setError(messageFrom(caught))
        } finally {
            setSaving(false)
        }
    }

    function canRemove(
        member: ProjectMemberResponse,
    ): boolean {
        return (
            canModify &&
            member.userId !== project.createdById &&
            member.userId !== currentUserId &&
            (
                isAdmin ||
                member.memberRole !== 'PROJECT_MANAGER'
            )
        )
    }

    // ==========================================
    // UI
    // ==========================================

    return (
        <section className="project-detail-panel dt-members-panel">

            <div className="project-detail-section-heading dt-members-heading">
                <div>
                    <p className="projects-eyebrow">
                        PROJECT TEAM
                    </p>

                    <h2>Project Members</h2>

                    <p>
                        View assigned teammates and manage
                        access to this project.
                    </p>
                </div>

                <button
                    type="button"
                    className="dt-members-toggle"
                    aria-expanded={expanded}
                    onClick={() => {
                        if (!expanded) {
                            setError(null)
                            setRefreshVersion(value => value + 1)
                        }
                        setExpanded(value => !value)
                    }}
                    disabled={saving}
                >
                    {expanded ? 'Hide Members' : 'View Members'}
                </button>
            </div>

            {expanded && (
                <div className="dt-members-content">

                    {/* MEMBER TOOLBAR */}

                    <div className="dt-members-toolbar">
                        <span>
                            {hasLoaded
                                ? `${members.length} active ${members.length === 1
                                    ? 'member'
                                    : 'members'
                                }`
                                : 'Loading project team'}
                        </span>

                        <button
                            type="button"
                            className="dt-members-secondary"
                            onClick={reloadMembers}
                            disabled={loading || saving}
                        >
                            Refresh Members
                        </button>
                    </div>

                    {/* NOTICES */}

                    {archived && (
                        <p
                            className="dt-members-info"
                            role="status"
                        >
                            This project is archived.
                            Membership changes are disabled.
                        </p>
                    )}

                    {displayError && (
                        <p
                            className="dt-members-error"
                            role="alert"
                        >
                            {displayError}
                        </p>
                    )}

                    {notice && (
                        <p
                            className="dt-members-success"
                            role="status"
                        >
                            {notice}
                        </p>
                    )}

                    {loading && (
                        <p
                            className="dt-members-info"
                            role="status"
                        >
                            Loading members...
                        </p>
                    )}

                    {/* MEMBER LIST */}

                    {!loading && hasLoaded && (
                        <>
                            {members.length === 0 ? (
                                <p className="dt-members-empty">
                                    No active project members found.
                                </p>
                            ) : (
                                <div className="dt-members-table-wrap">
                                    <table className="dt-members-table">
                                        <thead>
                                            <tr>
                                                <th scope="col">Member</th>
                                                <th scope="col">Role</th>
                                                <th scope="col">Joined</th>

                                                {canModify && (
                                                    <th scope="col">
                                                        Action
                                                    </th>
                                                )}
                                            </tr>
                                        </thead>

                                        <tbody>
                                            {members.map(member => (
                                                <tr key={member.membershipId}>
                                                    <td>
                                                        <strong>
                                                            {member.fullName}
                                                        </strong>

                                                        <span className="dt-members-email">
                                                            {member.email}
                                                        </span>

                                                        <span className="dt-members-id">
                                                            User #{member.userId}
                                                        </span>
                                                    </td>

                                                    <td>
                                                        {formatRole(
                                                            member.memberRole,
                                                        )}
                                                    </td>

                                                    <td>
                                                        {formatJoinedAt(
                                                            member.joinedAt,
                                                        )}
                                                    </td>

                                                    {canModify && (
                                                        <td>
                                                            {canRemove(member) && (
                                                                confirmRemovalId ===
                                                                    member.membershipId ? (
                                                                    <div className="dt-members-confirm">
                                                                        <span>
                                                                            Remove this member?
                                                                        </span>

                                                                        <button
                                                                            type="button"
                                                                            className="dt-members-danger"
                                                                            disabled={saving}
                                                                            onClick={() =>
                                                                                void handleRemove(
                                                                                    member.membershipId,
                                                                                )
                                                                            }
                                                                        >
                                                                            Confirm
                                                                        </button>

                                                                        <button
                                                                            type="button"
                                                                            className="dt-members-secondary"
                                                                            disabled={saving}
                                                                            onClick={() =>
                                                                                setConfirmRemovalId(null)
                                                                            }
                                                                        >
                                                                            Cancel
                                                                        </button>
                                                                    </div>
                                                                ) : (
                                                                    <button
                                                                        type="button"
                                                                        className="dt-members-danger-outline"
                                                                        disabled={saving}
                                                                        onClick={() =>
                                                                            setConfirmRemovalId(
                                                                                member.membershipId,
                                                                            )
                                                                        }
                                                                    >
                                                                        Remove
                                                                    </button>
                                                                )
                                                            )}

                                                            {!canRemove(member) && (
                                                                <span className="dt-members-protected">
                                                                    Protected
                                                                </span>
                                                            )}
                                                        </td>
                                                    )}
                                                </tr>
                                            ))}
                                        </tbody>
                                    </table>
                                </div>
                            )}

                            {/* ADD MEMBER FORM */}

                            {canModify ? (
                                <form
                                    className="dt-members-form"
                                    onSubmit={event =>
                                        void handleAdd(event)
                                    }
                                >
                                    <h3>Add an existing user</h3>

                                    <p>
                                        Enter an existing DevTrack user ID.
                                        The selected project role must match
                                        that user's platform role.
                                    </p>

                                    <div className="dt-members-fields">
                                        <div className="dt-members-field">
                                            <label htmlFor={userIdInputId}>
                                                User ID
                                            </label>

                                            <input
                                                id={userIdInputId}
                                                type="number"
                                                min="1"
                                                step="1"
                                                placeholder="e.g. 5"
                                                value={memberUserId}
                                                onChange={event =>
                                                    setMemberUserId(
                                                        event.target.value,
                                                    )
                                                }
                                                required
                                                disabled={saving}
                                            />
                                        </div>

                                        <div className="dt-members-field">
                                            <label htmlFor={memberRoleSelectId}>
                                                Project Role
                                            </label>

                                            <select
                                                id={memberRoleSelectId}
                                                value={memberRole}
                                                onChange={event =>
                                                    setMemberRole(
                                                        event.target.value as ProjectMemberRole,
                                                    )
                                                }
                                                disabled={saving}
                                            >
                                                <option value="DEVELOPER">
                                                    Developer
                                                </option>

                                                <option value="TESTER">
                                                    Tester
                                                </option>

                                                {isAdmin && (
                                                    <option value="PROJECT_MANAGER">
                                                        Project Manager
                                                    </option>
                                                )}
                                            </select>
                                        </div>

                                        <button
                                            type="submit"
                                            className="dt-members-submit"
                                            disabled={saving}
                                        >
                                            {saving
                                                ? 'Saving...'
                                                : 'Add Member'}
                                        </button>
                                    </div>
                                </form>
                            ) : (
                                !archived && (
                                    <p className="dt-members-info">
                                        Members are read-only. Only an
                                        administrator or an assigned project
                                        manager can add or remove members.
                                    </p>
                                )
                            )}
                        </>
                    )}
                </div>
            )}
        </section>
    )
}
