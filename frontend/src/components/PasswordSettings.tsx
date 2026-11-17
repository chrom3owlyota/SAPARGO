import { useRef, useState, type FormEvent } from 'react';
import { ApiError, request } from '../api';
import { passwordErrors } from '../accountRules';
import { useLanguage } from '../i18n';
import {
    AccountRulesNotice,
    NewPasswordFields,
    PasswordVisibilityButton,
    useAccountRules,
} from './AccountRulesFields';
import { Field, FormError } from './ui';

export function PasswordSettings({ email }: { email: string }) {
    const { t } = useLanguage();
    const rules = useAccountRules();
    const [values, setValues] = useState({ currentPassword: '', password: '', passwordConfirmation: '' });
    const [visible, setVisible] = useState(false);
    const [currentVisible, setCurrentVisible] = useState(false);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const [changed, setChanged] = useState(false);
    const [open, setOpen] = useState(false);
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
        setChanged(false);
        if (Object.keys(invalid).length) {
            document.getElementById(`change-${Object.keys(invalid)[0]}`)?.focus();
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            await request('/api/account/password', { method: 'POST', body: values });
            setValues({ currentPassword: '', password: '', passwordConfirmation: '' });
            setVisible(false);
            setCurrentVisible(false);
            setChanged(true);
            setOpen(false);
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
            <button
                type="button"
                id="password-change-toggle"
                className="sg-btn credential-action"
                aria-expanded={open}
                aria-controls="password-change-form"
                onClick={() => {
                    setOpen(!open);
                    setValues({ currentPassword: '', password: '', passwordConfirmation: '' });
                    setVisible(false);
                    setCurrentVisible(false);
                    setErrors({});
                    setError(undefined);
                }}
                disabled={busy}
            >
                {t('password.changeTitle')}
            </button>
            {changed && (
                <p className="auth-success" role="status">
                    {t('password.changed')}
                </p>
            )}
            {open && (
                <form id="password-change-form" className="sg-form profile-form" noValidate onSubmit={change}>
                    <AccountRulesNotice query={rules} />
                    <FormError error={error} />
                    <Field
                        id="change-currentPassword"
                        name="currentPassword"
                        label="password.current"
                        error={errors.currentPassword}
                    >
                        <div className="auth-password">
                            <input
                                id="change-currentPassword"
                                name="currentPassword"
                                className="sg-input"
                                type={currentVisible ? 'text' : 'password'}
                                autoComplete="current-password"
                                required
                                value={values.currentPassword}
                                aria-invalid={!!errors.currentPassword}
                                aria-describedby={
                                    errors.currentPassword ? 'change-currentPassword-error' : undefined
                                }
                                onChange={(event) => {
                                    setValues({ ...values, currentPassword: event.target.value });
                                    setChanged(false);
                                }}
                            />
                            <PasswordVisibilityButton
                                visible={currentVisible}
                                onToggle={() => setCurrentVisible(!currentVisible)}
                            />
                        </div>
                    </Field>
                    <NewPasswordFields
                        id="change"
                        password={values.password}
                        confirmation={values.passwordConfirmation}
                        onChange={(name, value) => {
                            setValues({ ...values, [name]: value });
                            setChanged(false);
                        }}
                        errors={errors}
                        rules={rules.data}
                        visible={visible}
                        onToggle={() => setVisible(!visible)}
                    />
                    <p className="sg-hint">{t('password.sessionsHint')}</p>
                    <button
                        className="sg-btn credential-action"
                        disabled={busy || !rules.data}
                        aria-busy={busy}
                    >
                        {t('password.save')}
                    </button>
                </form>
            )}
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
                {sent && (
                    <p className="auth-success" role="status">
                        {t('password.ownSent', { email })}
                    </p>
                )}
            </form>
        </section>
    );
}
