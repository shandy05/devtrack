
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

import ReleaseDetailsPage from './ReleaseDetailsPage'

// ==========================================
// MOCK AUTHENTICATION
// ==========================================

const authMock = vi.hoisted(() => ({
    role: 'PROJECT_MANAGER',
}))

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: 'overview-test-token',
        user: {
            id: 2,
            fullName: 'DevTrack Project Manager',
            email: 'project.manager@example.com',
            role: authMock.role,
        },
    }),
}))

// ==========================================
// MOCK RELEASE API
// ==========================================

const apiMocks = vi.hoisted(() => ({
    getRelease: vi.fn(),
    getReadiness: vi.fn(),
    getBlockingDefects: vi.fn(),
}))

vi.mock('../../services/releaseService', () => ({
    createReleaseApi: () => apiMocks,
}))

// ==========================================
// TEST DATA
// ==========================================

const release = {
    id: 45,
    projectId: 1,
    name: 'Frontend Defect Testing',
    versionLabel: 'frontend-147-test',
    description: 'Release overview test',
    status: 'DRAFT',
    plannedReleaseAt: null,
    releasedAt: null,
    createdByName: 'DevTrack Project Manager',
    updatedAt: '2026-12-04T00:00:00Z',
    version: 3,
}

const readiness = {
    totalLinkedDefects: 1,
    readyDefects: 0,
    blockingDefects: 1,
    qualityGatePassed: false,
    eligibleForFinalization: false,
}

const firstBlocker = {
    defectId: 312,
    title: 'First Blocking Defect',
    status: 'IN_PROGRESS',
    priority: 'MEDIUM',
    assignedToName: 'DevTrack Developer',
    linkedAt: '2026-12-04T00:00:00Z',
}

const secondBlocker = {
    defectId: 313,
    title: 'Second Blocking Defect',
    status: 'OPEN',
    priority: 'HIGH',
    assignedToName: null,
    linkedAt: '2026-12-04T00:00:00Z',
}

const emptyBlockersPage = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    last: true,
}

// ==========================================
// RENDER PAGE WITH REACT ROUTER
// ==========================================

function renderOverview() {
    return render(
        <MemoryRouter
            initialEntries={[
                '/projects/1/releases/45',
            ]}
        >
            <Routes>
                <Route
                    path="/projects/:projectId/releases/:releaseId"
                    element={<ReleaseDetailsPage />}
                />
            </Routes>
        </MemoryRouter>,
    )
}

// ==========================================
// FIX: SELECT THE WORKSPACE CARD DIRECTLY
// ==========================================
//
// The release overview contains:
//
// 1. A workspace card named Linked Defects
// 2. A separate link named All linked defects
//
// Instead of depending on the combined
// accessible name of the workspace card,
// locate its visible heading and parent link.
//
// ==========================================

function getLinkedDefectsCard(): HTMLAnchorElement {
    const heading = screen.getByText(
        'Linked Defects',
        { exact: true },
    )

    const link = heading.closest('a')

    if (!(link instanceof HTMLAnchorElement)) {
        throw new Error(
            'The Linked Defects heading is not inside a link.',
        )
    }

    return link
}

// ==========================================
// DEFAULT MOCK RESPONSES
// ==========================================

beforeEach(() => {
    vi.resetAllMocks()

    authMock.role = 'PROJECT_MANAGER'

    apiMocks.getRelease.mockResolvedValue(
        release,
    )

    apiMocks.getReadiness.mockResolvedValue(
        readiness,
    )

    apiMocks.getBlockingDefects.mockResolvedValue(
        emptyBlockersPage,
    )
})

// ==========================================
// RELEASE OVERVIEW TESTS
// ==========================================

