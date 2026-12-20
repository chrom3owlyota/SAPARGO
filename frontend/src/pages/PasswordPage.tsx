import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError, request, resetCsrf } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Field, FormError, Icon, State } from '../components/ui';
import { passwordErrors } from '../accountRules';
import { AccountRulesNotice, NewPasswordFields, useAccountRules } from '../components/AccountRulesFields';

function isInvalidResetLink(error: unknown) {
    return (
        error instanceof ApiError &&
        ['reset_link_invalid', 'reset_link_expired', 'reset_link_used'].includes(error.code)
    );
}

export default function PasswordPage({ reset = false }: { reset?: boolean }) {
    const { account, logout } = useSession();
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
    const rules = useAccountRules(reset);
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
    async function finishReset() {
        setBusy(true);
        setError(undefined);
        try {
            resetCsrf();
            await logout();
            void navigate('/login.html?passwordReset=1', { replace: true });
        } catch (caught) {
            setError(caught);
        } finally {
            setBusy(false);
        }
    }
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || (reset && !rules.data)) return;
        const invalid: Record<string, string> = {};
        if (reset) {
            Object.assign(invalid, passwordErrors(password, confirmation, rules.data!));
        } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim()) || email.trim().length > 254)
            invalid.email = email.trim() ? 'invalid_email' : 'required';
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
                await finishReset();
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
    const content = done ? (
        <section className={reset ? 'sg-card integration-card' : 'password-recovery__result'} role="status">
            <FormError error={error} />
            <p className={reset ? 'auth-success' : undefined}>
                {t(reset ? 'password.saved' : 'password.sent')}
            </p>
            {reset ? (
                <button
                    type="button"
                    className="sg-btn credential-action"
                    disabled={busy}
                    onClick={() => void finishReset()}
                >
                    {t('nav.login')}
                </button>
            ) : (
                <Link className="sg-btn sg-btn--primary credential-action" to="/login.html">
                    {t('nav.login')}
                </Link>
            )}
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
        <form
            className={reset ? 'sg-card account-form__card' : 'password-recovery__form'}
            noValidate
            onSubmit={submit}
        >
            <FormError error={error} />
            {reset ? (
                <>
                    <AccountRulesNotice query={rules} />
                    <NewPasswordFields
                        id="reset"
                        password={password}
                        confirmation={confirmation}
                        onChange={(name, value) =>
                            name === 'password' ? setPassword(value) : setConfirmation(value)
                        }
                        errors={errors}
                        rules={rules.data}
                        visible={visible}
                        onToggle={() => setVisible(!visible)}
                    />
                </>
            ) : (
                <Field id="reset-email" name="email" label="fields.email" error={errors.email}>
                    <div className="sg-input-icon">
                        <Icon name="mail" size={20} />
                        <input
                            id="reset-email"
                            className="sg-input"
                            type="email"
                            autoComplete="email"
                            required
                            maxLength={254}
                            value={email}
                            aria-invalid={!!errors.email}
                            aria-describedby={errors.email ? 'reset-email-error' : undefined}
                            onChange={(event) => setEmail(event.target.value)}
                        />
                    </div>
                </Field>
            )}
            <button
                type="submit"
                className="sg-btn sg-btn--primary credential-action"
                disabled={busy || (reset && !rules.data)}
            >
                {t(reset ? 'future.password.save' : 'future.password.send')}
            </button>
        </form>
    );

    return (
        <div className="sg-page">
            <div className={reset ? 'sg-container account-section' : 'password-recovery'}>
                <Link className={reset ? 'sg-inline-action' : 'password-recovery__back'} to="/login.html">
                    {!reset && <Icon name="arrow-left" size={16} />}
                    {t('future.password.backLogin')}
                </Link>
                {reset ? (
                    <>
                        <h1>{t('future.password.resetTitle')}</h1>
                        {content}
                    </>
                ) : (
                    <section
                        className="sg-card password-recovery__card"
                        aria-labelledby="password-recovery-title"
                    >
                        <header className="password-recovery__header">
                            <span className="password-recovery__lock">
                                <Icon name="lock" size={26} />
                            </span>
                            <h1 id="password-recovery-title">{t('future.password.forgotTitle')}</h1>
                            {!done && <p>{t('future.password.forgotLead')}</p>}
                        </header>
                        {content}
                    </section>
                )}
            </div>
        </div>
    );
}
