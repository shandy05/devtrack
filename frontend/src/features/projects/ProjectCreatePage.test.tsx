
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

import ProjectCreatePage from './ProjectCreatePage'

// ==========================================
// AUTH MOCK
// ==========================================

const authMock = vi.hoisted(() => ({
  role: 'PROJECT_MANAGER',
  token: 'test-project-token',
}))

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    token: authMock.token,
    user: {
      id: 2,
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
  createProject: vi.fn(),
}))

vi.mock('../../services/projectService', () => ({
  createProject: apiMocks.createProject,

  ProjectApiError: class ProjectApiError
    extends Error {
    readonly status: number

    constructor(status: number, message: string) {
      super(message)
      this.name = 'ProjectApiError'
      this.status = status
    }
  },
}))

// ==========================================
// TEST HELPER
// ==========================================

function renderCreatePage() {
  return render(
    <MemoryRouter
      initialEntries={['/projects/create']}
    >
      <Routes>
        <Route
          path="/projects/create"
          element={<ProjectCreatePage />}
        />

        <Route
          path="/projects"
          element={
            <div>Project directory opened</div>
          }
        />
      </Routes>
    </MemoryRouter>,
  )
}

function fillRequiredFields(
  key = 'WEBAPP',
  projectName = 'Customer Portal',
) {
  fireEvent.change(
    screen.getByLabelText('Project key *'),
    {
      target: { value: key },
    },
  )

  fireEvent.change(
    screen.getByLabelText('Project name *'),
    {
      target: { value: projectName },
    },
  )
}

function submitForm() {
  fireEvent.click(
    screen.getByRole('button', {
      name: 'Create Project',
    }),
  )
}

// ==========================================
// DEFAULT MOCK DATA
// ==========================================

beforeEach(() => {
  vi.resetAllMocks()

  authMock.role = 'PROJECT_MANAGER'
  authMock.token = 'test-project-token'

  apiMocks.createProject.mockResolvedValue({
    id: 12,
    projectKey: 'WEBAPP',
    name: 'Customer Portal',
    description: null,
    status: 'PLANNING',
    createdById: 2,
    createdByName: 'DevTrack Project Manager',
    startDate: null,
    targetEndDate: null,
    createdAt: '2026-12-04T00:00:00Z',
    updatedAt: '2026-12-04T00:00:00Z',
  })
})

// ==========================================
// TESTS
// ==========================================

describe('Project Creation', () => {

  it('renders the project creation form', () => {
    renderCreatePage()

    expect(
      screen.getByRole('heading', {
        name: 'Create New Project',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByLabelText('Project key *'),
    ).toBeInTheDocument()

    expect(
      screen.getByLabelText('Project name *'),
    ).toBeInTheDocument()

    expect(
      screen.getByLabelText('Description'),
    ).toBeInTheDocument()
  })

  it('rejects an invalid project key', () => {
    renderCreatePage()

    fillRequiredFields(
      '1BAD',
      'Customer Portal',
    )

    submitForm()

    expect(
      screen.getByRole('alert'),
    ).toHaveTextContent(
      /Project key must be 2–20/i,
    )

    expect(
      apiMocks.createProject,
    ).not.toHaveBeenCalled()
  })

  it('rejects a target date before the start date', () => {
    renderCreatePage()

    fillRequiredFields()

    fireEvent.change(
      screen.getByLabelText('Start date'),
      {
        target: {
          value: '2027-02-01',
        },
      },
    )

    fireEvent.change(
      screen.getByLabelText('Target end date'),
      {
        target: {
          value: '2027-01-01',
        },
      },
    )

    submitForm()

    expect(
      screen.getByRole('alert'),
    ).toHaveTextContent(
      /Target end date cannot be earlier/i,
    )

    expect(
      apiMocks.createProject,
    ).not.toHaveBeenCalled()
  })

  it('creates a project and navigates to the directory', async () => {
    renderCreatePage()

    fillRequiredFields()

    fireEvent.change(
      screen.getByLabelText('Description'),
      {
        target: {
          value: 'Customer web application',
        },
      },
    )

    submitForm()

    await waitFor(() => {
      expect(
        apiMocks.createProject,
      ).toHaveBeenCalledWith(
        'test-project-token',
        {
          projectKey: 'WEBAPP',
          name: 'Customer Portal',
          description: 'Customer web application',
          startDate: null,
          targetEndDate: null,
        },
      )
    })

    expect(
      await screen.findByText(
        'Project directory opened',
      ),
    ).toBeInTheDocument()
  })

  it('shows a duplicate-key conflict', async () => {
    const { ProjectApiError } =
      await import('../../services/projectService')

    apiMocks.createProject.mockRejectedValueOnce(
      new ProjectApiError(
        409,
        'Duplicate project key',
      ),
    )

    renderCreatePage()

    fillRequiredFields()

    submitForm()

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      /A project with this key already exists/i,
    )
  })

  it('restricts creation for developers', () => {
    authMock.role = 'DEVELOPER'

    renderCreatePage()

    expect(
      screen.getByRole('heading', {
        name: 'Access Restricted',
      }),
    ).toBeInTheDocument()

    expect(
      screen.queryByRole('button', {
        name: 'Create Project',
      }),
    ).not.toBeInTheDocument()

    expect(
      apiMocks.createProject,
    ).not.toHaveBeenCalled()
  })
})
