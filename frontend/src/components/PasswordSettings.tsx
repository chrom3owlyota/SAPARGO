import { useRef, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { ApiError, request, resetCsrf } from '../api';
import { passwordErrors } from '../accountRules';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { AccountRulesNotice, NewPasswordFields, useAccountRules } from './AccountRulesFields';
import { Field, FormError } from './ui';

export function PasswordSettings({ email }: { email: string }) {
    const { t } = useLanguage();
    const { refresh } = useSession();
    const navigate = useNavigate();
    const rules = useAccountRules();
    const [values, setValues] = useState({ currentPassword: '', password: '', passwordConfirmation: '' });
    const [visible, setVisible] = useState(false);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const [recoveryError, setRecoveryError] = useState<unknown>();
    const [recovering, setRecovering] = useState(false);
    const [sent, setSent] = useState(false);
    const recoveryLock = useRef(false);

    async function change(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !rules.data) return;
        const invalid = passwordErrors(values.password, values.passwordConfirmation, rules.data);
        if (!values.currentPassword) invalid.currentPassword = 'required';
        if (!invalid.password && values.password === values.currentPassword)
            invalid.password = 'password_unchanged';
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length) {
            document.getElementById(`change-${Object.keys(invalid)[0]}`)?.focus();
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            await request('/api/account/password', { method: 'POST', body: values });
            setValues({ currentPassword: '', password: '', passwordConfirmation: '' });
            resetCsrf();
            await refresh().catch(() => undefined);
            navigate('/login.html?passwordChanged=1', { replace: true });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }

    async function recover(event: FormEvent) {
        event.preventDefault();
        if (recoveryLock.current) return;
        recoveryLock.current = true;
        setRecovering(true);
        setRecoveryError(undefined);
        setSent(false);
        try {
            await request('/api/account/password-reset', { method: 'POST' });
            setSent(true);
        } catch (caught) {
            setRecoveryError(caught);
        } finally {
            recoveryLock.current = false;
            setRecovering(false);
        }
    }

    return (
        <section className="profile-setting" id="password-settings">
            <h3>{t('password.changeTitle')}</h3>
            <form id="password-change-form" className="sg-form profile-form" noValidate onSubmit={change}>
                <AccountRulesNotice query={rules} />
                <FormError error={error} />
                <Field
                    id="change-currentPassword"
                    name="currentPassword"
                    label="password.current"
                    error={errors.currentPassword}
                >
                    <input
                        id="change-currentPassword"
                        name="currentPassword"
                        className="sg-input"
                        type={visible ? 'text' : 'password'}
                        autoComplete="current-password"
                        required
                        value={values.currentPassword}
                        aria-invalid={!!errors.currentPassword}
                        aria-describedby={errors.currentPassword ? 'change-currentPassword-error' : undefined}
                        onChange={(event) => setValues({ ...values, currentPassword: event.target.value })}
                    />
                </Field>
                <NewPasswordFields
                    id="change"
                    password={values.password}
                    confirmation={values.passwordConfirmation}
                    onChange={(name, value) => setValues({ ...values, [name]: value })}
                    errors={errors}
                    rules={rules.data}
                    visible={visible}
                    onToggle={() => setVisible(!visible)}
                />
                <p className="sg-hint">{t('password.sessionsHint')}</p>
                <button className="sg-btn sg-btn--outline" disabled={busy || !rules.data} aria-busy={busy}>
                    {t('password.changeTitle')}
                </button>
            </form>
            <form
                id="account-password-reset-form"
                className="sg-form profile-form"
                noValidate
                onSubmit={recover}
            >
                <h3>{t('future.password.forgotTitle')}</h3>
                <p>{t('password.ownRecovery', { email })}</p>
                <FormError error={recoveryError} />
                <button className="sg-btn sg-btn--outline" disabled={recovering} aria-busy={recovering}>
                    {t('future.password.send')}
                </button>
                {sent && <p role="status">{t('password.ownSent', { email })}</p>}
            </form>
        </section>
    );
}
