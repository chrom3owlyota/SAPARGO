import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError, request, resetCsrf } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Field, FormError, Icon, State } from '../components/ui';

function isInvalidResetLink(error: unknown) {
    return (
        error instanceof ApiError &&
        ['reset_link_invalid', 'reset_link_expired', 'reset_link_used'].includes(error.code)
    );
}

export default function PasswordPage({ reset = false }: { reset?: boolean }) {
    const { account, refresh } = useSession();
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const location = useLocation();
    const navigate = useNavigate();
    const token = new URLSearchParams(location.hash.slice(1)).get('token') || params.get('token') || '';
    const [valid, setValid] = useState(!reset);
    const [checking, setChecking] = useState(reset);
    const [attempt, setAttempt] = useState(0);
    const [done, setDone] = useState(false);
    const [visible, setVisible] = useState(false);
    const [email, setEmail] = useState(account?.email || '');
    const [password, setPassword] = useState('');
    const [confirmation, setConfirmation] = useState('');
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    useEffect(() => {
        if (!reset || done) return;
        const controller = new AbortController();
        setChecking(true);
        setValid(false);
        setError(undefined);
        if (!token || token.length > 100 || /\s/.test(token)) {
            setChecking(false);
            return;
        }
        request('/api/auth/password-reset/check', {
            method: 'POST',
            body: { token },
            signal: controller.signal,
        })
            .then(() => setValid(true))
            .catch((caught) => {
                if (!controller.signal.aborted) setError(caught);
            })
            .finally(() => {
                if (!controller.signal.aborted) setChecking(false);
            });
        return () => controller.abort();
    }, [reset, token, done, attempt]);
    const checkFailed = !!error && !isInvalidResetLink(error);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        const invalid: Record<string, string> = {};
        if (reset) {
            if (password.length < 8 || password.length > 64 || new TextEncoder().encode(password).length > 72)
                invalid.password = 'invalid_length';
            if (password !== confirmation) invalid.passwordConfirmation = 'password_mismatch';
        } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) invalid.email = 'invalid';
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length) return;
        lock.current = true;
        setBusy(true);
        try {
            await request(reset ? '/api/auth/password-reset/confirm' : '/api/auth/password-reset', {
                method: 'POST',
                body: reset
                    ? { token, password, passwordConfirmation: confirmation }
                    : { email: email.trim() },
            });
            setDone(true);
            setPassword('');
            setConfirmation('');
            if (reset) {
                navigate('/reset-password.html', { replace: true });
                resetCsrf();
                await refresh();
            }
        } catch (caught) {
            setError(caught);
            if (reset && isInvalidResetLink(caught)) setValid(false);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <div className="sg-page">
            <div className="sg-container account-section">
                <Link className="sg-inline-action" to="/login.html">
                    {t('future.password.backLogin')}
                </Link>
                <h1>{t(reset ? 'future.password.resetTitle' : 'future.password.forgotTitle')}</h1>
                {done ? (
                    <section className="sg-card integration-card" role="status">
                        <p>{t(reset ? 'password.saved' : 'password.sent')}</p>
                        <Link className="sg-btn sg-btn--primary" to="/login.html">
                            {t('nav.login')}
                        </Link>
                    </section>
                ) : checking ? (
                    <State />
                ) : reset && !valid ? (
                    <>
                        <FormError error={error} />
                        <State
                            state="error"
                            title={checkFailed ? undefined : 'future.password.invalidTitle'}
                            text={checkFailed ? undefined : 'future.password.invalidText'}
                            retry={checkFailed ? () => setAttempt((value) => value + 1) : undefined}
                        >
                            {!checkFailed && (
                                <Link className="sg-btn sg-btn--outline" to="/forgot-password.html">
                                    {t('future.password.newLink')}
                                </Link>
                            )}
                        </State>
                    </>
                ) : (
                    <form className="sg-card account-form__card" onSubmit={submit}>
                        <FormError error={error} />
                        {reset ? (
                            <>
                                <Field
                                    id="new-password"
                                    name="password"
                                    label="future.password.newPassword"
                                    error={errors.password}
                                >
                                    <input
                                        id="new-password"
                                        className="sg-input"
                                        type={visible ? 'text' : 'password'}
                                        autoComplete="new-password"
                                        required
                                        minLength={8}
                                        maxLength={64}
                                        value={password}
                                        onChange={(event) => setPassword(event.target.value)}
                                    />
                                </Field>
                                <Field
                                    id="confirm-password"
                                    name="passwordConfirmation"
                                    label="future.password.confirmPassword"
                                    error={errors.passwordConfirmation}
                                >
                                    <input
                                        id="confirm-password"
                                        className="sg-input"
                                        type={visible ? 'text' : 'password'}
                                        autoComplete="new-password"
                                        required
                                        minLength={8}
                                        maxLength={64}
                                        value={confirmation}
                                        onChange={(event) => setConfirmation(event.target.value)}
                                    />
                                </Field>
                                <button
                                    type="button"
                                    className="sg-inline-action"
                                    onClick={() => setVisible(!visible)}
                                >
                                    <Icon name="eye" />
                                    {t(visible ? 'future.password.hide' : 'future.password.show')}
                                </button>
                            </>
                        ) : (
                            <Field id="reset-email" name="email" label="fields.email" error={errors.email}>
                                <input
                                    id="reset-email"
                                    className="sg-input"
                                    type="email"
                                    autoComplete="email"
                                    required
                                    maxLength={254}
                                    value={email}
                                    onChange={(event) => setEmail(event.target.value)}
                                />
                            </Field>
                        )}
                        <button className="sg-btn sg-btn--primary" disabled={busy}>
                            {t(reset ? 'future.password.save' : 'future.password.send')}
                        </button>
                    </form>
                )}
            </div>
        </div>
    );
}
