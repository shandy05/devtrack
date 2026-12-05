
/* eslint-disable react-refresh/only-export-components */

import {
    createContext,
    useContext,
    useEffect,
    useState,
} from 'react'

import type { ReactNode } from 'react'

import DevTrackShell from '../../layouts/DevTrackShell'

export type UserRole =
    | 'ADMIN'
    | 'PROJECT_MANAGER'
    | 'DEVELOPER'
    | 'TESTER'

export interface AuthUser {
    id: number
    fullName: string
    email: string
    role: UserRole
}

interface LoginResponse {
    accessToken: string
}

interface AuthContextValue {
    user: AuthUser | null
    token: string | null
    initializing: boolean

    login: (
        email: string,
        password: string,
    ) => Promise<void>

    logout: () => void
}

const SESSION_KEY = 'devtrack.accessToken'

const AuthContext = createContext<AuthContextValue | null>(
    null,
)

// ==========================================
// API ERROR HANDLING
// ==========================================

function getErrorMessage(
    payload: unknown,
    fallback: string,
): string {
    if (
        typeof payload === 'object' &&
        payload !== null
    ) {
        const data = payload as Record<string, unknown>

        if (
            typeof data.message === 'string' &&
            data.message
        ) {
            return data.message
        }

        if (
            typeof data.detail === 'string' &&
            data.detail
        ) {
            return data.detail
        }
    }

    return fallback
}

// ==========================================
// FETCH AUTHENTICATED USER PROFILE
// ==========================================

async function fetchProfile(
    accessToken: string,
): Promise<AuthUser> {
    const response = await fetch('/api/users/me', {
        headers: {
            Accept: 'application/json',
            Authorization: `Bearer ${accessToken}`,
        },
    })

    if (!response.ok) {
        throw new Error(
            'Your session is invalid or has expired',
        )
    }

    const profile: unknown = await response.json()

    if (
        typeof profile !== 'object' ||
        profile === null
    ) {
        throw new Error('Invalid user profile response')
    }

    const user = profile as Partial<AuthUser>

    const validRoles: UserRole[] = [
        'ADMIN',
        'PROJECT_MANAGER',
        'DEVELOPER',
        'TESTER',
    ]

    if (
        typeof user.id !== 'number' ||
        typeof user.fullName !== 'string' ||
        typeof user.email !== 'string' ||
        !validRoles.includes(user.role as UserRole)
    ) {
        throw new Error('Incomplete user profile response')
    }

    return user as AuthUser
}

// ==========================================
// AUTHENTICATION PROVIDER
// ==========================================

export function AuthProvider({
    children,
}: {
    children: ReactNode
}) {
    const [token, setToken] = useState<string | null>(
        () => sessionStorage.getItem(SESSION_KEY),
    )

    const [user, setUser] = useState<AuthUser | null>(
        null,
    )

    const [initializing, setInitializing] = useState(
        () => Boolean(sessionStorage.getItem(SESSION_KEY)),
    )

    // ========================================
    // RESTORE PREVIOUS SESSION
    // ========================================

    useEffect(() => {
        const savedToken = sessionStorage.getItem(
            SESSION_KEY,
        )

        if (!savedToken) {
            return
        }

        let cancelled = false

        async function restoreSession() {
            try {
                const profile = await fetchProfile(savedToken!)

                if (!cancelled) {
                    setToken(savedToken)
                    setUser(profile)
                }
            } catch {
                if (!cancelled) {
                    sessionStorage.removeItem(SESSION_KEY)

                    setToken(null)
                    setUser(null)
                }
            } finally {
                if (!cancelled) {
                    setInitializing(false)
                }
            }
        }

        void restoreSession()

        return () => {
            cancelled = true
        }
    }, [])

    // ========================================
    // LOGIN
    // ========================================

    async function login(
        email: string,
        password: string,
    ): Promise<void> {
        const response = await fetch('/api/auth/login', {
            method: 'POST',

            headers: {
                'Content-Type': 'application/json',
                Accept: 'application/json',
            },

            body: JSON.stringify({
                email: email.trim(),
                password,
            }),
        })

        const payload: unknown = await response
            .json()
            .catch(() => null)

        if (!response.ok) {
            throw new Error(
                getErrorMessage(
                    payload,
                    'Login failed. Check your email and password.',
                ),
            )
        }

        if (
            typeof payload !== 'object' ||
            payload === null ||
            !(
                'accessToken' in payload &&
                typeof payload.accessToken === 'string'
            )
        ) {
            throw new Error(
                'Backend did not return a valid access token',
            )
        }

        const loginData = payload as LoginResponse

        const profile = await fetchProfile(
            loginData.accessToken,
        )

        sessionStorage.setItem(
            SESSION_KEY,
            loginData.accessToken,
        )

        setToken(loginData.accessToken)
        setUser(profile)
        setInitializing(false)
    }

    // ========================================
    // LOGOUT
    // ========================================

    function logout(): void {
        sessionStorage.removeItem(SESSION_KEY)

        setToken(null)
        setUser(null)
        setInitializing(false)
    }

    // ========================================
    // AUTHENTICATED APPLICATION LAYOUT
    // ========================================

    return (
        <AuthContext.Provider
            value={{
                user,
                token,
                initializing,
                login,
                logout,
            }}
        >
            {user ? (
                <DevTrackShell
                    user={user}
                    onLogout={logout}
                >
                    {children}
                </DevTrackShell>
            ) : (
                children
            )}
        </AuthContext.Provider>
    )
}

// ==========================================
// AUTHENTICATION HOOK
// ==========================================

export function useAuth(): AuthContextValue {
    const context = useContext(AuthContext)

    if (!context) {
        throw new Error(
            'useAuth must be used within AuthProvider',
        )
    }

    return context
}
