
import { useState } from 'react'
import type { FormEvent } from 'react'

import { createDefect } from '../../services/defectService'

import {
    DEFECT_PRIORITIES,
    DEFECT_SEVERITIES,
} from '../../types/defect'

import type {
    DefectCreateRequest,
    DefectResponse,
} from '../../types/defect'

type Props = {
    projectId: number
    token: string | null
    onCreated: (defect: DefectResponse) => void
    onCancel: () => void
}

const initialForm: DefectCreateRequest = {
    title: '',
    description: '',
    reproductionSteps: '',
    expectedResult: '',
    actualResult: '',
    environment: '',
    priority: 'MEDIUM',
    severity: 'MAJOR',
    dueDate: null,
}

function localToday(): string {
    const date = new Date()

    const year = date.getFullYear()
    const month = String(
        date.getMonth() + 1,
    ).padStart(2, '0')

    const day = String(
        date.getDate(),
    ).padStart(2, '0')

    return `${year}-${month}-${day}`
}

function optionalText(
    value: string | null,
): string | null {
    const trimmed = value?.trim() ?? ''

    return trimmed.length > 0
        ? trimmed
        : null
}

export default function DefectCreatePage({
    projectId,
    token,
    onCreated,
    onCancel,
}: Props) {
    const [form, setForm] =
        useState<DefectCreateRequest>(initialForm)

    const [saving, setSaving] = useState(false)

    const [error, setError] =
        useState<string | null>(null)

    function updateField<
        K extends keyof DefectCreateRequest
    >(
        field: K,
        value: DefectCreateRequest[K],
    ): void {
        setForm(current => ({
            ...current,
            [field]: value,
        }))
    }

    async function handleSubmit(
        event: FormEvent<HTMLFormElement>,
    ): Promise<void> {
        event.preventDefault()

        if (saving) return

        const title = form.title.trim()
        const description = form.description.trim()

        if (!title || !description) {
            setError(
                'Title and description are required.',
            )
            return
        }

        if (
            form.dueDate &&
            form.dueDate < localToday()
        ) {
            setError(
                'The due date cannot be in the past.',
            )
            return
        }

        const payload: DefectCreateRequest = {
            title,
            description,

            reproductionSteps: optionalText(
                form.reproductionSteps,
            ),

            expectedResult: optionalText(
                form.expectedResult,
            ),

            actualResult: optionalText(
                form.actualResult,
            ),

            environment: optionalText(
                form.environment,
            ),

            priority: form.priority,
            severity: form.severity,
            dueDate: form.dueDate || null,
        }

        setSaving(true)
        setError(null)

        try {
            const created = await createDefect(
                token,
                projectId,
                payload,
            )

            onCreated(created)
        } catch (caught) {
            setError(
                caught instanceof Error
                    ? caught.message
                    : 'Unable to create defect.',
            )
        } finally {
            setSaving(false)
        }
    }

    return (
        <section className="dt-defect-create">
            <div className="dt-defect-create-heading">
                <div>
                    <p className="projects-eyebrow">
                        NEW DEFECT
                    </p>

                    <h3>Report a Defect</h3>

                    <p>
                        Describe the problem clearly
                        so the team can reproduce
                        and investigate it.
                    </p>
                </div>
            </div>

            {error && (
                <div
                    className="dt-defect-error"
                    role="alert"
                >
                    {error}
                </div>
            )}

            <form
                onSubmit={event => {
                    void handleSubmit(event)
                }}
                className="dt-defect-form"
            >
                <div className="dt-defect-field">
                    <label htmlFor="defect-title">
                        Defect Title *
                    </label>

                    <input
                        id="defect-title"
                        type="text"
                        required
                        maxLength={200}
                        value={form.title}
                        disabled={saving}
                        placeholder="e.g. Login button does not respond"
                        onChange={event =>
                            updateField(
                                'title',
                                event.target.value,
                            )
                        }
                    />
                </div>

                <div className="dt-defect-field">
                    <label htmlFor="defect-description">
                        Description *
                    </label>

                    <textarea
                        id="defect-description"
                        rows={4}
                        required
                        maxLength={5000}
                        value={form.description}
                        disabled={saving}
                        placeholder="Explain what is going wrong..."
                        onChange={event =>
                            updateField(
                                'description',
                                event.target.value,
                            )
                        }
                    />
                </div>

                <div className="dt-defect-field">
                    <label htmlFor="defect-steps">
                        Steps to Reproduce
                    </label>

                    <textarea
                        id="defect-steps"
                        rows={4}
                        maxLength={5000}
                        value={form.reproductionSteps ?? ''}
                        disabled={saving}
                        placeholder={
                            '1. Open the login page\n' +
                            '2. Enter credentials\n' +
                            '3. Click Login'
                        }
                        onChange={event =>
                            updateField(
                                'reproductionSteps',
                                event.target.value,
                            )
                        }
                    />
                </div>

                <div className="dt-defect-form-grid">
                    <div className="dt-defect-field">
                        <label htmlFor="defect-expected">
                            Expected Result
                        </label>

                        <textarea
                            id="defect-expected"
                            rows={3}
                            maxLength={2000}
                            value={form.expectedResult ?? ''}
                            disabled={saving}
                            placeholder="What should happen?"
                            onChange={event =>
                                updateField(
                                    'expectedResult',
                                    event.target.value,
                                )
                            }
                        />
                    </div>

                    <div className="dt-defect-field">
                        <label htmlFor="defect-actual">
                            Actual Result
                        </label>

                        <textarea
                            id="defect-actual"
                            rows={3}
                            maxLength={2000}
                            value={form.actualResult ?? ''}
                            disabled={saving}
                            placeholder="What actually happens?"
                            onChange={event =>
                                updateField(
                                    'actualResult',
                                    event.target.value,
                                )
                            }
                        />
                    </div>
                </div>

                <div className="dt-defect-form-grid">
                    <div className="dt-defect-field">
                        <label htmlFor="defect-priority">
                            Priority
                        </label>

                        <select
                            id="defect-priority"
                            value={form.priority}
                            disabled={saving}
                            onChange={event =>
                                updateField(
                                    'priority',
                                    event.target.value as
                                    DefectCreateRequest['priority'],
                                )
                            }
                        >
                            {DEFECT_PRIORITIES.map(priority => (
                                <option
                                    key={priority}
                                    value={priority}
                                >
                                    {priority}
                                </option>
                            ))}
                        </select>
                    </div>

                    <div className="dt-defect-field">
                        <label htmlFor="defect-severity">
                            Severity
                        </label>

                        <select
                            id="defect-severity"
                            value={form.severity}
                            disabled={saving}
                            onChange={event =>
                                updateField(
                                    'severity',
                                    event.target.value as
                                    DefectCreateRequest['severity'],
                                )
                            }
                        >
                            {DEFECT_SEVERITIES.map(severity => (
                                <option
                                    key={severity}
                                    value={severity}
                                >
                                    {severity}
                                </option>
                            ))}
                        </select>
                    </div>
                </div>

                <div className="dt-defect-form-grid">
                    <div className="dt-defect-field">
                        <label htmlFor="defect-environment">
                            Environment
                        </label>

                        <input
                            id="defect-environment"
                            type="text"
                            maxLength={255}
                            value={form.environment ?? ''}
                            disabled={saving}
                            placeholder="e.g. Safari, macOS"
                            onChange={event =>
                                updateField(
                                    'environment',
                                    event.target.value,
                                )
                            }
                        />
                    </div>

                    <div className="dt-defect-field">
                        <label htmlFor="defect-due">
                            Due Date (Optional)
                        </label>

                        <input
                            id="defect-due"
                            type="date"
                            min={localToday()}
                            value={form.dueDate ?? ''}
                            disabled={saving}
                            onChange={event =>
                                updateField(
                                    'dueDate',
                                    event.target.value || null,
                                )
                            }
                        />
                    </div>
                </div>

                <div className="dt-defect-form-actions">
                    <button
                        type="button"
                        className="dt-defect-secondary-button"
                        onClick={onCancel}
                        disabled={saving}
                    >
                        Cancel
                    </button>

                    <button
                        type="submit"
                        className="dt-defect-primary-button"
                        disabled={saving}
                    >
                        {saving
                            ? 'Creating Defect...'
                            : 'Create Defect'}
                    </button>
                </div>
            </form>
        </section>
    )
}
