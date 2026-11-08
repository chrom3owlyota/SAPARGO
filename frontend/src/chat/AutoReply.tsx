import { useState, type FormEvent } from 'react';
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

function AutoReplyForm({ value }: { value: AutoReplySettings }) {
    const { t } = useLanguage();
    const { account } = useSession();
    const client = useQueryClient();
    const [enabled, setEnabled] = useState(value.enabled);
    const [text, setText] = useState(value.text);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [fieldError, setFieldError] = useState('');
    const [saved, setSaved] = useState(false);
    async function save(event: FormEvent) {
        event.preventDefault();
        if (busy) return;
        setSaved(false);
        setError(undefined);
        if (enabled && !text.trim()) {
            setFieldError('required');
            return;
        }
        setFieldError('');
        setBusy(true);
        try {
            const result = await request<AutoReplySettings>('/api/chats/auto-reply', {
                method: 'PUT',
                body: { enabled, text },
            });
            client.setQueryData(['chat-auto-reply', account?.id], result);
            setText(result.text);
            setSaved(true);
        } catch (caught) {
            if (caught instanceof ApiError && caught.fieldErrors.text) setFieldError(caught.fieldErrors.text);
            else setError(caught);
        } finally {
            setBusy(false);
        }
    }
    return (
        <form className="chat-auto-reply__form" onSubmit={save}>
            <label className="chat-auto-reply__toggle">
                <input
                    type="checkbox"
                    checked={enabled}
                    onChange={(event) => {
                        setEnabled(event.target.checked);
                        setSaved(false);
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
                        setSaved(false);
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
                {saved && (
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
    const settings = useQuery({
        queryKey: ['chat-auto-reply', account?.id],
        enabled: !!account,
        queryFn: ({ signal }) => request<AutoReplySettings>('/api/chats/auto-reply', { signal }),
    });
    return (
        <details className="chat-auto-reply sg-card" onToggle={(event) => setOpen(event.currentTarget.open)}>
            <summary>
                <span>{t('chat.autoReply.title')}</span>
                {settings.data && (
                    <span className={`chat-auto-reply__state${settings.data.enabled ? ' is-on' : ''}`}>
                        {t(settings.data.enabled ? 'chat.autoReply.on' : 'chat.autoReply.off')}
                    </span>
                )}
            </summary>
            {open &&
                (settings.isPending ? (
                    <State />
                ) : settings.isError ? (
                    <State state="error" retry={() => void settings.refetch()} />
                ) : (
                    <AutoReplyForm key={`${settings.dataUpdatedAt}`} value={settings.data} />
                ))}
        </details>
    );
}