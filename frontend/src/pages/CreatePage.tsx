import { DateInput } from '../components/DateInput';
import { lazy, Suspense, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { useDraft } from '../useDraft';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { DateTime, Field, FormError, Icon, Money, RouteTitle, State } from '../components/ui';
import { PlaceInput } from '../components/PlaceInput';
import { PhoneField, usePhone } from '../components/PhoneField';
import { VehicleArt } from '../components/VehicleArt';
import { collectPublication, newDraft, type PublicationDraft } from '../publications/draft';
import type { PublicationType } from '../types';
import { PhotoPicker } from '../components/PhotoPicker';
import { Photos, uploadPhotos, type PhotoOwner } from '../components/Photos';

const RouteMap = lazy(() =>
    import('../components/RouteMap').then((module) => ({ default: module.RouteMap })),
);
const endpoints: Record<PublicationType, string> = {
    trip: 'trips',
    cargo: 'cargo-requests',
    animals: 'animal-requests',
    parcel: 'parcel-orders',
    ride: 'ride-requests',
    'free-transport': 'free-transports',
};
export default function CreatePage() {
    const { account, role, setRole } = useSession();
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const type = params.get('type') as PublicationType | null;
    const choices: PublicationType[] =
        role === 'driver' ? ['trip', 'free-transport'] : ['ride', 'parcel', 'cargo', 'animals'];
    if (!account) return null;
    const known = type && type in endpoints;
    return (
        <div className="sg-page">
            <div className="sg-container create">
                <div className="create-page__head">
                    {type && (
                        <button className="sg-inline-action" onClick={() => setParams({})}>
                            <Icon name="arrow-left" />
                            {t('common.back')}
                        </button>
                    )}
                    <h1>{t(known ? `create.${type}.title` : 'create.choose.title')}</h1>
                    <p className="sg-muted">
                        {t(known ? `create.${type}.lead` : `create.choose.${role}Lead`)}
                    </p>
                </div>
                {!known ? (
                    <div className="create-chooser">
                        {choices.map((value) => (
                            <button
                                className="create-choice"
                                key={value}
                                onClick={() => setParams({ type: value })}
                            >
                                <span className="create-choice__icon">
                                    <Icon
                                        name={
                                            value === 'parcel'
                                                ? 'package'
                                                : value === 'cargo' || value === 'free-transport'
                                                  ? 'truck'
                                                  : 'car'
                                        }
                                    />
                                </span>
                                <span className="create-choice__text">
                                    <strong>{t(`create.choose.${value}`)}</strong>
                                    <span>{t(`create.choose.${value}Hint`)}</span>
                                </span>
                                <Icon name="chevron-right" />
                            </button>
                        ))}
                    </div>
                ) : !choices.includes(type) ? (
                    <State
                        state="empty"
                        title={
                            type === 'trip' || type === 'free-transport'
                                ? 'profileUi.becomeDriver'
                                : 'dashboard.context.client'
                        }
                    >
                        {account.vehicle ? (
                            <button
                                className="sg-btn sg-btn--primary"
                                onClick={() => setRole(role === 'client' ? 'driver' : 'client')}
                            >
                                {t(`shell.${role === 'client' ? 'driver' : 'client'}`)}
                            </button>
                        ) : (
                            <Link className="sg-btn sg-btn--primary" to="/profile.html#vehicle">
                                {t('profileUi.becomeDriver')}
                            </Link>
                        )}
                    </State>
                ) : (
                    <PublicationForm key={`${account.id}:${type}`} type={type} />
                )}
            </div>
        </div>
    );
}
function PublicationForm({ type }: { type: PublicationType }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const navigate = useNavigate();
    const client = useQueryClient();
    const phone = usePhone();
    const [draft, setDraft, clearDraft] = useDraft(
        `sapargo.publicationDraft.${account?.id}.${type}`,
        newDraft,
    );
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const [mapOpen, setMapOpen] = useState(false);
    const lock = useRef(false);
    const [files, setFiles] = useState<File[]>([]);
    const createdId = draft.createdId;
    const photoOwner: PhotoOwner | undefined =
        type === 'cargo' || type === 'animals'
            ? 'CARGO_REQUEST'
            : type === 'parcel'
              ? 'PARCEL_ORDER'
              : undefined;
    const free = type === 'free-transport';
    const area = free && draft.mode === 'AREA';
    const update = <K extends keyof PublicationDraft>(name: K, value: PublicationDraft[K]) =>
        setDraft((previous) => ({ ...previous, [name]: value }));
    function field(
        name: keyof PublicationDraft,
        label = `fields.${name}`,
        inputType = 'text',
        maxLength?: number,
    ) {
        const id = `${type}-${name}`;
        return (
            <Field id={id} name={name} label={label} error={errors[name]}>
                {inputType === 'textarea' ? (
                    <textarea
                        className="sg-textarea"
                        id={id}
                        name={name}
                        value={String(draft[name])}
                        maxLength={maxLength}
                        aria-invalid={!!errors[name]}
                        onChange={(event) => update(name, event.target.value)}
                    />
                ) : inputType === 'date' || inputType === 'datetime-local' ? (
                    <DateInput
                        id={id}
                        value={String(draft[name])}
                        error={errors[name]}
                        withTime={inputType === 'datetime-local'}
                        onChange={(value) => update(name, value)}
                    />
                ) : (
                    <input
                        className="sg-input"
                        id={id}
                        name={name}
                        type={inputType}
                        value={String(draft[name])}
                        step={inputType === 'number' ? 'any' : undefined}
                        min={inputType === 'number' ? '0' : undefined}
                        maxLength={maxLength}
                        aria-invalid={!!errors[name]}
                        onChange={(event) => update(name, event.target.value)}
                    />
                )}
            </Field>
        );
    }
    function select(
        name: keyof PublicationDraft,
        label: string,
        options: string[],
        prefix: string,
        blank = false,
    ) {
        return (
            <Field id={`${type}-${name}`} name={name} label={label} error={errors[name]}>
                <select
                    className="sg-select"
                    id={`${type}-${name}`}
                    value={String(draft[name])}
                    onChange={(event) => update(name, event.target.value)}
                >
                    {blank && <option value="">{t('common.choose')}</option>}
                    {options.map((value) => (
                        <option value={value} key={value}>
                            {prefix ? t(`${prefix}.${value}`) : value}
                        </option>
                    ))}
                </select>
            </Field>
        );
    }
    const check = (
        name: 'allowsParcels' | 'allowsBaggage' | 'allowsSmallCargo' | 'allowsPickupAtAddress' | 'baggage',
    ) => (
        <label key={name} className="sg-check">
            <input
                type="checkbox"
                name={name}
                checked={draft[name]}
                disabled={name === 'allowsSmallCargo' && !draft.allowsParcels}
                onChange={(event) =>
                    setDraft((previous) => ({
                        ...previous,
                        [name]: event.target.checked,
                        ...(name === 'allowsParcels' && !event.target.checked
                            ? { allowsSmallCargo: false }
                            : {}),
                    }))
                }
            />
            <span>{t(`fields.${name}`)}</span>
        </label>
    );
    const section = (title: string, children: ReactNode) => (
        <section className="sg-card create-section">
            <h2 className="create-section__title">{t(title)}</h2>
            {children}
        </section>
    );
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current || !account) return;
        const result = createdId ? { body: {}, errors: {} } : collectPublication(type, draft, account);
        const phoneValid = createdId ? true : phone.validate();
        setErrors(result.errors);
        setError(undefined);
        if (Object.keys(result.errors).length || !phoneValid) {
            document.getElementById(`${type}-${Object.keys(result.errors)[0]}`)?.focus();
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            if (!createdId) await phone.save();
            const created = createdId
                ? { id: createdId }
                : await request<{ id: string }>(`/api/${endpoints[type]}`, {
                      method: 'POST',
                      body: result.body,
                  });
            if (!createdId) update('createdId', created.id);
            if (photoOwner) await uploadPhotos(photoOwner, created.id, files);
            await client.invalidateQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' });
            clearDraft();
            navigate(`/details.html?type=${type}&id=${created.id}`, { replace: true });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    const price = free
        ? draft.priceUnit === 'NEGOTIABLE'
            ? null
            : draft.price
        : type === 'trip'
          ? draft.pricePerPassenger
          : type === 'ride'
            ? draft.desiredPrice
            : draft.budget;
    if (createdId)
        return (
            <section className="sg-card integration-card">
                <p role="status">{t('photos.created')}</p>
                <FormError error={error} />
                {busy ? (
                    <State />
                ) : (
                    photoOwner && <Photos ownerType={photoOwner} ownerId={createdId} editable />
                )}
                <Link
                    className="sg-btn sg-btn--primary"
                    to={`/details.html?type=${type}&id=${createdId}`}
                    onClick={clearDraft}
                >
                    {t('my.open')}
                </Link>
            </section>
        );
    return (
        <div className="create-layout">
            <form className="create-form" id={`${type}-form`} onSubmit={submit} noValidate>
                <FormError error={error} />
                {section(
                    'create.sections.route',
                    <>
                        {free &&
                            select('mode', 'freeTransport.mode', ['ROUTE', 'AREA'], 'freeTransport.modes')}
                        <div className="sg-form-grid sg-form-grid--2">
                            {(area ? (['area'] as const) : (['from', 'to'] as const)).map((name) => (
                                <Field
                                    key={name}
                                    id={`${type}-${name}`}
                                    name={name}
                                    label={name === 'area' ? 'freeTransport.area' : `search.${name}`}
                                    error={errors[name]}
                                >
                                    <PlaceInput
                                        id={`${type}-${name}`}
                                        value={draft[name]}
                                        onChange={(value) => update(name, value)}
                                        error={errors[name]}
                                    />
                                </Field>
                            ))}
                        </div>
                        <details
                            className="create-map-disclosure"
                            onToggle={(event) => setMapOpen(event.currentTarget.open)}
                        >
                            <summary>{t('map.title')}</summary>
                            {mapOpen && (
                                <Suspense fallback={<State />}>
                                    <RouteMap
                                        from={area ? null : draft.from.place}
                                        to={area ? null : draft.to.place}
                                        area={area ? draft.area.place : null}
                                    />
                                </Suspense>
                            )}
                        </details>
                    </>,
                )}
                {section(
                    'create.sections.datetime',
                    <>
                        <div className="sg-form-grid sg-form-grid--2">
                            {free ? (
                                <>
                                    {field('availableFrom', 'freeTransport.availableFrom', 'datetime-local')}
                                    {field(
                                        'availableUntil',
                                        'freeTransport.availableUntil',
                                        'datetime-local',
                                    )}
                                </>
                            ) : (
                                <>
                                    {field('date', 'fields.date', 'date')}
                                    {type !== 'parcel' && field('time', 'fields.departureTime', 'time')}
                                </>
                            )}
                        </div>
                        {free && <p className="sg-hint">{t('freeTransport.timeHint')}</p>}
                    </>,
                )}
                {type === 'trip' && (
                    <>
                        {section(
                            'create.sections.vehicleSeats',
                            <>
                                {account?.vehicle && (
                                    <div className="create-vehicle">
                                        <VehicleArt type={account.vehicle.type} />
                                        <strong>
                                            {account.vehicle.brand} {account.vehicle.model}
                                        </strong>
                                    </div>
                                )}
                                <div className="sg-form-grid sg-form-grid--2">
                                    {field('offeredSeats', 'fields.offeredSeats', 'number')}
                                    {Number(draft.offeredSeats) > 0 &&
                                        field('pricePerPassenger', 'fields.pricePerPassenger', 'number')}
                                </div>
                            </>,
                        )}
                        {section(
                            'create.sections.extras',
                            <>
                                <div className="create-checks">
                                    {(
                                        [
                                            'allowsParcels',
                                            'allowsBaggage',
                                            'allowsSmallCargo',
                                            'allowsPickupAtAddress',
                                        ] as const
                                    ).map(check)}
                                </div>
                                {draft.allowsPickupAtAddress &&
                                    field('pickupArea', 'fields.pickupArea', 'text', 200)}
                            </>,
                        )}
                    </>
                )}
                {type === 'animals' &&
                    section(
                        'create.animals.title',
                        <>
                            {select(
                                'animalType',
                                'future.animals.type',
                                ['HORSES', 'COWS', 'SHEEP', 'GOATS', 'OTHER'],
                                'animalType',
                                true,
                            )}
                            {field('animalCount', 'future.animals.count', 'number')}
                            {select(
                                'vehicleType',
                                'vehicle.fields.type',
                                ['PORTER', 'GAZELLE', 'TRUCK'],
                                'vehicleType',
                                true,
                            )}
                            {field('budget', 'fields.budget', 'number')}
                        </>,
                    )}
                {photoOwner && section('photos.title', <PhotoPicker onChange={setFiles} disabled={busy} />)}
                {type === 'cargo' &&
                    section(
                        'create.sections.cargo',
                        <>
                            {select(
                                'vehicleType',
                                'vehicle.fields.type',
                                ['PORTER', 'GAZELLE', 'TRUCK'],
                                'vehicleType',
                                true,
                            )}
                            {field('cargoType', 'fields.cargoType', 'text', 200)}
                            {field('weightKg', 'fields.weightKg', 'number')}
                            {field('dimensions', 'fields.dimensions', 'textarea', 1000)}
                            {select('loaders', 'fields.loaders', ['0', '1', '2', '3'], '')}
                            {field('budget', 'fields.budget', 'number')}
                        </>,
                    )}
                {type === 'parcel' &&
                    section(
                        'create.sections.cargo',
                        <>
                            {select(
                                'category',
                                'fields.parcelCategory',
                                ['DOCUMENTS', 'CLOTHES', 'PHONE', 'PARTS', 'BOX', 'FOOD', 'OTHER'],
                                'parcelCategory',
                                true,
                            )}
                            {field('description', 'fields.parcelDescription', 'textarea', 1000)}
                            {field('weightKg', 'fields.weightKg', 'number')}
                            {field('dimensions', 'fields.parcelDimensions', 'text', 200)}
                            {field('budget', 'fields.budget', 'number')}
                        </>,
                    )}
                {type === 'ride' && (
                    <>
                        {section(
                            'create.sections.ridePassengers',
                            <>
                                {field('passengers', 'fields.passengers', 'number')}
                                {check('baggage')}
                            </>,
                        )}
                        {section(
                            'create.sections.priceContact',
                            <>
                                {field('desiredPrice', 'fields.desiredPrice', 'number')}
                                {select(
                                    'contactMethod',
                                    'fields.contactMethod',
                                    ['CALL', 'WHATSAPP', 'TELEGRAM'],
                                    'contactMethod',
                                    true,
                                )}
                            </>,
                        )}
                    </>
                )}
                {free &&
                    section(
                        'freeTransport.price',
                        <>
                            {select(
                                'priceUnit',
                                'freeTransport.priceUnit',
                                ['PER_TRIP', 'PER_HOUR', 'NEGOTIABLE'],
                                'freeTransport.priceUnits',
                            )}
                            {draft.priceUnit !== 'NEGOTIABLE' &&
                                field('price', 'freeTransport.price', 'number')}
                        </>,
                    )}
                {type !== 'parcel' &&
                    section(
                        free ? 'freeTransport.conditions' : 'create.sections.comment',
                        field(
                            free ? 'conditions' : 'comment',
                            free ? 'freeTransport.conditions' : 'fields.comment',
                            'textarea',
                            1000,
                        ),
                    )}
                {phone.required && section('create.sections.phone', <PhoneField phone={phone} />)}
                <button
                    type="submit"
                    className="sg-btn sg-btn--primary sg-btn--block"
                    disabled={busy}
                    aria-busy={busy}
                >
                    {t(free ? 'freeTransport.publish' : `create.${type}.submit`)}
                </button>
            </form>
            <aside className="create-preview">
                <div className="sg-card create-preview__card">
                    <span className="sg-chip">{t(`orders.types.${type}`)}</span>
                    <h3 className="sg-route">
                        {area ? (
                            draft.area.text || '…'
                        ) : (
                            <RouteTitle
                                from={
                                    draft.from.place || {
                                        label: draft.from.text || '…',
                                        localityKey: '',
                                        localityName: '',
                                    }
                                }
                                to={
                                    draft.to.place || {
                                        label: draft.to.text || '…',
                                        localityKey: '',
                                        localityName: '',
                                    }
                                }
                            />
                        )}
                    </h3>
                    {draft.date && (
                        <p>
                            <DateTime value={draft.date} dateOnly />
                        </p>
                    )}
                    {price ? (
                        <strong>
                            <Money value={price} />
                        </strong>
                    ) : free && draft.priceUnit === 'NEGOTIABLE' ? (
                        <p>{t('freeTransport.priceUnits.NEGOTIABLE')}</p>
                    ) : null}
                    <p className="sg-muted">{t(`create.preview.${type}Note`)}</p>
                </div>
            </aside>
        </div>
    );
}
