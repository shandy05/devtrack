
import type { ReactElement } from 'react'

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

import {
    ReleaseApiError,
} from '../../services/releaseService'

import type {
    ProjectRelease,
    ReleaseReadiness,
} from '../../types/release'

import ReleasesPage from './ReleasesPage'
import ReleaseEditPage from './ReleaseEditPage'
import ReleaseLifecyclePage from './ReleaseLifecyclePage'
import ReleaseDefectsPage from './ReleaseDefectsPage'

// ==========================================
// AUTHENTICATION MOCK
// ==========================================

const authMock = vi.hoisted(() => ({
    role: 'PROJECT_MANAGER',
}))

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: 'devtrack-test-token',
        initializing: false,
        user: {
            id: 2,
            fullName: 'DevTrack Test User',
            email: 'project.manager@example.com',
            role: authMock.role,
        },
    }),
}))

// ==========================================
// API MOCKS
// ==========================================

const apiMocks = vi.hoisted(() => ({
    listReleases: vi.fn(),
    getRelease: vi.fn(),
    updateRelease: vi.fn(),
    createRelease: vi.fn(),
    getReadiness: vi.fn(),
    changeReleaseStatus: vi.fn(),
    listLinkedDefects: vi.fn(),
    linkDefect: vi.fn(),
    unlinkDefect: vi.fn(),
}))

vi.mock('../../services/releaseService', () => ({
    createReleaseApi: () => apiMocks,

    ReleaseApiError: class ReleaseApiError
        extends Error {
        status: number

        constructor(
            status: number,
            message: string,
        ) {
            super(message)
            this.status = status
        }
    },
}))

// ==========================================
// TEST RELEASE FIXTURES
// ==========================================

const draftRelease = {
    id: 45,
    projectId: 1,

    name: 'Frontend Defect Testing',
    versionLabel: 'frontend-142-test-01',
    description: 'Automated testing fixture',

    status: 'DRAFT',
    plannedReleaseAt: null,
    releasedAt: null,

    createdByName: 'DevTrack Project Manager',
    updatedAt: '2026-12-04T00:00:00Z',

    version: 2,
} as unknown as ProjectRelease

const readySummary = {
    totalLinkedDefects: 0,
    readyDefects: 0,
    blockingDefects: 0,
    qualityGatePassed: true,
    eligibleForFinalization: false,
} as unknown as ReleaseReadiness

const blockedSummary = {
    totalLinkedDefects: 1,
    readyDefects: 0,
    blockingDefects: 1,
    qualityGatePassed: false,
    eligibleForFinalization: false,
} as unknown as ReleaseReadiness

const emptyPage = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    last: true,
}

const linkedPage = {
    content: [
        {
            defectId: 312,
            linkedById: 2,
            linkedByName: 'DevTrack Project Manager',
            linkedAt: '2026-12-04T00:00:00Z',
        },
    ],
    totalElements: 1,
    totalPages: 1,
    last: true,
}

// ==========================================
// ROUTE RENDER HELPER
// ==========================================

function renderRoute(
    url: string,
    route: string,
    element: ReactElement,
) {
    return render(
        <MemoryRouter initialEntries={[url]}>
            <Routes>
                <Route
                    path={route}
                    element={element}
                />
            </Routes>
        </MemoryRouter>,
    )
}

function renderReleaseList() {
    return renderRoute(
        '/projects/1/releases',
        '/projects/:projectId/releases',
        <ReleasesPage />,
    )
}

function renderEditPage() {
    return renderRoute(
        '/projects/1/releases/45/edit',
        '/projects/:projectId/releases/:releaseId/edit',
        <ReleaseEditPage />,
    )
}

function renderLifecyclePage() {
    return renderRoute(
        '/projects/1/releases/45/manage',
        '/projects/:projectId/releases/:releaseId/manage',
        <ReleaseLifecyclePage />,
    )
}

function renderDefectsPage() {
    return renderRoute(
        '/projects/1/releases/45/defects',
        '/projects/:projectId/releases/:releaseId/defects',
        <ReleaseDefectsPage />,
    )
}

// ==========================================
// DEFAULT MOCK RESPONSES
// ==========================================

