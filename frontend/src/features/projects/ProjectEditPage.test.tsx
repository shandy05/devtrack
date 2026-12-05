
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

import {
    MemoryRouter,
    Route,
    Routes,
} from 'react-router'

import ProjectEditPage from './ProjectEditPage'

import {
    ProjectApiError,
} from '../../services/projectService'

// ==========================================
// AUTH MOCK
// ==========================================

const authMock = vi.hoisted(() => ({
    id: 2,
    role: 'PROJECT_MANAGER',
    token: 'project-edit-test-token',
}))

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: authMock.token,

        user: {
            id: authMock.id,
            fullName: 'DevTrack Project Manager',
            email: 'project.manager@example.com',
            role: authMock.role,
        },
    }),
}))

// ==========================================
// PROJECT API MOCK
// ==========================================

const apiMocks = vi.hoisted(() => ({
    getProject: vi.fn(),
    updateProject: vi.fn(),
}))

vi.mock('../../services/projectService', () => ({
    getProject: apiMocks.getProject,
    updateProject: apiMocks.updateProject,

    ProjectApiError: class ProjectApiError
        extends Error {
        readonly status: number

        constructor(
            status: number,
            message: string,
        ) {
            super(message)
            this.name = 'ProjectApiError'
            this.status = status
        }
    },
}))

// ==========================================
// TEST FIXTURE
// ==========================================

const project = {
    id: 7,
    projectKey: 'UI149A',
    name: 'Frontend Integration Project',
    description: 'Testing React project creation',
    status: 'PLANNING',

    createdById: 2,
    createdByName: 'DevTrack Project Manager',

    startDate: '2027-01-01',
    targetEndDate: '2027-06-30',

    createdAt: '2026-12-05T10:00:00Z',
    updatedAt: '2026-12-05T10:00:00Z',
}

// ==========================================
// RENDER HELPER
// ==========================================

function renderEditPage(
    path = '/projects/7/edit',
) {
    return render(
        <MemoryRouter initialEntries={[path]}>
            <Routes>
                <Route
                    path="/projects/:projectId/edit"
                    element={<ProjectEditPage />}
                />

                <Route
                    path="/projects/:projectId"
                    element={
                        <div>Project details opened</div>
                    }
                />
            </Routes>
        </MemoryRouter>,
    )
}

// ==========================================
// FORM HELPER
// ==========================================

async function loadForm() {
    renderEditPage()

    await screen.findByDisplayValue(
        'Frontend Integration Project',
    )
}

function saveChanges() {
    fireEvent.click(
        screen.getByRole('button', {
            name: 'Save Changes',
        }),
    )
}

// ==========================================
// DEFAULT MOCKS
// ==========================================

beforeEach(() => {
    vi.resetAllMocks()

    authMock.id = 2
    authMock.role = 'PROJECT_MANAGER'
    authMock.token = 'project-edit-test-token'

    apiMocks.getProject.mockResolvedValue(
        project,
    )

    apiMocks.updateProject.mockResolvedValue({
        ...project,
        name: 'Updated Project',
        description: 'Updated description',
    })
})

// ==========================================
// TESTS
// ==========================================

