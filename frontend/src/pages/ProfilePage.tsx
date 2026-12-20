import { formatPlate } from '../components/licensePlate';
import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Account, PublicProfile, VehicleType } from '../types';
import { Action, DateTime, Field, FormError, Icon } from '../components/ui';
import { CatalogLabel } from '../components/Catalog';
import { LanguageSwitch, LayoutSwitch } from '../components/Shell';
import { Photos, usePhotos } from '../components/Photos';
import { Avatar } from '../components/ui';
import { VehicleArt } from '../components/VehicleArt';
import { VehicleForm } from '../components/VehicleForm';
import { useColorName } from '../components/ColorSelect';
import { PhoneInput, usePhoneNumber } from '../components/PhoneField';
import { nameError, normalizeName } from '../accountRules';
import { AccountRulesNotice, useAccountRules } from '../components/AccountRulesFields';
import { PasswordSettings } from '../components/PasswordSettings';
import { usePublicProfileLink } from '../navigation/profileReturn';
import { VehicleRestrictionNotice } from '../components/VehicleRestrictionNotice';
import { notificationsLink } from '../navigation/notificationsReturn';
import { sectionLink } from '../navigation/sectionReturn';

function VehiclePicture({ id, type }: { id: string; type: VehicleType }) {
    const { t } = useLanguage();
    const photos = usePhotos('VEHICLE', id);
    const photo = photos.data?.[0];
    return photo ? (
        <img
            className="profile-vehicle__photo"
            src={`${photo.url}?v=${photos.dataUpdatedAt}`}
            alt={t('photos.image')}
        />
    ) : (
        <VehicleArt type={type} className="profile-vehicle__art" />
    );
}