beforeEach(() => {
    vi.resetAllMocks()

    authMock.role = 'PROJECT_MANAGER'

    apiMocks.getRelease.mockResolvedValue(
        draftRelease,
    )

    apiMocks.getReadiness.mockResolvedValue(
        readySummary,
    )

    apiMocks.listReleases.mockResolvedValue({
        content: [draftRelease],
        totalElements: 1,
        totalPages: 1,
        last: true,
    })

    apiMocks.listLinkedDefects.mockResolvedValue(
        emptyPage,
    )

    apiMocks.linkDefect.mockResolvedValue({})
    apiMocks.unlinkDefect.mockResolvedValue(undefined)
})

// ==========================================
// GROUP 1 — ROLE-BASED INTERFACE
// ==========================================

describe('Frontend role restrictions', () => {
    it('hides release management links from developers', async () => {
        authMock.role = 'DEVELOPER'

        renderReleaseList()

        await screen.findByText(
            'Frontend Defect Testing',
        )

        expect(
            screen.queryByRole('link', {
                name: /Create Release/i,
            }),
        ).not.toBeInTheDocument()

        expect(
            screen.queryByRole('link', {
                name: 'Edit',
            }),
        ).not.toBeInTheDocument()

        expect(
            screen.queryByRole('link', {
                name: 'Manage',
            }),
        ).not.toBeInTheDocument()

        expect(
            screen.getByRole('link', {
                name: 'Details',
            }),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('link', {
                name: 'Defects',
            }),
        ).toBeInTheDocument()
    })

    it('prevents developers from editing release metadata', async () => {
        authMock.role = 'DEVELOPER'

        renderEditPage()

        expect(
            await screen.findByText(
                /Only Project Managers and Administrators can edit release metadata/i,
            ),
        ).toBeInTheDocument()

        expect(
            screen.queryByRole('button', {
                name: 'Save Changes',
            }),
        ).not.toBeInTheDocument()

        expect(
            apiMocks.updateRelease,
        ).not.toHaveBeenCalled()
    })

    it('shows defect associations as read-only for developers', async () => {
        authMock.role = 'DEVELOPER'

        apiMocks.listLinkedDefects.mockResolvedValue(
            linkedPage,
        )

        renderDefectsPage()

        expect(
            await screen.findByText('View only'),
        ).toBeInTheDocument()

        expect(
            screen.queryByRole('button', {
                name: 'Link Defect',
            }),
        ).not.toBeInTheDocument()

        expect(
            screen.queryByRole('button', {
                name: 'Unlink',
            }),
        ).not.toBeInTheDocument()

        expect(
            apiMocks.linkDefect,
        ).not.toHaveBeenCalled()
    })
})

// ==========================================
// GROUP 2 — RELEASE API FAILURES
// ==========================================

describe('Release API error handling', () => {
    it('displays a message when release listing fails', async () => {
        apiMocks.listReleases.mockRejectedValue(
            new Error('Release service unavailable'),
        )

        renderReleaseList()

        expect(
            await screen.findByRole('alert'),
        ).toHaveTextContent(
            'Release service unavailable',
        )

        expect(
            screen.queryByText(
                'Frontend Defect Testing',
            ),
        ).not.toBeInTheDocument()
    })

    it('requires reload after a metadata update conflict', async () => {
        apiMocks.updateRelease.mockRejectedValueOnce(
            new ReleaseApiError(
                409,
                'Optimistic locking conflict',
            ),
        )

        renderEditPage()

        const nameField =
            await screen.findByDisplayValue(
                'Frontend Defect Testing',
            )

        fireEvent.change(nameField, {
            target: {
                value: 'Unsaved conflicting change',
            },
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Save Changes',
            }),
        )

        expect(
            await screen.findByRole('button', {
                name: 'Reload Required',
            }),
        ).toBeDisabled()

        expect(
            apiMocks.updateRelease,
        ).toHaveBeenCalledWith(
            1,
            45,
            expect.objectContaining({
                expectedVersion: 2,
                name: 'Unsaved conflicting change',
            }),
        )

        // Reload the actual saved version.
        fireEvent.click(
            screen.getByRole('button', {
                name: 'Reload Latest',
            }),
        )

        expect(
            await screen.findByText(
                /Latest release data loaded successfully/i,
            ),
        ).toBeInTheDocument()

        expect(
            screen.getByDisplayValue(
                'Frontend Defect Testing',
            ),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('button', {
                name: 'Save Changes',
            }),
        ).not.toBeDisabled()

        expect(
            apiMocks.getRelease,
        ).toHaveBeenCalledTimes(2)
    })
})

