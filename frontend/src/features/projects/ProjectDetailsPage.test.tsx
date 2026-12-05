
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

import ProjectDetailsPage from './ProjectDetailsPage'

// ==========================================
// AUTH MOCK
// ==========================================

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: 'project-details-test-token',

        user: {
            id: 2,
            fullName: 'DevTrack Project Manager',
            email: 'project.manager@example.com',
            role: 'PROJECT_MANAGER',
        },
    }),
}))

// ==========================================
// PROJECT API MOCK
// ==========================================

const apiMocks = vi.hoisted(() => ({
    getProject: vi.fn(),
}))

vi.mock('../../services/projectService', () => ({
    getProject: apiMocks.getProject,
}))

// ==========================================
// TEST PROJECT DATA
// ==========================================

const project = {
    id: 7,
    projectKey: 'UI149A',
    name: 'Frontend Integration Project',

    description:
        'Testing React project creation',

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

function renderProjectDetails(
    path = '/projects/7',
) {
    return render(
        <MemoryRouter initialEntries={[path]}>
            <Routes>
                <Route
                    path="/projects/:projectId"
                    element={<ProjectDetailsPage />}
                />
            </Routes>
        </MemoryRouter>,
    )
}

// ==========================================
// DEFAULT MOCK
// ==========================================

beforeEach(() => {
    vi.resetAllMocks()

    apiMocks.getProject.mockResolvedValue(
        project,
    )
})

// ==========================================
// PROJECT DETAILS TESTS
// ==========================================

describe('Project Details Page', () => {

    // ========================================
    // TEST 1 — PROJECT INFORMATION
    // ========================================

    it('loads project information from the API', async () => {
        renderProjectDetails()

        expect(
            await screen.findByRole('heading', {
                name: 'Frontend Integration Project',
                level: 1,
            }),
        ).toBeInTheDocument()

        expect(
            screen.getByText(
                'Testing React project creation',
            ),
        ).toBeInTheDocument()

        // FIX:
        // The manager name appears twice:
        // 1. Signed-in account
        // 2. Project creator
        //
        // getByText() fails when multiple
        // elements match. Use getAllByText().

        expect(
            screen.getAllByText(
                'DevTrack Project Manager',
            ),
        ).toHaveLength(2)

        expect(
            apiMocks.getProject,
        ).toHaveBeenCalledWith(
            'project-details-test-token',
            7,
            expect.anything(),
        )
    })

    // ========================================
    // TEST 2 — RELEASE NAVIGATION
    // ========================================

    it('navigates to releases using the real project ID', async () => {
        renderProjectDetails()

        await screen.findByRole('heading', {
            name: 'Frontend Integration Project',
            level: 1,
        })

        expect(
            screen.getByRole('link', {
                name: /Release Management/i,
            }),
        ).toHaveAttribute(
            'href',
            '/projects/7/releases',
        )
    })

    // ========================================
    // TEST 3 — OPTIONAL INFORMATION
    // ========================================

    it('handles missing optional project information', async () => {
        apiMocks.getProject.mockResolvedValue({
            ...project,
            description: null,
            startDate: null,
            targetEndDate: null,
        })

        renderProjectDetails()

        expect(
            await screen.findByText(
                'No description provided.',
            ),
        ).toBeInTheDocument()

        expect(
            screen.getAllByText(
                'Not specified',
            ),
        ).toHaveLength(2)
    })

    // ========================================
    // TEST 4 — API ERROR AND RETRY
    // ========================================

    it('shows an API error and retries successfully', async () => {
        apiMocks.getProject
            .mockRejectedValueOnce(
                new Error('Project service unavailable'),
            )
            .mockResolvedValue(project)

        renderProjectDetails()

        expect(
            await screen.findByRole('alert'),
        ).toHaveTextContent(
            'Project service unavailable',
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Try Again',
            }),
        )

        expect(
            await screen.findByRole('heading', {
                name: 'Frontend Integration Project',
                level: 1,
            }),
        ).toBeInTheDocument()

        expect(
            apiMocks.getProject,
        ).toHaveBeenCalledTimes(2)
    })

    // ========================================
    // TEST 5 — REFRESH PROJECT
    // ========================================

    it('refreshes project information', async () => {
        apiMocks.getProject
            .mockResolvedValueOnce(project)
            .mockResolvedValue({
                ...project,
                name: 'Updated Project Name',
            })

        renderProjectDetails()

        await screen.findByRole('heading', {
            name: 'Frontend Integration Project',
            level: 1,
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Refresh Project',
            }),
        )

        expect(
            await screen.findByRole('heading', {
                name: 'Updated Project Name',
                level: 1,
            }),
        ).toBeInTheDocument()

        await waitFor(() => {
            expect(
                apiMocks.getProject,
            ).toHaveBeenCalledTimes(2)
        })
    })

    // ========================================
    // TEST 6 — INVALID PROJECT ID
    // ========================================

    it('rejects an invalid project ID', () => {
        renderProjectDetails(
            '/projects/invalid',
        )

        expect(
            screen.getByRole('heading', {
                name: 'Invalid project ID',
            }),
        ).toBeInTheDocument()

        expect(
            apiMocks.getProject,
        ).not.toHaveBeenCalled()
    })
})