function PersonalField({ name, account }: { name: 'name' | 'phone'; account: Account }) {
    const { t } = useLanguage();
    const { setAccount } = useSession();
    const [value, setValue] = useState(account[name] || '');
    const phoneInput = usePhoneNumber(account.phone || '');
    const rules = useAccountRules(name === 'name');
    const [busy, setBusy] = useState(false);
    const [fieldError, setFieldError] = useState('');
    const [error, setError] = useState<unknown>();
    const [saved, setSaved] = useState(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (busy || (name === 'name' && !rules.data)) return;
        const next = name === 'phone' ? phoneInput.phone : normalizeName(value);
        const invalid = name === 'phone' ? phoneInput.validationError() : nameError(value, rules.data!);
        setFieldError(invalid);
        setError(undefined);
        setSaved(false);
        if (invalid) return;
        setBusy(true);
        try {
            setAccount(
                await request<Account>(`/api/account/${name}`, {
                    method: 'PATCH',
                    body: name === 'phone' ? phoneInput.body : { name: next },
                }),
            );
            setValue(next);
            setSaved(true);
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError)
                setFieldError(caught.fieldErrors[name] || caught.fieldErrors.phoneCountry || '');
        } finally {
            setBusy(false);
        }
    }
    return (
        <form className="sg-form profile-form" id={`${name}-form`} noValidate onSubmit={submit}>
            <FormError error={error} />
            {name === 'name' && <AccountRulesNotice query={rules} />}
            {name === 'phone' ? (
                <PhoneInput
                    id="profile-phone-input"
                    phone={phoneInput}
                    error={fieldError}
                    onEdit={() => {
                        setSaved(false);
                        setFieldError('');
                    }}
                />
            ) : (
                <Field
                    id={`profile-${name}-input`}
                    name={name}
                    label={`fields.${name}`}
                    error={fieldError}
                    hint={rules.data ? 'accountRules.nameHint' : undefined}
                    params={rules.data ? { ...rules.data } : undefined}
                >
                    <input
                        className="sg-input"
                        id={`profile-${name}-input`}
                        autoComplete="name"
                        type="text"
                        aria-invalid={!!fieldError}
                        aria-describedby={
                            [
                                rules.data ? `profile-${name}-input-hint` : '',
                                fieldError ? `profile-${name}-input-error` : '',
                            ]
                                .filter(Boolean)
                                .join(' ') || undefined
                        }
                        value={value}
                        onChange={(event) => {
                            setValue(event.target.value);
                            setSaved(false);
                        }}
                    />
                </Field>
            )}
            <button
                type="submit"
                className="sg-btn sg-btn--outline"
                disabled={busy || (name === 'name' && !rules.data)}
            >
                {t(name === 'name' ? 'profile.saveName' : 'profile.savePhone')}
            </button>
            {saved && <p role="status">{t(`profile.${name}Saved`)}</p>}
        </form>
    );
}
export default function ProfilePage() {
    const { account, isAdmin, setRole, logout } = useSession();
    const { t } = useLanguage();
    const colorName = useColorName();
    const location = useLocation();
    const profileLink = usePublicProfileLink();
    const navigate = useNavigate();
    const [editing, setEditing] = useState(location.hash === '#vehicle' && !account?.vehicle);
    const [added, setAdded] = useState(false);
    const [photoOpen, setPhotoOpen] = useState(false);
    const rating = useQuery({
        queryKey: ['public-profile', account?.id],
        queryFn: ({ signal }) => request<PublicProfile>(`/api/users/${account!.id}`, { signal }),
        enabled: !!account && !isAdmin,
    });
    if (!account) return null;
    const vehicle = account.vehicle;
    const mainRole = isAdmin ? 'ADMIN' : account.roles.includes('DRIVER') ? 'DRIVER' : 'CLIENT';
    const publicUrl = profileLink(account.id);
    const menu = [
        [sectionLink('/?view=my', location), 'inbox', 'profileUi.myOrders'],
        [sectionLink('/complaints.html', location), 'inbox', 'complaints.mine'],
        ...(account.roles.includes('DRIVER')
            ? [[sectionLink('/balance.html', location), 'wallet', 'balance.title']]
            : []),
        [sectionLink('/favorites.html', location), 'heart', 'profileUi.favorites'],
        [`${publicUrl}#reviews`, 'star', 'publicProfile.reviewsTitle'],
        [notificationsLink(location).to, 'bell', 'profileUi.notifications'],
    ];
    return (
        <div className="sg-page">
            <div className={`sg-container profile${isAdmin ? ' profile--admin' : ''}`}>
                <h1 className="profile-page-heading">{t('nav.profile')}</h1>
                <section className="profile-identity profile-hero sg-card">
                    <div className="profile-hero__top">
                        <div className="profile-hero__avatar">
                            <Avatar name={account.name} userId={account.id} />
                            <button
                                type="button"
                                className="profile-hero__camera"
                                aria-label={t('profileUi.changePhoto')}
                                aria-expanded={photoOpen}
                                onClick={() => setPhotoOpen(!photoOpen)}
                            >
                                <Icon name="camera" size={16} />
                            </button>
                        </div>
                        <div className="profile-hero__who">
                            <h2 className="profile-hero__name">{account.name}</h2>
                            <span className="profile-hero__role">
                                <Icon name="shield" size={14} />
                                {t(`profileUi.roleBadge.${mainRole}`)}
                            </span>
                        </div>
                        {isAdmin ? (
                            <Link className="sg-btn profile-hero__admin" to="/admin.html">
                                <Icon name="shield" size={18} />
                                {t('profileUi.admin')}
                            </Link>
                        ) : (
                            <Link className="sg-btn profile-hero__public" to={publicUrl}>
                                <Icon name="eye" size={18} />
                                {t('profile.viewPublic')}
                            </Link>
                        )}
                    </div>
                    <ul className="profile-hero__facts">
                        <li className="profile-hero__email">
                            <Icon name="mail" size={16} />
                            <span>{account.email}</span>
                        </li>
                        {!isAdmin && (
                            <>
                                <li className="profile-hero__since">
                                    <Icon name="calendar" size={16} />
                                    {rating.isError ? (
                                        <span>{t('profileUi.sinceFailed')}</span>
                                    ) : (
                                        <span>
                                            {t('publicProfile.since')}{' '}
                                            {rating.data?.registeredAt ? (
                                                <DateTime value={rating.data.registeredAt} numeric />
                                            ) : (
                                                '…'
                                            )}
                                        </span>
                                    )}
                                </li>
                                <li className="profile-hero__reviews">
                                    {rating.isError ? (
                                        <button type="button" onClick={() => void rating.refetch()}>
                                            <Icon name="star" size={16} />
                                            <span>{t('profileUi.reviewsFailed')}</span>
                                        </button>
                                    ) : rating.isPending ? (
                                        <>
                                            <Icon name="star" size={16} />
                                            <span>{t('states.loading')}</span>
                                        </>
                                    ) : (
                                        <Link to={`${publicUrl}#reviews`}>
                                            {rating.data.rating == null && <Icon name="star" size={16} />}
                                            <span>
                                                {rating.data.rating != null
                                                    ? t('reviews.summary', {
                                                          average: rating.data.rating,
                                                          count: rating.data.reviewsCount,
                                                      })
                                                    : t('profileUi.noReviews')}
                                            </span>
                                            <Icon name="chevron-right" size={16} />
                                        </Link>
                                    )}
                                </li>
                            </>
                        )}
                    </ul>
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline profile-hero__photo-btn"
                        aria-expanded={photoOpen}
                        onClick={() => setPhotoOpen(!photoOpen)}
                    >
                        <Icon name="camera" size={18} />
                        {t('profileUi.profilePhoto')}
                    </button>
                    {photoOpen && (
                        <div className="profile-hero__photos profile-photo-preview__body">
                            <Photos ownerType="PROFILE" ownerId={account.id} editable />
                        </div>
                    )}
                </section>
                <div className="profile__grid">
                    {!isAdmin && (
                        <div className="profile__column">
                            <nav className="sg-card profile-menu" aria-label={t('profileUi.sections')}>
                                {menu.map(([to, icon, label]) => (
                                    <Link key={to} to={to} className="profile-menu__item">
                                        <span>
                                            <Icon name={icon} />
                                        </span>
                                        <span>{t(label)}</span>
                                        <span>
                                            <Icon name="chevron-right" />
                                        </span>
                                    </Link>
                                ))}
                            </nav>
                            <section className="sg-card profile-section profile-vehicle" id="vehicle">
                                <div className="profile-section__heading">
                                    <Icon name="car" />
                                    <h2>{t('profileUi.myVehicle')}</h2>
                                </div>
                                {editing ? (
                                    <VehicleForm
                                        onClose={() => setEditing(false)}
                                        onAdded={() => {
                                            setEditing(false);
                                            setAdded(true);
                                        }}
                                    />
                                ) : vehicle ? (
                                    <div id="vehicle-view">
                                        <VehiclePicture id={vehicle.id} type={vehicle.type} />
                                        <div className="profile-vehicle__name">
                                            {vehicle.brand} {vehicle.model}
                                            {account?.vehicleRestriction && (
                                                <span className="sg-status sg-status--danger">
                                                    {t('vehicleRestriction.badge')}
                                                </span>
                                            )}
                                        </div>
                                        <VehicleRestrictionNotice />
                                        <dl className="profile-info">
                                            {(
                                                [
                                                    'type',
                                                    'color',
                                                    'licensePlate',
                                                    'passengerCapacity',
                                                    'loadCapacityKg',
                                                    'bodyType',
                                                ] as const
                                            )
                                                .filter((name) => vehicle[name] != null)
                                                .map((name) => (
                                                    <div className="profile-info__row" key={name}>
                                                        <dt>{t(`vehicle.fields.${name}`)}</dt>
                                                        <dd>
                                                            {name === 'type' ? (
                                                                <CatalogLabel
                                                                    kind="VEHICLE_TYPE"
                                                                    code={vehicle.type}
                                                                />
                                                            ) : name === 'bodyType' ? (
                                                                t(`bodyType.${vehicle.bodyType}`)
                                                            ) : name === 'licensePlate' ? (
                                                                formatPlate(vehicle.licensePlate)
                                                            ) : name === 'color' ? (
                                                                colorName(vehicle.color)
                                                            ) : (
                                                                vehicle[name]
                                                            )}
                                                        </dd>
                                                    </div>
                                                ))}
                                        </dl>
                                        <div className="profile-animal-settings">
                                            <h3>{t('profileUi.vehicleAnimalTitle')}</h3>
                                            <p>
                                                <span
                                                    className={`sg-status sg-status--${vehicle.supportsAnimalTransport ? 'active' : 'muted'}`}
                                                >
                                                    {t(
                                                        vehicle.supportsAnimalTransport
                                                            ? 'profileUi.vehicleAnimalSuitable'
                                                            : 'profileUi.vehicleAnimalUnsupported',
                                                    )}
                                                </span>
                                            </p>
                                        </div>
                                        <button
                                            className="sg-btn sg-btn--outline"
                                            onClick={() => setEditing(true)}
                                        >
                                            {t('profile.editVehicle')}
                                        </button>
                                    </div>
                                ) : (
                                    <div id="vehicle-empty">
                                        <p className="sg-muted">{t('profileUi.becomeDriverText')}</p>
                                        <button
                                            className="sg-btn sg-btn--primary"
                                            onClick={() => setEditing(true)}
                                        >
                                            {t('profileUi.becomeDriver')}
                                        </button>
                                    </div>
                                )}
                                {added && (
                                    <div className="profile-driver-ready" role="status">
                                        <h3>{t('profileUi.driverReady')}</h3>
                                        <p>{t('profileUi.driverReadyText')}</p>
                                        <Link
                                            className="sg-btn sg-btn--primary"
                                            to="/"
                                            onClick={() => setRole('driver')}
                                        >
                                            {t('profileUi.openDriver')}
                                        </Link>
                                        <button
                                            className="sg-btn sg-btn--ghost"
                                            onClick={() => setAdded(false)}
                                        >
                                            {t('profileUi.stayHere')}
                                        </button>
                                    </div>
                                )}
                            </section>
                        </div>
                    )}
                    <div className="profile__column">
                        <details className="sg-card profile-details" id="personal-details">
                            <summary>
                                <Icon name="user" />
                                <span>{t('profile.dataTitle')}</span>
                                <Icon name="chevron-down" />
                            </summary>
                            <div className="profile-details__body">
                                <PersonalField name="name" account={account} />
                                <PersonalField name="phone" account={account} />
                                <dl className="profile-info">
                                    <div className="profile-info__row">
                                        <dt>{t('fields.email')}</dt>
                                        <dd>{account.email}</dd>
                                    </div>
                                </dl>
                            </div>
                        </details>
                        <details
                            className="sg-card profile-details"
                            id="settings"
                            open={location.hash === '#settings' || undefined}
                        >
                            <summary>
                                <Icon name="gear" />
                                <span>{t('profileUi.settings')}</span>
                                <Icon name="chevron-down" />
                            </summary>
                            <div className="profile-details__body">
                                <div className="profile-setting">
                                    <h3>{t('language.label')}</h3>
                                    <LanguageSwitch />
                                </div>
                                <div className="profile-setting">
                                    <h3>{t('layout.label')}</h3>
                                    <p className="sg-hint">{t('profileUi.layoutHint')}</p>
                                    <LayoutSwitch />
                                </div>
                            </div>
                        </details>
                        <PasswordSettings email={account.email} />
                        <Action
                            label="nav.logout"
                            variant="ghost"
                            className="profile-logout"
                            action={async () => {
                                await logout();
                                if (isAdmin) void navigate('/login.html', { replace: true });
                                else void navigate('/');
                            }}
                        />
                    </div>
                </div>
            </div>
        </div>
    );
}