// ==========================================
// GROUP 3 — DEFECT ASSOCIATION FAILURES
// ==========================================

describe('Release defect API errors', () => {
    it('displays a duplicate-association conflict', async () => {
        apiMocks.listLinkedDefects.mockResolvedValue(
            linkedPage,
        )

        apiMocks.getReadiness.mockResolvedValue(
            blockedSummary,
        )

        apiMocks.linkDefect.mockRejectedValueOnce(
            new ReleaseApiError(
                409,
                'Defect already linked',
            ),
        )

        renderDefectsPage()

        await screen.findByRole('button', {
            name: 'Link Defect',
        })

        fireEvent.change(
            screen.getByLabelText('Defect ID'),
            {
                target: {
                    value: '312',
                },
            },
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Link Defect',
            }),
        )

        expect(
            await screen.findByText(
                /The operation conflicts with the current release state/i,
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.linkDefect,
        ).toHaveBeenCalledWith(
            1,
            45,
            { defectId: 312 },
        )

        expect(
            apiMocks.unlinkDefect,
        ).not.toHaveBeenCalled()
    })

    it('displays a permission error when linking is forbidden', async () => {
        apiMocks.linkDefect.mockRejectedValueOnce(
            new ReleaseApiError(
                403,
                'Forbidden',
            ),
        )

        renderDefectsPage()

        await screen.findByRole('button', {
            name: 'Link Defect',
        })

        fireEvent.change(
            screen.getByLabelText('Defect ID'),
            {
                target: {
                    value: '312',
                },
            },
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Link Defect',
            }),
        )

        expect(
            await screen.findByText(
                /You do not have permission to manage these release defects/i,
            ),
        ).toBeInTheDocument()
    })

    it('does not unlink when the user cancels confirmation', async () => {
        apiMocks.listLinkedDefects.mockResolvedValue(
            linkedPage,
        )

        const confirmSpy = vi
            .spyOn(window, 'confirm')
            .mockReturnValue(false)

        renderDefectsPage()

        const unlinkButton =
            await screen.findByRole('button', {
                name: 'Unlink',
            })

        fireEvent.click(unlinkButton)

        expect(confirmSpy).toHaveBeenCalledTimes(1)

        expect(
            apiMocks.unlinkDefect,
        ).not.toHaveBeenCalled()
    })
})

// ==========================================
// GROUP 4 — LIFECYCLE QUALITY GATE
// ==========================================

describe('Release lifecycle safeguards', () => {
    it('blocks finalization when defects fail readiness', async () => {
        apiMocks.getRelease.mockResolvedValue({
            ...draftRelease,
            status: 'IN_PROGRESS',
        })

        apiMocks.getReadiness.mockResolvedValue(
            blockedSummary,
        )

        renderLifecyclePage()

        const submitButton =
            await screen.findByRole('button', {
                name: 'Update Release Status',
            })

        expect(
            screen.getByLabelText('New status'),
        ).toHaveValue('RELEASED')

        expect(submitButton).toBeDisabled()

        expect(
            apiMocks.changeReleaseStatus,
        ).not.toHaveBeenCalled()
    })

    it('requires reload after a lifecycle conflict', async () => {
        apiMocks.changeReleaseStatus.mockRejectedValueOnce(
            new ReleaseApiError(
                409,
                'Stale release version',
            ),
        )

        const confirmSpy = vi
            .spyOn(window, 'confirm')
            .mockReturnValue(true)

        renderLifecyclePage()

        const statusField =
            await screen.findByLabelText(
                'New status',
            )

        fireEvent.change(statusField, {
            target: {
                value: 'CANCELLED',
            },
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Update Release Status',
            }),
        )

        await waitFor(() => {
            expect(
                apiMocks.changeReleaseStatus,
            ).toHaveBeenCalledWith(
                1,
                45,
                {
                    status: 'CANCELLED',
                    expectedVersion: 2,
                },
            )
        })

        expect(confirmSpy).toHaveBeenCalled()

        expect(
            await screen.findByRole('button', {
                name: 'Reload Required',
            }),
        ).toBeDisabled()

        // Reload clears the stale-data state.
        fireEvent.click(
            screen.getByRole('button', {
                name: 'Reload Latest',
            }),
        )

        expect(
            await screen.findByText(
                /Latest release data loaded/i,
            ),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('button', {
                name: 'Update Release Status',
            }),
        ).not.toBeDisabled()
    })
})
