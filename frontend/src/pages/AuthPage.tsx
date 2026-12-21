import { useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { PhoneInput, usePhoneNumber } from '../components/PhoneField';
import { Action, Field, FormError, Icon, State } from '../components/ui';
import { nameError, normalizeName, passwordErrors } from '../accountRules';
import { AccountRulesNotice, useAccountRules } from '../components/AccountRulesFields';

export function safeNext(value: string | null, isAdmin = false) {
    const fallback = isAdmin ? '/admin.html' : '/';
    try {
        if (!value) return fallback;
        const url = new URL(value, window.location.origin);
        if (
            url.origin !== window.location.origin ||
            (isAdmin && !['/admin.html', '/admin-user.html'].includes(url.pathname)) ||
            /\/(login|register|auth|profile|reset-password|forgot-password)\.html$/.test(url.pathname)
        )
            return fallback;
        return url.pathname + url.search + url.hash;
    } catch {
        return fallback;
    }
}

export default function AuthPage({ register = false }: { register?: boolean }) {
    const { account, isAdmin, pending, error: accountError, refresh, logout } = useSession();
    const { language, t } = useLanguage();
    const [params] = useSearchParams();
    const navigate = useNavigate();
    const nextParam = params.get('next');
    const next = safeNext(nextParam, isAdmin);
    const [values, setValues] = useState({ email: '', name: '', password: '', passwordConfirmation: '' });
    const [visible, setVisible] = useState(false);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const page = register ? 'register' : 'login';
    const phone = usePhoneNumber();
    const rules = useAccountRules(register);
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current || (register && !rules.data)) return;
        const invalid: Record<string, string> = {};
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email.trim()) || values.email.length > 254)
            invalid.email = values.email ? 'invalid_email' : 'required';
        if (!values.password) invalid.password = 'required';
        if (register) {
            const invalidName = nameError(values.name, rules.data!);
            if (invalidName) invalid.name = invalidName;
            Object.assign(invalid, passwordErrors(values.password, values.passwordConfirmation, rules.data!));
        }
        if (register && phone.validationError(true)) invalid.phone = phone.validationError(true);
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length) {
            document.getElementById(`${page}-${Object.keys(invalid)[0]}`)?.focus();
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            await request(`/api/auth/${page}`, {
                method: 'POST',
                body: register
                    ? {
                          ...values,
                          name: normalizeName(values.name),
                          email: values.email.trim().toLowerCase(),
                          language,
                          phone: phone.value.national ? phone.body.phone : null,
                          phoneCountry: phone.value.national ? phone.body.phoneCountry : null,
                          vehicle: null,
                      }
                    : new URLSearchParams({
                          email: values.email.trim().toLowerCase(),
                          password: values.password,
                      }),
            });
            const signedIn = await refresh();
            void navigate(safeNext(nextParam, signedIn?.roles.includes('ADMIN')), { replace: true });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    if (pending) return <State />;
    if (accountError)
        return (
            <State
                state="error"
                title="accountState.loadError"
                retry={() => void refresh().catch(() => undefined)}
            />
        );
    return (
        <div className="sg-page auth-page">
            <div className="sg-container auth">
                <div className="auth__welcome">
                    <Link className="auth__back" to="/">
                        {t('authUi.back')}
                    </Link>
                    <div className="auth__intro">
                        <span className="auth__eyebrow">SaparGo</span>
                        {!account && (
                            <>
                                <h1>{t(`authUi.${page}Title`)}</h1>
                                <p className="sg-muted">{t(`authUi.${page}Lead`)}</p>
                            </>
                        )}
                    </div>
                    <div className="auth__journey" aria-hidden="true">
                        <span className="auth__journey-start" />
                        <span className="auth__journey-line" />
                        <span className="auth__journey-end" />
                    </div>
                </div>
                {account ? (
                    <section className="sg-card auth-signed" id="signed-in">
                        <h2>{t('auth.signedIn.title', { name: account.name })}</h2>
                        <p>{t('auth.signedIn.text')}</p>
                        <Link className="sg-btn sg-btn--primary credential-action" to={next}>
                            {t('authUi.continue')}
                        </Link>
                        <Action label="authUi.switchAccount" action={logout} />
                    </section>
                ) : (
                    <section className="sg-card auth-card" id="auth-card">
                        <form className="sg-form" id={`${page}-form`} noValidate onSubmit={submit}>
                            {register && <AccountRulesNotice query={rules} />}
                            {!register &&
                                (params.get('passwordChanged') === '1' ||
                                    params.get('passwordReset') === '1') && (
                                    <p className="auth-success" role="status">
                                        {t('password.saved')}
                                    </p>
                                )}
                            <FormError error={error} />
                            {(register
                                ? (['name', 'email', 'password', 'passwordConfirmation'] as const)
                                : (['email', 'password'] as const)
                            ).map((name) => {
                                const password = name.startsWith('password');
                                const input = (
                                    <input
                                        className="sg-input"
                                        id={`${page}-${name}`}
                                        name={name}
                                        type={
                                            password
                                                ? visible
                                                    ? 'text'
                                                    : 'password'
                                                : name === 'email'
                                                  ? 'email'
                                                  : 'text'
                                        }
                                        autoComplete={
                                            password
                                                ? register
                                                    ? 'new-password'
                                                    : 'current-password'
                                                : name === 'email'
                                                  ? 'username'
                                                  : 'name'
                                        }
                                        required
                                        value={values[name]}
                                        aria-invalid={!!errors[name]}
                                        aria-describedby={
                                            [
                                                register && rules.data && ['name', 'password'].includes(name)
                                                    ? `${page}-${name}-hint`
                                                    : '',
                                                errors[name] ? `${page}-${name}-error` : '',
                                            ]
                                                .filter(Boolean)
                                                .join(' ') || undefined
                                        }
                                        onChange={(event) =>
                                            setValues({ ...values, [name]: event.target.value })
                                        }
                                        placeholder={t(`placeholders.${name}`)}
                                    />
                                );
                                return (
                                    <Field
                                        key={name}
                                        id={`${page}-${name}`}
                                        name={name}
                                        label={`fields.${name}`}
                                        error={errors[name]}
                                        hint={
                                            register && rules.data && ['name', 'password'].includes(name)
                                                ? `accountRules.${name}Hint`
                                                : undefined
                                        }
                                        params={rules.data ? { ...rules.data } : undefined}
                                    >
                                        {password ? (
                                            <div className="auth-password">
                                                {input}
                                                <button
                                                    type="button"
                                                    className="auth-password__toggle"
                                                    aria-label={t(
                                                        visible
                                                            ? 'authUi.hidePassword'
                                                            : 'authUi.showPassword',
                                                    )}
                                                    aria-pressed={visible}
                                                    onClick={() => setVisible(!visible)}
                                                >
                                                    <Icon name="eye" size={20} />
                                                </button>
                                            </div>
                                        ) : (
                                            input
                                        )}
                                    </Field>
                                );
                            })}
                            {register && (
                                <PhoneInput
                                    id="register-phone"
                                    phone={phone}
                                    optional
                                    error={errors.phone || errors.phoneCountry}
                                    onEdit={() =>
                                        setErrors((current) => ({ ...current, phone: '', phoneCountry: '' }))
                                    }
                                />
                            )}
                            {!register && (
                                <Link className="auth__forgot" to="/forgot-password.html">
                                    {t('authUi.forgot')}
                                </Link>
                            )}
                            <button
                                type="submit"
                                className="sg-btn sg-btn--primary credential-action sg-btn--block"
                                disabled={busy || (register && !rules.data)}
                                aria-busy={busy}
                            >
                                {t(`auth.${page}.submit`)}
                            </button>
                            <p className="auth-card__hint">
                                <span className="sg-muted">
                                    {t(register ? 'auth.register.haveAccount' : 'auth.login.noAccount')}
                                </span>{' '}
                                <Link
                                    to={`/${register ? 'login' : 'register'}.html?${new URLSearchParams({ next })}`}
                                >
                                    {t(register ? 'auth.register.toLogin' : 'auth.login.toRegister')}
                                </Link>
                            </p>
                        </form>
                    </section>
                )}
            </div>
        </div>
    );
}
