import { DateInput } from '../components/DateInput';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { Field, Guest, Icon, State } from '../components/ui';
import { PlaceInput, emptyPlace } from '../components/PlaceInput';
import { PhotoPicker } from '../components/PhotoPicker';
import { useDraft } from '../useDraft';

export default function FeaturePage({
    feature,
}: {
    feature: 'notifications' | 'favorites' | 'admin' | 'animals' | 'password' | 'reset-password';
}) {
    const { account, role } = useSession();
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const password = feature === 'password' || feature === 'reset-password';
    const search = feature === 'animals' && (role === 'driver' || params.get('view') === 'search');
    const key = password ? 'password' : feature;
    return (
        <div className="sg-page">
            <div className="sg-container account-section">
                <Link
                    className="sg-inline-action"
                    to={
                        password
                            ? '/login.html'
                            : feature === 'animals'
                              ? search
                                  ? '/?view=search'
                                  : '/create.html'
                              : '/profile.html'
                    }
                >
                    <Icon name="arrow-left" />
                    {t(
                        password
                            ? 'future.password.backLogin'
                            : feature === 'animals'
                              ? search
                                  ? 'future.animals.backSearch'
                                  : 'future.animals.backCreate'
                              : 'future.backProfile',
                    )}
                </Link>
                <header className="sg-page__head">
                    <h1>
                        {t(
                            feature === 'reset-password'
                                ? 'future.password.resetTitle'
                                : password
                                  ? 'future.password.forgotTitle'
                                  : search
                                    ? 'future.animals.searchTitle'
                                    : `future.${key}.title`,
                        )}
                    </h1>
                    <p className="sg-page__lead">
                        {t(
                            password
                                ? `future.password.${feature === 'reset-password' ? 'reset' : 'forgot'}Lead`
                                : search
                                  ? 'future.animals.searchLead'
                                  : `future.${key}.lead`,
                        )}
                    </p>
                </header>
                {!account && !password && !search ? (
                    <Guest next={`/${feature}.html`} />
                ) : feature === 'admin' && !account?.roles.includes('ADMIN') ? (
                    <State state="empty" title="future.admin.deniedTitle" text="future.admin.deniedText" />
                ) : password ? (
                    <PasswordForm reset={feature === 'reset-password'} />
                ) : feature === 'animals' ? (
                    <AnimalForm key={`${account?.id}:${search}`} search={search} />
                ) : (
                    <section className="sg-card account-pending">
                        <span className="account-pending__icon">
                            <Icon
                                name={
                                    feature === 'notifications'
                                        ? 'bell'
                                        : feature === 'favorites'
                                          ? 'heart'
                                          : 'lock'
                                }
                                size={32}
                            />
                        </span>
                        <h2 className="account-pending__title">{t(`future.${feature}.pendingTitle`)}</h2>
                        <p className="account-pending__text">{t(`future.${feature}.pendingText`)}</p>
                        <Link className="sg-btn sg-btn--primary" to="/profile.html">
                            {t('future.backProfile')}
                        </Link>
                    </section>
                )}
            </div>
        </div>
    );
}
function PasswordForm({ reset }: { reset: boolean }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const [visible, setVisible] = useState(false);
    const token = params.get('token');
    if (reset && (!token || token.length > 512 || /\s/.test(token)))
        return (
            <State state="error" title="future.password.invalidTitle" text="future.password.invalidText">
                <Link className="sg-btn sg-btn--primary" to="/forgot-password.html">
                    {t('future.password.newLink')}
                </Link>
            </State>
        );
    return (
        <form className="account-form" onSubmit={(event) => event.preventDefault()}>
            <p className="account-note">{t('future.password.unavailable')}</p>
            <div className="sg-card account-form__card">
                <div className="account-form__fields">
                    {reset ? (
                        ['password', 'passwordConfirmation'].map((name) => (
                            <Field
                                key={name}
                                id={name}
                                label={
                                    name === 'password'
                                        ? 'future.password.newPassword'
                                        : 'future.password.confirmPassword'
                                }
                            >
                                <div className="account-password">
                                    <input
                                        id={name}
                                        className="sg-input"
                                        type={visible ? 'text' : 'password'}
                                        autoComplete="new-password"
                                    />
                                    <button
                                        type="button"
                                        className="account-password__toggle"
                                        aria-label={t(
                                            visible ? 'future.password.hide' : 'future.password.show',
                                        )}
                                        onClick={() => setVisible(!visible)}
                                    >
                                        <Icon name="eye" size={20} />
                                    </button>
                                </div>
                            </Field>
                        ))
                    ) : (
                        <Field id="reset-email" label="fields.email">
                            <input
                                className="sg-input"
                                id="reset-email"
                                type="email"
                                autoComplete="email"
                                defaultValue={account?.email || ''}
                            />
                        </Field>
                    )}
                </div>
                <div className="account-form__actions">
                    <button className="sg-btn sg-btn--primary" disabled>
                        {t(reset ? 'future.password.save' : 'future.password.send')}
                    </button>
                    <Link className="sg-btn sg-btn--ghost" to="/login.html">
                        {t('future.password.backLogin')}
                    </Link>
                </div>
            </div>
        </form>
    );
}
function AnimalForm({ search }: { search: boolean }) {
    const { t } = useLanguage();
    const { account } = useSession();
    const [draft, setDraft] = useDraft(`sapargo.react.animals.${account?.id || 'guest'}.${search}`, () => ({
        from: emptyPlace(),
        to: emptyPlace(),
        type: '',
        count: '',
        date: '',
        time: '',
        vehicle: '',
        budget: '',
        comment: '',
    }));
    function field(name: 'type' | 'count' | 'date' | 'time' | 'vehicle' | 'budget' | 'comment') {
        return {
            value: draft[name],
            onChange: (
                event: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>,
            ) => setDraft((current) => ({ ...current, [name]: event.target.value })),
        };
    }
    return (
        <form className="account-form" onSubmit={(event) => event.preventDefault()}>
            <div className="account-note">
                <p>{t(search ? 'future.animals.searchUnavailable' : 'future.animals.unavailable')}</p>
                {search && <p>{t('future.animals.driverHint')}</p>}
            </div>
            <div className="sg-card account-form__card">
                <div className="account-form__group">
                    <Field id="animal-type" label="future.animals.type">
                        <select className="sg-select" id="animal-type" {...field('type')}>
                            <option value="">
                                {t(search ? 'future.animals.any' : 'future.animals.choose')}
                            </option>
                            {['HORSE', 'COW', 'SHEEP', 'GOAT', 'OTHER'].map((value) => (
                                <option value={value} key={value}>
                                    {t(`future.animals.types.${value}`)}
                                </option>
                            ))}
                        </select>
                    </Field>
                    {!search && (
                        <Field id="animal-count" {...field('count')} label="future.animals.count">
                            <input
                                className="sg-input"
                                id="animal-count"
                                {...field('count')}
                                type="number"
                                min="1"
                                step="1"
                            />
                        </Field>
                    )}
                </div>
                <div className="account-form__group">
                    <Field id="animal-from" label="search.from">
                        <PlaceInput
                            id="animal-from"
                            value={draft.from}
                            onChange={(from) => setDraft((current) => ({ ...current, from }))}
                        />
                    </Field>
                    <Field id="animal-to" label="search.to">
                        <PlaceInput
                            id="animal-to"
                            value={draft.to}
                            onChange={(to) => setDraft((current) => ({ ...current, to }))}
                        />
                    </Field>
                </div>
                <div className="account-form__group">
                    <Field id="animal-date" {...field('date')} label="search.date">
                        <DateInput
                            id="animal-date"
                            value={draft.date}
                            onChange={(date) => setDraft((current) => ({ ...current, date }))}
                        />
                    </Field>
                    {!search && (
                        <Field id="animal-time" {...field('time')} label="future.animals.time">
                            <input className="sg-input" id="animal-time" {...field('time')} type="time" />
                        </Field>
                    )}
                </div>
                <div className="account-form__group">
                    <Field id="animal-vehicle" label="future.animals.vehicleType">
                        <select className="sg-select" id="animal-vehicle" {...field('vehicle')}>
                            <option value="">
                                {t(search ? 'future.animals.any' : 'future.animals.choose')}
                            </option>
                            {['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'].map((value) => (
                                <option value={value} key={value}>
                                    {t(`vehicleType.${value}`)}
                                </option>
                            ))}
                        </select>
                    </Field>
                    {!search && (
                        <Field id="animal-budget" {...field('budget')} label="future.animals.budget">
                            <input
                                className="sg-input"
                                id="animal-budget"
                                {...field('budget')}
                                type="number"
                                min="0"
                                step=".01"
                            />
                        </Field>
                    )}
                </div>
                {!search && (
                    <>
                        <Field id="animal-comment" {...field('comment')} label="future.animals.comment">
                            <textarea
                                className="sg-textarea"
                                id="animal-comment"
                                {...field('comment')}
                                maxLength={1000}
                            />
                        </Field>
                        <PhotoPicker />
                    </>
                )}
                <div className="account-form__actions">
                    <button className="sg-btn sg-btn--primary" disabled>
                        {t(search ? 'search.submit' : 'future.animals.publish')}
                    </button>
                </div>
            </div>
        </form>
    );
}
