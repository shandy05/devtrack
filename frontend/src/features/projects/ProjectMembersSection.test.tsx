
import {
    beforeEach,
    describe,
    expect,
    it,
    vi,
} from 'vitest'

import {
    fireEvent,
    render,
    screen,
    waitFor,
} from '@testing-library/react'

import ProjectMembersSection from './ProjectMembersSection'

import {
    addProjectMember,
    getProjectMembers,
    removeProjectMember,
} from '../../services/projectMemberService'

import type {
    ProjectMemberResponse,
    ProjectResponse,
} from '../../types/project'

vi.mock('../../services/projectMemberService', () => ({
    getProjectMembers: vi.fn(),
    addProjectMember: vi.fn(),
    removeProjectMember: vi.fn(),
}))

const project: ProjectResponse = {
    id: 2144,
    projectKey: 'DT-2144',
    name: 'DevTrack',
    description: 'Test project',
    status: 'ACTIVE',
    createdById: 2,
    createdByName: 'Project Manager',
    startDate: null,
    targetEndDate: null,
    createdAt: '2026-12-01T10:00:00',
    updatedAt: '2026-12-01T10:00:00',
}

const manager: ProjectMemberResponse = {
    membershipId: 10,
    projectId: 2144,
    projectKey: 'DT-2144',
    userId: 2,
    fullName: 'Project Manager',
    email: 'project.manager@example.com',
    memberRole: 'PROJECT_MANAGER',
    active: true,
    joinedAt: '2026-12-01T10:00:00',
}

const developer: ProjectMemberResponse = {
    membershipId: 11,
    projectId: 2144,
    projectKey: 'DT-2144',
    userId: 3,
    fullName: 'Test Developer',
    email: 'developer@example.com',
    memberRole: 'DEVELOPER',
    active: true,
    joinedAt: '2026-12-02T10:00:00',
}

beforeEach(() => {
    vi.clearAllMocks()

    vi.mocked(getProjectMembers)
        .mockResolvedValue([manager, developer])

    vi.mocked(addProjectMember)
        .mockResolvedValue(developer)

    vi.mocked(removeProjectMember)
        .mockResolvedValue(undefined)
})

describe('ProjectMembersSection', () => {

    it('loads members only when expanded', async () => {
        render(
            <ProjectMembersSection
                project={project}
                token="test-token"
                currentUserId={3}
                platformRole="DEVELOPER"
            />,
        )

        expect(getProjectMembers).not.toHaveBeenCalled()

        fireEvent.click(
            screen.getByRole('button', {
                name: 'View Members',
            }),
        )

        expect(
            await screen.findByText('Test Developer'),
        ).toBeTruthy()

        expect(
            screen.queryByRole('button', {
                name: 'Add Member',
            }),
        ).toBeNull()
    })

    it('allows an assigned manager to add a developer', async () => {
        render(
            <ProjectMembersSection
                project={project}
                token="test-token"
                currentUserId={2}
                platformRole="PROJECT_MANAGER"
            />,
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'View Members',
            }),
        )

        await screen.findByText('Test Developer')

        fireEvent.change(
            screen.getByLabelText('User ID'),
            {
                target: {
                    value: '5',
                },
            },
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Add Member',
            }),
        )

        await waitFor(() => {
            expect(addProjectMember).toHaveBeenCalledWith(
                'test-token',
                2144,
                {
                    userId: 5,
                    memberRole: 'DEVELOPER',
                },
            )
        })
    })

    it('requires confirmation and protects the creator', async () => {
        render(
            <ProjectMembersSection
                project={project}
                token="test-token"
                currentUserId={7}
                platformRole="ADMIN"
            />,
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'View Members',
            }),
        )

        await screen.findByText('Test Developer')

        expect(
            screen.getByText('Protected'),
        ).toBeTruthy()

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Remove',
            }),
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Confirm',
            }),
        )

        await waitFor(() => {
            expect(removeProjectMember).toHaveBeenCalledWith(
                'test-token',
                2144,
                11,
            )
        })
    })
})
