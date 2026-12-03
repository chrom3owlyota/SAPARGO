import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { Field, FormError, State } from '../components/ui';

interface AutoReplySettings {
    enabled: boolean;
    text: string;
}
const LIMIT = 500;

function AutoReplyForm({
    value,
    busy,
    onSave,
}: {
    value: AutoReplySettings;
    busy: boolean;
    onSave: (value: AutoReplySettings) => Promise<AutoReplySettings | undefined>;
}) {
    const { t } = useLanguage();
    const [enabled, setEnabled] = useState(value.enabled);
    const [text, setText] = useState(value.text);
    const [error, setError] = useState<unknown>();
    const [fieldError, setFieldError] = useState('');
    const [saved, setSaved] = useState<AutoReplySettings>();
    useEffect(() => setEnabled(value.enabled), [value.enabled]);
    async function save(event: FormEvent) {
        event.preventDefault();
        if (busy) return;
        setSaved(undefined);
        setError(undefined);
        if (enabled && !text.trim()) {
            setFieldError('required');
            return;
        }
        setFieldError('');
        const submitted = { enabled, text };
        try {
            const result = await onSave(submitted);
            if (!result) return;
            setText((draft) => (draft === submitted.text ? result.text : draft));
            setSaved(result);
        } catch (caught) {
            if (caught instanceof ApiError && caught.fieldErrors.text) setFieldError(caught.fieldErrors.text);
            else setError(caught);
        }
    }
    return (
        <form className="chat-auto-reply__form" onSubmit={save}>
            <label className="chat-auto-reply__toggle">
                <input
                    type="checkbox"
                    checked={enabled}
                    disabled={busy}
                    onChange={(event) => {
                        setEnabled(event.target.checked);
                        setSaved(undefined);
                    }}
                />
                <span>{t('chat.autoReply.enabled')}</span>
            </label>
            <Field id="auto-reply-text" name="autoReply" label="chat.autoReply.text" error={fieldError}>
                <textarea
                    id="auto-reply-text"
                    className="sg-input"
                    rows={3}
                    maxLength={LIMIT}
                    value={text}
                    placeholder={t('chat.autoReply.placeholder')}
                    onChange={(event) => {
                        setText(event.target.value);
                        setSaved(undefined);
                    }}
                />
            </Field>
            <p className="sg-hint">
                {t('chat.autoReply.hint')} {t('chat.counter', { count: text.length, max: LIMIT })}
            </p>
            <FormError error={error} />
            <div className="chat-auto-reply__actions">
                <button className="sg-btn sg-btn--primary" disabled={busy} aria-busy={busy}>
                    {t('chat.autoReply.save')}
                </button>
                {saved && saved.enabled === enabled && saved.text === text && (
                    <span className="chat-auto-reply__saved" role="status">
                        {t('chat.autoReply.saved')}
                    </span>
                )}
            </div>
        </form>
    );
}
export function AutoReply() {
    const { t } = useLanguage();
    const { account } = useSession();
    const [open, setOpen] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const details = useRef<HTMLDetailsElement>(null);
    const card = useRef<HTMLDivElement>(null);
    const saving = useRef(false);
    const client = useQueryClient();
    const settingsKey = ['chat-auto-reply', account?.id] as const;
    const settings = useQuery({
        queryKey: settingsKey,
        enabled: !!account,
        queryFn: ({ signal }) => request<AutoReplySettings>('/api/chats/auto-reply', { signal }),
    });
    useEffect(() => {
        if (!open) return;
        const close = () => {
            if (details.current) details.current.open = false;
        };
        const outside = (event: PointerEvent) => {
            if (
                document.documentElement.dataset.layout !== 'mobile' &&
                event.target instanceof Node &&
                !card.current?.contains(event.target)
            )
                close();
        };
        const escape = (event: KeyboardEvent) => {
            if (event.key === 'Escape') {
                close();
                details.current?.querySelector('summary')?.focus();
            }
        };
        document.addEventListener('pointerdown', outside);
        document.addEventListener('keydown', escape);
        return () => {
            document.removeEventListener('pointerdown', outside);
            document.removeEventListener('keydown', escape);
        };
    }, [open]);
    async function saveSettings(next: AutoReplySettings) {
        if (saving.current) return;
        saving.current = true;
        setBusy(true);
        try {
            const result = await request<AutoReplySettings>('/api/chats/auto-reply', {
                method: 'PUT',
                body: next,
            });
            await client.cancelQueries({ queryKey: settingsKey, exact: true });
            client.setQueryData(settingsKey, result);
            return result;
        } finally {
            saving.current = false;
            setBusy(false);
        }
    }
    async function toggle() {
        if (!settings.data || busy) return;
        if (!settings.data.enabled && !settings.data.text.trim()) {
            if (details.current) details.current.open = true;
            return;
        }
        setError(undefined);
        try {
            await saveSettings({ ...settings.data, enabled: !settings.data.enabled });
        } catch (caught) {
            setError(caught);
        }
    }
    return (
        <div className="chat-auto-reply" ref={card}>
            <div className="chat-auto-reply__summary">
                <button
                    type="button"
                    className="chat-auto-reply__switch"
                    role="switch"
                    aria-checked={settings.data?.enabled || false}
                    aria-label={t('chat.autoReply.enabled')}
                    disabled={busy || !settings.data}
                    onClick={() => void toggle()}
                >
                    <span />
                </button>
                <div className="chat-auto-reply__labels">
                    <strong>{t('chat.autoReply.title')}</strong>
                    <span className={`chat-auto-reply__state${settings.data?.enabled ? ' is-on' : ''}`}>
                        {t(
                            settings.isPending
                                ? 'states.loading'
                                : settings.isError
                                  ? 'states.errorTitle'
                                  : settings.data?.enabled
                                    ? 'chat.autoReply.on'
                                    : 'chat.autoReply.off',
                        )}
                    </span>
                </div>
            </div>
            <details
                ref={details}
                className="chat-auto-reply__settings"
                onToggle={(event) => setOpen(event.currentTarget.open)}
            >
                <summary className="chat-outline-button">{t('chat.autoReply.configure')}</summary>
                {open && (
                    <div className="chat-auto-reply__panel">
                        {settings.data ? (
                            <AutoReplyForm
                                key={account?.id}
                                value={settings.data}
                                busy={busy}
                                onSave={saveSettings}
                            />
                        ) : settings.isError ? (
                            <State state="error" retry={() => void settings.refetch()} />
                        ) : (
                            <State />
                        )}
                    </div>
                )}
            </details>
            {!!error && (
                <div className="chat-auto-reply__error">
                    <FormError error={error} />
                </div>
            )}
        </div>
    );
}
