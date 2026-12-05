
import { useState } from 'react'

import type { FormEvent } from 'react'

import { Navigate, useNavigate } from 'react-router'

import { useAuth } from './AuthContext'

export default function LoginPage() {
    const navigate = useNavigate()

    const {
        user,
        login,
        initializing,
    } = useAuth()

    const [email, setEmail] = useState('')
    const [password, setPassword] = useState('')

    const [submitting, setSubmitting] = useState(false)

    const [error, setError] = useState<string | null>(
        null,
    )

    // ========================================
    // LOGIN HANDLER
    // ========================================

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ) {
        event.preventDefault()

        if (submitting) {
            return
        }

        setError(null)
        setSubmitting(true)

        try {
            await login(email, password)

            navigate('/dashboard', {
                replace: true,
            })
        } catch (caught) {
            setError(
                caught instanceof Error
                    ? caught.message
                    : 'Unable to sign in',
            )
        } finally {
            setSubmitting(false)
        }
    }

    // ========================================
    // SESSION LOADING
    // ========================================

    if (initializing) {
        return (
            <div className="loading-screen">
                Verifying your session...
            </div>
        )
    }

    // ========================================
    // ALREADY AUTHENTICATED
    // ========================================

    if (user) {
        return (
            <Navigate
                to="/dashboard"
                replace
            />
        )
    }

    // ========================================
    // LOGIN UI
    // ========================================

    return (
        <main className="auth-screen">
            <div className="auth-layout">

                {/* LEFT SIDE */}

                <section className="auth-brand">
                    <div className="brand-logo">
                        <span className="brand-logo-mark">
                            D
                        </span>
                        DevTrack
                    </div>

                    <div className="brand-content">
                        <p className="eyebrow">
                            DEFECT & RELEASE MANAGEMENT
                        </p>

                        <h1>
                            Ship reliable software
                            <span> with confidence.</span>
                        </h1>

                        <p className="brand-description">
                            Organize projects, track defects,
                            coordinate teams, and manage releases
                            through a single platform.
                        </p>
                    </div>

                    <p className="brand-footer">
                        Built with React, Spring Boot, and PostgreSQL
                    </p>
                </section>

                {/* RIGHT SIDE */}

                <section className="auth-panel">
                    <div className="login-card">
                        <p className="eyebrow">
                            WELCOME BACK
                        </p>

                        <h2>Sign in to DevTrack</h2>

                        <p className="form-description">
                            Enter your account credentials to access
                            your workspace.
                        </p>

                        <form onSubmit={handleSubmit}>
                            <label htmlFor="email">
                                Email address
                            </label>

                            <input
                                id="email"
                                type="email"
                                autoComplete="username"
                                placeholder="you@example.com"
                                value={email}
                                onChange={(event) =>
                                    setEmail(event.target.value)
                                }
                                required
                            />

                            <label htmlFor="password">
                                Password
                            </label>

                            <input
                                id="password"
                                type="password"
                                autoComplete="current-password"
                                placeholder="Enter your password"
                                value={password}
                                onChange={(event) =>
                                    setPassword(event.target.value)
                                }
                                required
                            />

                            {error && (
                                <div
                                    className="error-message"
                                    role="alert"
                                >
                                    {error}
                                </div>
                            )}

                            <button
                                className="primary-button"
                                type="submit"
                                disabled={submitting}
                            >
                                {submitting
                                    ? 'Signing in...'
                                    : 'Sign in'}
                            </button>
                        </form>

                        <p className="form-note">
                            Access is controlled by your assigned
                            DevTrack role and project memberships.
                        </p>
                    </div>
                </section>
            </div>
        </main>
    )
}
