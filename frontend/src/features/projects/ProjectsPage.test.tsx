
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

import ProjectsPage from './ProjectsPage'

// ==========================================
// AUTH MOCK
// ==========================================

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: 'test-project-token',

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
    getProjects: vi.fn(),
}))

vi.mock('../../services/projectService', () => ({
    getProjects: apiMocks.getProjects,
}))

// ==========================================
// TEST PROJECTS
// ==========================================

const projects = [
    {
        id: 1,
        projectKey: 'DEV',
        name: 'DevTrack Core',
        description: 'Main defect tracking project',
        status: 'ACTIVE',

        createdById: 2,
        createdByName: 'DevTrack Project Manager',

        startDate: null,
        targetEndDate: null,

        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-01T00:00:00Z',
    },

    {
        id: 2,
        projectKey: 'MOB',
        name: 'Mobile Application',
        description: 'Mobile platform project',
        status: 'ACTIVE',

        createdById: 2,
        createdByName: 'DevTrack Project Manager',

        startDate: null,
        targetEndDate: null,

        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-01T00:00:00Z',
    },
]

// ==========================================
// RENDER HELPER
// ==========================================

function renderProjects() {
    return render(
        <MemoryRouter
            initialEntries={['/projects']}
        >
            <Routes>
                <Route
                    path="/projects"
                    element={<ProjectsPage />}
                />
            </Routes>
        </MemoryRouter>,
    )
}

beforeEach(() => {
    vi.resetAllMocks()

    apiMocks.getProjects.mockResolvedValue(
        projects,
    )
})

// ==========================================
// TESTS
// ==========================================

describe('Projects Page', () => {

    it('loads accessible projects', async () => {
        renderProjects()

        expect(
            await screen.findByText('DevTrack Core'),
        ).toBeInTheDocument()

        expect(
            screen.getByText('Mobile Application'),
        ).toBeInTheDocument()

        expect(
            apiMocks.getProjects,
        ).toHaveBeenCalledTimes(1)
    })

    it('uses real project IDs in release links', async () => {
        renderProjects()

        await screen.findByText('DevTrack Core')

        const links = screen.getAllByRole(
            'link',
            { name: 'Open Releases' },
        )

        expect(links).toHaveLength(2)

        expect(links[0]).toHaveAttribute(
            'href',
            '/projects/1/releases',
        )

        expect(links[1]).toHaveAttribute(
            'href',
            '/projects/2/releases',
        )
    })

    it('filters projects by name or key', async () => {
        renderProjects()

        await screen.findByText('DevTrack Core')

        fireEvent.change(
            screen.getByRole('searchbox', {
                name: 'Search projects',
            }),
            {
                target: {
                    value: 'MOB',
                },
            },
        )

        expect(
            screen.getByText('Mobile Application'),
        ).toBeInTheDocument()

        expect(
            screen.queryByText('DevTrack Core'),
        ).not.toBeInTheDocument()

        expect(
            screen.getByText('1 of 2 projects'),
        ).toBeInTheDocument()
    })

    it('shows an empty state when no projects exist', async () => {
        apiMocks.getProjects.mockResolvedValue([])

        renderProjects()

        expect(
            await screen.findByText(
                'No projects available',
            ),
        ).toBeInTheDocument()

        expect(
            screen.queryByRole('link', {
                name: 'Open Releases',
            }),
        ).not.toBeInTheDocument()
    })

    it('shows API errors without crashing', async () => {
        apiMocks.getProjects.mockRejectedValue(
            new Error('Projects API unavailable'),
        )

        renderProjects()

        expect(
            await screen.findByRole('alert'),
        ).toHaveTextContent(
            'Projects API unavailable',
        )

        expect(
            screen.getByRole('button', {
                name: 'Try Again',
            }),
        ).toBeInTheDocument()
    })

    it('retries a failed project request', async () => {
        apiMocks.getProjects
            .mockRejectedValueOnce(
                new Error('Temporary failure'),
            )
            .mockResolvedValue(projects)

        renderProjects()

        await screen.findByRole('alert')

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Try Again',
            }),
        )

        expect(
            await screen.findByText('DevTrack Core'),
        ).toBeInTheDocument()

        await waitFor(() => {
            expect(
                apiMocks.getProjects,
            ).toHaveBeenCalledTimes(2)
        })
    })
})