describe('Project Editing', () => {

    // ========================================
    // TEST 1 — PREPOPULATED FORM
    // ========================================

    it('loads existing project metadata into the form', async () => {
        await loadForm()

        expect(
            screen.getByLabelText(
                'Project name *',
            ),
        ).toHaveValue(
            'Frontend Integration Project',
        )

        expect(
            screen.getByLabelText(
                'Description',
            ),
        ).toHaveValue(
            'Testing React project creation',
        )

        expect(
            screen.getByLabelText(
                'Start date',
            ),
        ).toHaveValue('2027-01-01')

        expect(
            screen.getByLabelText(
                'Target end date',
            ),
        ).toHaveValue('2027-06-30')

        expect(
            screen.getAllByText('UI149A'),
        ).toHaveLength(2)

        expect(
            apiMocks.getProject,
        ).toHaveBeenCalledWith(
            'project-edit-test-token',
            7,
            expect.anything(),
        )
    })

    // ========================================
    // TEST 2 — SUCCESSFUL UPDATE
    // ========================================

    it('updates metadata and returns to project details', async () => {
        await loadForm()

        fireEvent.change(
            screen.getByLabelText(
                'Project name *',
            ),
            {
                target: {
                    value: ' Updated Project ',
                },
            },
        )

        fireEvent.change(
            screen.getByLabelText(
                'Description',
            ),
            {
                target: {
                    value: ' Updated description ',
                },
            },
        )

        saveChanges()

        await waitFor(() => {
            expect(
                apiMocks.updateProject,
            ).toHaveBeenCalledWith(
                'project-edit-test-token',
                7,
                {
                    name: 'Updated Project',
                    description: 'Updated description',
                    startDate: '2027-01-01',
                    targetEndDate: '2027-06-30',
                },
            )
        })

        expect(
            await screen.findByText(
                'Project details opened',
            ),
        ).toBeInTheDocument()
    })

    // ========================================
    // TEST 3 — INVALID NAME
    // ========================================

    it('rejects a project name shorter than three characters', async () => {
        await loadForm()

        fireEvent.change(
            screen.getByLabelText(
                'Project name *',
            ),
            {
                target: {
                    value: 'AB',
                },
            },
        )

        saveChanges()

        expect(
            screen.getByRole('alert'),
        ).toHaveTextContent(
            /Project name must contain 3–150/i,
        )

        expect(
            apiMocks.updateProject,
        ).not.toHaveBeenCalled()
    })

    // ========================================
    // TEST 4 — INVALID DATE RANGE
    // ========================================

    it('rejects an end date earlier than the start date', async () => {
        await loadForm()

        fireEvent.change(
            screen.getByLabelText(
                'Start date',
            ),
            {
                target: {
                    value: '2027-08-01',
                },
            },
        )

        fireEvent.change(
            screen.getByLabelText(
                'Target end date',
            ),
            {
                target: {
                    value: '2027-02-01',
                },
            },
        )

        saveChanges()

        expect(
            screen.getByRole('alert'),
        ).toHaveTextContent(
            /Target end date cannot be earlier/i,
        )

        expect(
            apiMocks.updateProject,
        ).not.toHaveBeenCalled()
    })

    // ========================================
    // TEST 5 — DEVELOPER RESTRICTION
    // ========================================

    it('blocks developers from editing project metadata', async () => {
        authMock.role = 'DEVELOPER'

        renderEditPage()

        expect(
            await screen.findByRole('heading', {
                name: 'Access Restricted',
            }),
        ).toBeInTheDocument()

        expect(
            screen.queryByRole('button', {
                name: 'Save Changes',
            }),
        ).not.toBeInTheDocument()

        expect(
            apiMocks.updateProject,
        ).not.toHaveBeenCalled()
    })

    // ========================================
    // TEST 6 — NONCREATOR MANAGER
    // ========================================

    it('blocks project managers who did not create the project', async () => {
        apiMocks.getProject.mockResolvedValue({
            ...project,
            createdById: 99,
        })

        renderEditPage()

        expect(
            await screen.findByRole('heading', {
                name: 'Access Restricted',
            }),
        ).toBeInTheDocument()

        expect(
            apiMocks.updateProject,
        ).not.toHaveBeenCalled()
    })

    // ========================================
    // TEST 7 — ADMIN AUTHORIZATION
    // ========================================

    it('allows administrators to edit another users project', async () => {
        authMock.role = 'ADMIN'

        apiMocks.getProject.mockResolvedValue({
            ...project,
            createdById: 99,
        })

        renderEditPage()

        expect(
            await screen.findByRole('button', {
                name: 'Save Changes',
            }),
        ).toBeInTheDocument()

        expect(
            screen.getByLabelText(
                'Project name *',
            ),
        ).toHaveValue(
            'Frontend Integration Project',
        )
    })

    // ========================================
    // TEST 8 — FORBIDDEN RESPONSE
    // ========================================

    it('shows an error when backend editing permission is revoked', async () => {
        apiMocks.updateProject.mockRejectedValue(
            new ProjectApiError(
                403,
                'Forbidden',
            ),
        )

        await loadForm()

        saveChanges()

        expect(
            await screen.findByRole('alert'),
        ).toHaveTextContent(
            /no longer have permission/i,
        )

        expect(
            screen.getByRole('button', {
                name: 'Save Changes',
            }),
        ).toBeEnabled()
    })

    // ========================================
    // TEST 9 — LOAD ERROR AND RETRY
    // ========================================

    it('retries when the initial project request fails', async () => {
        apiMocks.getProject
            .mockRejectedValueOnce(
                new Error('Project API unavailable'),
            )
            .mockResolvedValue(project)

        renderEditPage()

        expect(
            await screen.findByRole('alert'),
        ).toHaveTextContent(
            'Project API unavailable',
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Try Again',
            }),
        )

        expect(
            await screen.findByDisplayValue(
                'Frontend Integration Project',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.getProject,
        ).toHaveBeenCalledTimes(2)
    })

    // ========================================
    // TEST 10 — RELOAD LATEST
    // ========================================

    it('reloads the latest metadata from the server', async () => {
        apiMocks.getProject
            .mockResolvedValueOnce(project)
            .mockResolvedValue({
                ...project,
                name: 'Latest Project Name',
            })

        await loadForm()

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Reload Latest',
            }),
        )

        expect(
            await screen.findByDisplayValue(
                'Latest Project Name',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.getProject,
        ).toHaveBeenCalledTimes(2)
    })
})
