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
import { Field, FormError, Icon } from './ui';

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
        if (lock.current || recoveryLock.current || !rules.data) return;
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
        if (recoveryLock.current || lock.current) return;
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
        <div className="profile-password-block">
            <details className="sg-card profile-details" id="password-settings" open={open}>
                <summary
                    id="password-change-toggle"
                    aria-expanded={open}
                    aria-controls="password-change-panel"
                    onClick={(event) => {
                        event.preventDefault();
                        if (busy || recovering) return;
                        setOpen(!open);
                        setValues({ currentPassword: '', password: '', passwordConfirmation: '' });
                        setVisible(false);
                        setCurrentVisible(false);
                        setErrors({});
                        setError(undefined);
                        setRecoveryError(undefined);
                        setSent(false);
                    }}
                    aria-disabled={busy || recovering}
                >
                    <Icon name="lock" />
                    <span>{t('fields.password')}</span>
                    <Icon name="chevron-down" />
                </summary>
                <div
                    id="password-change-panel"
                    className="profile-details__body password-settings__panel"
                    hidden={!open}
                >
                    {open && (
                        <>
                            <form
                                id="password-change-form"
                                className="sg-form profile-form"
                                noValidate
                                onSubmit={change}
                            >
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
                                                errors.currentPassword
                                                    ? 'change-currentPassword-error'
                                                    : undefined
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
                            </form>
                            <div className="password-settings__actions">
                                <button
                                    type="submit"
                                    form="password-change-form"
                                    className="sg-btn sg-btn--outline"
                                    disabled={busy || recovering || !rules.data}
                                    aria-busy={busy}
                                >
                                    {t('password.save')}
                                </button>
                                <button
                                    type="submit"
                                    form="account-password-reset-form"
                                    className="sg-btn sg-btn--outline"
                                    disabled={busy || recovering}
                                    aria-busy={recovering}
                                >
                                    {t('future.password.send')}
                                </button>
                            </div>
                            <form
                                id="account-password-reset-form"
                                className="sg-form profile-form"
                                noValidate
                                onSubmit={recover}
                            >
                                <h3>{t('future.password.forgotTitle')}</h3>
                                <p>{t('password.ownRecovery', { email })}</p>
                                <FormError error={recoveryError} />
                                {sent && (
                                    <p className="auth-success" role="status">
                                        {t('password.ownSent', { email })}
                                    </p>
                                )}
                            </form>
                        </>
                    )}
                </div>
            </details>
            {changed && (
                <p className="auth-success" role="status">
                    {t('password.changed')}
                </p>
            )}
        </div>
    );
}
