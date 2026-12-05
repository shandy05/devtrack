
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

import type {
    ProjectRelease,
    ReleaseReadiness,
} from '../../types/release'

import ReleasesPage from './ReleasesPage'
import ReleaseEditPage from './ReleaseEditPage'
import ReleaseLifecyclePage from './ReleaseLifecyclePage'
import ReleaseDefectsPage from './ReleaseDefectsPage'

// ==========================================
// MOCK BACKEND API
// ==========================================

const apiMocks = vi.hoisted(() => ({
    listReleases: vi.fn(),
    getRelease: vi.fn(),
    updateRelease: vi.fn(),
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

        constructor(status: number, message: string) {
            super(message)
            this.status = status
        }
    },
}))

// ==========================================
// MOCK AUTHENTICATED PROJECT MANAGER
// ==========================================

vi.mock('../auth/AuthContext', () => ({
    useAuth: () => ({
        token: 'frontend-unit-test-token',
        initializing: false,

        user: {
            id: 2,
            fullName: 'DevTrack Project Manager',
            email: 'project.manager@example.com',
            role: 'PROJECT_MANAGER',
        },
    }),
}))

// ==========================================
// TEST FIXTURES
// ==========================================

const release = {
    id: 45,
    projectId: 1,

    name: 'Frontend Defect Testing',
    versionLabel: 'frontend-142-test-01',
    description: 'Test release',

    status: 'DRAFT',
    plannedReleaseAt: null,
    releasedAt: null,

    createdByName: 'DevTrack Project Manager',
    updatedAt: '2026-12-04T00:00:00Z',

    version: 0,
} as unknown as ProjectRelease

const readiness = {
    totalLinkedDefects: 0,
    readyDefects: 0,
    blockingDefects: 0,
    qualityGatePassed: true,
    eligibleForFinalization: false,
} as unknown as ReleaseReadiness

const emptyAssociations = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    last: true,
}

const linkedAssociations = {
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
// ROUTE RENDERING HELPER
// ==========================================

function renderPage(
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

// ==========================================
// DEFAULT API RESPONSES
// ==========================================

beforeEach(() => {
    vi.resetAllMocks()

    apiMocks.getRelease.mockResolvedValue(release)

    apiMocks.getReadiness.mockResolvedValue(
        readiness,
    )

    apiMocks.listReleases.mockResolvedValue({
        content: [release],
        totalElements: 1,
        totalPages: 1,
        last: true,
    })

    apiMocks.listLinkedDefects.mockResolvedValue(
        emptyAssociations,
    )

    apiMocks.linkDefect.mockResolvedValue({})
    apiMocks.unlinkDefect.mockResolvedValue(undefined)
})

// ==========================================
// TEST GROUP 1 — RELEASE LISTING
// ==========================================

describe('Release listing', () => {
    it('displays releases returned by the API', async () => {
        renderPage(
            '/projects/1/releases',
            '/projects/:projectId/releases',
            <ReleasesPage />,
        )

        expect(
            await screen.findByText(
                'Frontend Defect Testing',
            ),
        ).toBeInTheDocument()

        expect(
            screen.getByText('DRAFT'),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('link', {
                name: /Create Release/i,
            }),
        ).toBeInTheDocument()

        expect(
            screen.getByRole('link', {
                name: 'Edit',
            }),
        ).toHaveAttribute(
            'href',
            '/projects/1/releases/45/edit',
        )

        expect(
            apiMocks.listReleases,
        ).toHaveBeenCalledWith(1, 0, 2)
    })

    it('loads the next page when Next is clicked', async () => {
        const secondRelease = {
            ...release,
            id: 46,
            name: 'Second Test Release',
        }

        apiMocks.listReleases.mockImplementation(
            (_projectId: number, page: number) => {
                if (page === 0) {
                    return Promise.resolve({
                        content: [release],
                        totalElements: 2,
                        totalPages: 2,
                        last: false,
                    })
                }

                return Promise.resolve({
                    content: [secondRelease],
                    totalElements: 2,
                    totalPages: 2,
                    last: true,
                })
            },
        )

        renderPage(
            '/projects/1/releases',
            '/projects/:projectId/releases',
            <ReleasesPage />,
        )

        await screen.findByText(
            'Frontend Defect Testing',
        )

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Next',
            }),
        )

        expect(
            await screen.findByText(
                'Second Test Release',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.listReleases,
        ).toHaveBeenCalledWith(1, 1, 2)
    })
})

// ==========================================
// TEST GROUP 2 — RELEASE METADATA EDITING
// ==========================================

