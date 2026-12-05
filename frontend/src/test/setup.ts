
import '@testing-library/jest-dom/vitest'

import { cleanup } from '@testing-library/react'

import { afterEach, vi } from 'vitest'

// Remove rendered React components after each test.
// Restore any spied-on browser functions.

afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
})