describe('Release Details Overview', () => {

    // ========================================
    // TEST 1: MANAGER NAVIGATION
    // ========================================

    it('shows manager navigation and release metadata', async () => {
        renderOverview()

        expect(
            await screen.findByRole('heading', {
                name: 'Frontend Defect Testing',
            }),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('link', {
                name: /Edit Metadata/i,
            }),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/edit',
        )

        expect(
            screen.getByRole('link', {
                name: /Manage Lifecycle/i,
            }),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/manage',
        )

        // FIXED LINK ASSERTION

        expect(
            getLinkedDefectsCard(),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/defects',
        )

        // The blockers section has a separate link.

        expect(
            screen.getByRole('link', {
                name: 'All linked defects',
            }),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/defects',
        )

        expect(
            screen.getByText(
                'Release overview test',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.getRelease,
        ).toHaveBeenCalledWith(1, 45)

        expect(
            apiMocks.getReadiness,
        ).toHaveBeenCalledWith(1, 45)
    })

    // ========================================
    // TEST 2: DEVELOPER PERMISSIONS
    // ========================================

    it('hides management actions from developers', async () => {
        authMock.role = 'DEVELOPER'

        renderOverview()

        await screen.findByRole('heading', {
            name: 'Frontend Defect Testing',
        })

        expect(
            screen.queryByRole('link', {
                name: /Edit Metadata/i,
            }),
        ).not.toBeInTheDocument()

        expect(
            screen.queryByRole('link', {
                name: /Manage Lifecycle/i,
            }),
        ).not.toBeInTheDocument()

        // FIXED LINK ASSERTION

        expect(
            getLinkedDefectsCard(),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/defects',
        )

        expect(
            screen.getByText(
                /read-only access to release management/i,
            ),
        ).toBeInTheDocument()
    })

    // ========================================
    // TEST 3: READINESS API FAILURE
    // ========================================

    it('preserves release details if readiness fails', async () => {
        apiMocks.getReadiness.mockRejectedValue(
            new Error(
                'Quality gate service unavailable',
            ),
        )

        renderOverview()

        expect(
            await screen.findByRole('heading', {
                name: 'Frontend Defect Testing',
            }),
        ).toBeInTheDocument()

        expect(
            await screen.findByText(
                /Quality gate service unavailable/i,
            ),
        ).toBeInTheDocument()

        // FIXED LINK ASSERTION

        expect(
            getLinkedDefectsCard(),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/defects',
        )

        expect(
            screen.getByText(
                'Release overview test',
            ),
        ).toBeInTheDocument()
    })

    // ========================================
    // TEST 4: BLOCKER PAGINATION
    // ========================================

    it('loads the next blocking-defects page', async () => {
        apiMocks.getBlockingDefects.mockImplementation(
            (
                _projectId: number,
                _releaseId: number,
                page: number,
            ) => {
                if (page === 0) {
                    return Promise.resolve({
                        content: [firstBlocker],
                        totalElements: 2,
                        totalPages: 2,
                        last: false,
                    })
                }

                return Promise.resolve({
                    content: [secondBlocker],
                    totalElements: 2,
                    totalPages: 2,
                    last: true,
                })
            },
        )

        renderOverview()

        expect(
            await screen.findByText(
                'First Blocking Defect',
            ),
        ).toBeInTheDocument()

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Next',
            }),
        )

        expect(
            await screen.findByText(
                'Second Blocking Defect',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.getBlockingDefects,
        ).toHaveBeenCalledWith(
            1,
            45,
            1,
            5,
        )
    })

    // ========================================
    // TEST 5: REFRESH ALL
    // ========================================

    it('refreshes release, readiness, and blocker data', async () => {
        renderOverview()

        await screen.findByRole('heading', {
            name: 'Frontend Defect Testing',
        })

        // Ensure the initial requests have
        // completed before clicking Refresh All.

        await waitFor(() => {
            expect(
                apiMocks.getBlockingDefects,
            ).toHaveBeenCalledTimes(1)

            expect(
                screen.getByRole('button', {
                    name: 'Refresh All',
                }),
            ).toBeEnabled()
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Refresh All',
            }),
        )

        await waitFor(() => {
            expect(
                apiMocks.getRelease,
            ).toHaveBeenCalledTimes(2)

            expect(
                apiMocks.getReadiness,
            ).toHaveBeenCalledTimes(2)

            expect(
                apiMocks.getBlockingDefects,
            ).toHaveBeenCalledTimes(2)
        })
    })
})