describe('Release metadata editing', () => {
    it('restores saved values when Reload Latest is clicked', async () => {
        const latest = {
            ...release,
            name: 'Latest Saved Release',
            version: 2,
        }

        apiMocks.getRelease
            .mockResolvedValueOnce(release)
            .mockResolvedValueOnce(latest)

        renderPage(
            '/projects/1/releases/45/edit',
            '/projects/:projectId/releases/:releaseId/edit',
            <ReleaseEditPage />,
        )

        const nameField =
            await screen.findByDisplayValue(
                'Frontend Defect Testing',
            )

        fireEvent.change(nameField, {
            target: {
                value: 'Unsaved Local Change',
            },
        })

        expect(
            screen.getByDisplayValue(
                'Unsaved Local Change',
            ),
        ).toBeInTheDocument()

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Reload Latest',
            }),
        )

        expect(
            await screen.findByDisplayValue(
                'Latest Saved Release',
            ),
        ).toBeInTheDocument()

        expect(
            screen.getByText(
                /Latest release data loaded successfully/i,
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.getRelease,
        ).toHaveBeenCalledTimes(2)
    })

    it('saves using the current database version', async () => {
        apiMocks.updateRelease.mockResolvedValue({
            ...release,
            name: 'Updated Through React',
            version: 1,
        })

        renderPage(
            '/projects/1/releases/45/edit',
            '/projects/:projectId/releases/:releaseId/edit',
            <ReleaseEditPage />,
        )

        const nameField =
            await screen.findByDisplayValue(
                'Frontend Defect Testing',
            )

        fireEvent.change(nameField, {
            target: {
                value: 'Updated Through React',
            },
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Save Changes',
            }),
        )

        await waitFor(() => {
            expect(
                apiMocks.updateRelease,
            ).toHaveBeenCalledWith(
                1,
                45,
                expect.objectContaining({
                    name: 'Updated Through React',
                    expectedVersion: 0,
                }),
            )
        })

        expect(
            await screen.findByText(
                /Release metadata saved successfully/i,
            ),
        ).toBeInTheDocument()
    })
})

// ==========================================
// TEST GROUP 3 — RELEASE LIFECYCLE
// ==========================================

describe('Release lifecycle', () => {
    it('requires a date when planning a release', async () => {
        renderPage(
            '/projects/1/releases/45/manage',
            '/projects/:projectId/releases/:releaseId/manage',
            <ReleaseLifecyclePage />,
        )

        const submitButton =
            await screen.findByRole('button', {
                name: 'Update Release Status',
            })

        const form = submitButton.closest('form')

        expect(form).not.toBeNull()

        fireEvent.submit(form!)

        expect(
            await screen.findByText(
                'A planned release date is required.',
            ),
        ).toBeInTheDocument()

        expect(
            apiMocks.changeReleaseStatus,
        ).not.toHaveBeenCalled()
    })

    it('does not cancel a release without confirmation', async () => {
        const confirmSpy = vi
            .spyOn(window, 'confirm')
            .mockReturnValue(false)

        renderPage(
            '/projects/1/releases/45/manage',
            '/projects/:projectId/releases/:releaseId/manage',
            <ReleaseLifecyclePage />,
        )

        const statusInput =
            await screen.findByLabelText('New status')

        fireEvent.change(statusInput, {
            target: {
                value: 'CANCELLED',
            },
        })

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Update Release Status',
            }),
        )

        expect(confirmSpy).toHaveBeenCalled()

        expect(
            apiMocks.changeReleaseStatus,
        ).not.toHaveBeenCalled()
    })
})

// ==========================================
// TEST GROUP 4 — LINKED DEFECTS
// ==========================================

describe('Release defect associations', () => {
    it('links a defect to the release', async () => {
        apiMocks.listLinkedDefects
            .mockResolvedValueOnce(emptyAssociations)
            .mockResolvedValue(linkedAssociations)

        renderPage(
            '/projects/1/releases/45/defects',
            '/projects/:projectId/releases/:releaseId/defects',
            <ReleaseDefectsPage />,
        )

        await screen.findByText(
            'No defects are linked on this page.',
        )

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

        await waitFor(() => {
            expect(
                apiMocks.linkDefect,
            ).toHaveBeenCalledWith(
                1,
                45,
                { defectId: 312 },
            )
        })

        expect(
            await screen.findByText(
                'Defect #312 linked successfully.',
            ),
        ).toBeInTheDocument()
    })

    it('unlinks a defect after confirmation', async () => {
        apiMocks.listLinkedDefects.mockResolvedValue(
            linkedAssociations,
        )

        const confirmSpy = vi
            .spyOn(window, 'confirm')
            .mockReturnValue(true)

        renderPage(
            '/projects/1/releases/45/defects',
            '/projects/:projectId/releases/:releaseId/defects',
            <ReleaseDefectsPage />,
        )

        const unlinkButton =
            await screen.findByRole('button', {
                name: 'Unlink',
            })

        fireEvent.click(unlinkButton)

        expect(confirmSpy).toHaveBeenCalled()

        await waitFor(() => {
            expect(
                apiMocks.unlinkDefect,
            ).toHaveBeenCalledWith(
                1,
                45,
                312,
            )
        })
    })
})
