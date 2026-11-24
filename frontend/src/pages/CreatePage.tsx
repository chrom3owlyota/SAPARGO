import { DateInput, TimeInput } from '../components/DateInput';
import { CatalogLabel, CatalogSelect, useCatalog } from '../components/Catalog';
import { lazy, Suspense, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useDraft } from '../useDraft';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { bishkekDateTime, DateTime, Field, FormError, Icon, Money, State } from '../components/ui';
import { BackLink } from '../components/Back';
import { PlaceInput } from '../components/PlaceInput';
import { AnimalRecipientFields, useAnimalRecipient } from '../components/AnimalRecipient';
import { PhoneField, usePhone } from '../components/PhoneField';
import { VehicleArt } from '../components/VehicleArt';
import { PublicationInput } from '../publications/PublicationContactFields';
import {
    cargoVehicle,
    collectPublication,
    draftFromPublication,
    draftSeats,
    newDraft,
    prefillDraft,
    sizeError,
    sizeFields,
    sizeLabel,
    type PublicationDraft,
} from '../publications/draft';
import type { Publication, PublicationType } from '../types';
import { FormProgress } from '../components/FormProgress';
import { TripCapabilities } from '../components/TripCapabilities';
import { PhotoPicker } from '../components/PhotoPicker';
import { Photos, uploadPhotos, type PhotoOwner } from '../components/Photos';
import { MapBoundary } from '../components/MapBoundary';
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
    const { account, role, isAdmin, setRole } = useSession();
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const type = params.get('type') as PublicationType | null;
    const editId = params.get('edit');
    const repeatId = params.get('repeat');
    const sourceId = editId || repeatId;
    const sourceSearch = params.get('fromSearch') || params.get('backSearch');
    const back = sourceSearch
        ? '/?' + new URLSearchParams(sourceSearch).toString()
        : params.get('back') === 'home'
          ? '/'
          : sourceId && type
            ? `/details.html?type=${type}&id=${encodeURIComponent(sourceId)}`
            : '/create.html';
    const choices: PublicationType[] =
        role === 'driver' ? ['trip', 'free-transport'] : ['ride', 'parcel', 'cargo', 'animals'];
    if (!account) return null;
    const known = type && type in endpoints;
    return (
        <div className="sg-page">
            <div className="sg-container create">
                <div className="create-page__head">
                    {type && (
                        <BackLink
                            className="sg-btn sg-btn--soft create-back"
                            to={back}
                            desktopArrowSize={24}
                        />
                    )}
                    <h1>
                        {t(
                            known && editId
                                ? 'create.edit.title'
                                : known && repeatId
                                  ? 'create.repeat.title'
                                  : known
                                    ? `create.${type}.title`
                                    : 'create.choose.title',
                        )}
                    </h1>
                    <p className="sg-muted">
                        {t(
                            known && editId
                                ? 'create.edit.lead'
                                : known && repeatId
                                  ? 'create.repeat.lead'
                                  : known
                                    ? `create.${type}.lead`
                                    : `create.choose.${role}Lead`,
                        )}
                    </p>
                </div>
                {!known ? (
                    <div className="create-chooser">
                        {choices.map((value) => (
                            <button
                                className="create-choice"
                                key={value}
                                onClick={() => setParams({ type: value, back: 'create' })}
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
                        {isAdmin ? null : account.vehicle ? (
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
                ) : sourceId ? (
                    <SourcedForm
                        key={`${account.id}:${type}:${sourceId}`}
                        type={type}
                        id={sourceId}
                        mode={editId ? 'edit' : 'repeat'}
                    />
                ) : (
                    <PublicationForm key={`${account.id}:${type}`} type={type} />
                )}
            </div>
        </div>
    );
}
type FormSource = { mode: 'edit' | 'repeat'; id: string; initial: Partial<PublicationDraft> };
function SourcedForm({ type, id, mode }: { type: PublicationType; id: string; mode: FormSource['mode'] }) {
    const { account } = useSession();
    const result = useQuery({
        queryKey: ['publication', type, id],
        queryFn: ({ signal }) =>
            request<Publication>(`/api/${endpoints[type]}/${encodeURIComponent(id)}`, { signal }),
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    const item = result.data;
    const author =
        'driver' in item
            ? item.driver
            : 'client' in item
              ? item.client
              : 'sender' in item
                ? item.sender
                : item.passenger;
    if (author.id !== account?.id) return <State state="error" title="errors.forbidden" />;
    return (
        <PublicationForm
            type={type}
            source={{ mode, id, initial: draftFromPublication(type, item, mode === 'edit') }}
        />
    );
}
function PublicationForm({ type, source }: { type: PublicationType; source?: FormSource }) {
    const editing = source?.mode === 'edit';
    const { account } = useSession();
    const { t } = useLanguage();
    const navigate = useNavigate();
    const client = useQueryClient();
    const phone = usePhone();
    const recipient = useAnimalRecipient();
    const catalog = useCatalog(
        type === 'animals' ? 'ANIMAL_TYPE' : 'PARCEL_CATEGORY',
        type === 'animals' || type === 'parcel',
    );
    const [draft, setDraft, clearDraft] = useDraft(
        `sapargo.publicationDraft.${account?.id}.${type}${source ? `.${source.mode}.${source.id}` : ''}`,
        () => ({
            ...newDraft(),
            contactMethod: type === 'ride' ? '' : 'CALL',
            telegramContact: source ? '' : (account?.phone ?? ''),
            ...source?.initial,
        }),
    );
    const [params, setParams] = useSearchParams();
    useEffect(() => {
        const source = params.get('fromSearch');
        if (!source) return;
        const prefill = prefillDraft(type, new URLSearchParams(source));
        if (prefill) setDraft((previous) => (previous.createdId ? previous : { ...previous, ...prefill }));
        setParams({ type, backSearch: source }, { replace: true });
    }, [params, setParams, setDraft, type]);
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
    const cargoTrip = type === 'trip' && cargoVehicle(account?.vehicle?.type);
    const seats = draftSeats(draft, account);
    const steps = [
        type === 'parcel' ? 'create.sections.date' : 'create.sections.routeTime',
        'create.steps.details',
        'create.sections.priceContact',
        'create.steps.review',
    ];
    const formId = `${type}-form`;
    const focusInvalid = () =>
        requestAnimationFrame(() => {
            const field = document
                .getElementById(formId)
                ?.querySelector<HTMLElement>('.has-error input, .has-error select, .has-error textarea');
            field?.focus();
        });
    const update = <K extends keyof PublicationDraft>(name: K, value: PublicationDraft[K]) =>
        setDraft((previous) => ({ ...previous, [name]: value }));
    function fieldError(name: keyof PublicationDraft, problem: string) {
        setErrors((previous) => {
            const next = { ...previous };
            if (problem) next[name] = problem;
            else delete next[name];
            return next;
        });
    }
    function publicationInput(name: 'animalCount' | 'telegramContact') {
        return (
            <PublicationInput
                name={name}
                value={draft[name]}
                error={errors[name]}
                onChange={(value) => {
                    update(name, value);
                    fieldError(name, '');
                }}
            />
        );
    }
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
                        value={String(draft[name] ?? '')}
                        maxLength={maxLength}
                        aria-invalid={!!errors[name]}
                        onChange={(event) => update(name, event.target.value)}
                    />
                ) : inputType === 'time' ? (
                    <TimeInput
                        id={id}
                        value={String(draft[name] ?? '')}
                        date={String(draft.date)}
                        error={errors[name]}
                        notPast
                        onChange={(value) => update(name, value)}
                    />
                ) : inputType === 'date' || inputType === 'datetime-local' ? (
                    <DateInput
                        id={id}
                        value={String(draft[name] ?? '')}
                        error={errors[name]}
                        required
                        onError={(problem) => fieldError(name, problem)}
                        withTime={inputType === 'datetime-local'}
                        notPast={name !== 'availableFrom'}
                        onChange={(value) => update(name, value)}
                    />
                ) : (
                    <input
                        className="sg-input"
                        id={id}
                        name={name}
                        type={inputType}
                        value={String(draft[name] ?? '')}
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
                    value={String(draft[name] ?? '')}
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
                onChange={(event) => {
                    const checked = event.target.checked;
                    setDraft((previous) => ({
                        ...previous,
                        [name]: checked,
                        ...(name === 'allowsParcels' && !checked ? { allowsSmallCargo: false } : {}),
                    }));
                    if (name === 'allowsParcels' && checked) {
                        setErrors((previous) => {
                            const next = { ...previous };
                            for (const field of ['onePassenger', 'offeredSeats']) {
                                if (next[field] === 'trip_needs_capability') delete next[field];
                            }
                            return next;
                        });
                    }
                }}
            />
            <span>{t(`fields.${name}`)}</span>
        </label>
    );
    const section = (title: string, children: ReactNode) => (
        <section className="sg-card create-section" data-form-step aria-labelledby={`${type}-${title}-title`}>
            <h2 className="create-section__title" id={`${type}-${title}-title`}>
                {t(title)}
            </h2>
            {children}
        </section>
    );
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current || !account) return;
        const result = createdId ? { body: {}, errors: {} } : collectPublication(type, draft, account);
        if (!createdId && (type === 'animals' || type === 'parcel')) {
            const name = type === 'animals' ? 'animalType' : 'category';
            if (!catalog.data?.some((item) => item.code === draft[name]))
                result.errors[name] = 'catalog_inactive';
        }
        if (!createdId && !editing && type === 'animals') {
            const collected = recipient.collect();
            Object.assign(result.errors, collected.errors);
            Object.assign(result.body, { recipient: collected.body });
        }
        const phoneValid = createdId ? true : phone.validate();
        setErrors(result.errors);
        setError(undefined);
        if (Object.keys(result.errors).length || !phoneValid) {
            setError(new ApiError(400, 'validation_failed', result.errors));
            focusInvalid();
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            if (!createdId) await phone.save();
            const created = createdId
                ? { id: createdId }
                : editing
                  ? await request<{ id: string }>(
                        `/api/${endpoints[type]}/${encodeURIComponent(source.id)}`,
                        {
                            method: 'PUT',
                            body: result.body,
                        },
                    )
                  : await request<{ id: string }>(`/api/${endpoints[type]}`, {
                        method: 'POST',
                        body: result.body,
                    });
            if (!createdId && !editing) update('createdId', created.id);
            if (photoOwner && !editing) await uploadPhotos(photoOwner, created.id, files);
            await client.invalidateQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' });
            clearDraft();
            navigate(`/details.html?type=${type}&id=${created.id}`, { replace: true });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) {
                setErrors(caught.fieldErrors);
                focusInvalid();
            }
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
                <FormError error={error} fieldErrors={errors} />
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
    const summary = (label: string, value: ReactNode) => (
        <div className="create-summary__row" key={label}>
            <dt>{t(label)}</dt>
            <dd>{value || t('create.review.notSet')}</dd>
        </div>
    );
    return (
        <div className="create-flow">
            <FormProgress formId={formId} steps={steps} />
            <form
                className="create-form"
                id={formId}
                onSubmit={submit}
                noValidate
                onKeyDown={(event) => {
                    if (
                        event.key === 'Enter' &&
                        event.target instanceof HTMLInputElement &&
                        !event.defaultPrevented
                    )
                        event.preventDefault();
                }}
            >
                {section(
                    steps[0],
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
                        <details
                            className="create-map-disclosure"
                            onToggle={(event) => setMapOpen(event.currentTarget.open)}
                        >
                            <summary>{t('map.title')}</summary>
                            {mapOpen && (
                                <MapBoundary>
                                    <Suspense fallback={<State />}>
                                        <RouteMap
                                            from={area ? null : draft.from.place}
                                            to={area ? null : draft.to.place}
                                            area={area ? draft.area.place : null}
                                        />
                                    </Suspense>
                                </MapBoundary>
                            )}
                        </details>
                    </>,
                )}
                {section(
                    steps[1],
                    <>
                        {(type === 'trip' || free) && account?.vehicle && (
                            <div className="create-vehicle">
                                <VehicleArt type={account.vehicle.type} />
                                <strong>
                                    {account.vehicle.brand} {account.vehicle.model}
                                </strong>
                            </div>
                        )}
                        {type === 'trip' && (
                            <>
                                {cargoTrip ? (
                                    <Field
                                        id={`${type}-onePassenger`}
                                        name="onePassenger"
                                        label="fields.passengerSeat"
                                        error={errors.onePassenger || errors.offeredSeats}
                                        hint={
                                            account?.vehicle?.passengerCapacity
                                                ? 'fields.onePassengerHint'
                                                : 'fields.onePassengerNoSeats'
                                        }
                                    >
                                        <label className="sg-check">
                                            <input
                                                id={`${type}-onePassenger`}
                                                type="checkbox"
                                                name="onePassenger"
                                                checked={draft.onePassenger}
                                                aria-invalid={!!(errors.onePassenger || errors.offeredSeats)}
                                                onChange={(event) => {
                                                    update('onePassenger', event.target.checked);
                                                    setErrors((previous) => {
                                                        const next = { ...previous };
                                                        delete next.onePassenger;
                                                        delete next.offeredSeats;
                                                        return next;
                                                    });
                                                }}
                                            />
                                            <span>{t('fields.onePassenger')}</span>
                                        </label>
                                    </Field>
                                ) : (
                                    field('offeredSeats', 'fields.offeredSeats', 'number')
                                )}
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
                            </>
                        )}
                        {(type === 'ride' || type === 'parcel') && (
                            <Field
                                id={`${type}-vehicleType`}
                                name="vehicleType"
                                label="fields.preferredVehicleType"
                                error={errors.vehicleType}
                            >
                                <select
                                    id={`${type}-vehicleType`}
                                    className="sg-select"
                                    value={draft.vehicleType}
                                    onChange={(event) => update('vehicleType', event.target.value)}
                                >
                                    <option value="">{t('search.anyTripVehicle')}</option>
                                    {['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'].map((value) => (
                                        <option key={value} value={value}>
                                            {t(`vehicleType.${value}`)}
                                        </option>
                                    ))}
                                </select>
                            </Field>
                        )}
                        {type === 'animals' && (
                            <div className="sg-form-grid sg-form-grid--2">
                                <CatalogSelect
                                    kind="ANIMAL_TYPE"
                                    id={`${type}-animalType`}
                                    name="animalType"
                                    label="future.animals.type"
                                    value={draft.animalType}
                                    error={errors.animalType}
                                    onChange={(value) => update('animalType', value)}
                                />
                                {publicationInput('animalCount')}
                                {select(
                                    'vehicleType',
                                    'vehicle.fields.type',
                                    ['PORTER', 'GAZELLE', 'TRUCK'],
                                    'vehicleType',
                                    true,
                                )}
                            </div>
                        )}
                        {type === 'cargo' && (
                            <>
                                <div className="sg-form-grid sg-form-grid--2">
                                    {select(
                                        'vehicleType',
                                        'vehicle.fields.type',
                                        ['PORTER', 'GAZELLE', 'TRUCK'],
                                        'vehicleType',
                                        true,
                                    )}
                                    {field('cargoType', 'fields.cargoType', 'text', 200)}
                                    {field('weightKg', 'fields.weightKg', 'number')}
                                </div>
                                <fieldset className="create-size">
                                    <legend className="sg-label">{t('fields.cargoSize')}</legend>
                                    <div className="sg-form-grid sg-form-grid--3">
                                        {sizeFields.map((name) => (
                                            <Field
                                                key={name}
                                                id={`${type}-${name}`}
                                                name={name}
                                                label={`fields.${name}`}
                                                error={errors[name]}
                                            >
                                                <input
                                                    className="sg-input"
                                                    id={`${type}-${name}`}
                                                    name={name}
                                                    inputMode="decimal"
                                                    autoComplete="off"
                                                    maxLength={6}
                                                    placeholder="0,00"
                                                    value={draft[name]}
                                                    aria-invalid={!!errors[name]}
                                                    onChange={(event) => update(name, event.target.value)}
                                                    onBlur={() => {
                                                        fieldError(
                                                            name,
                                                            draft[name] ? sizeError(draft[name]) : '',
                                                        );
                                                    }}
                                                />
                                            </Field>
                                        ))}
                                    </div>
                                    <p className="sg-hint">{t('fields.cargoSizeHint')}</p>
                                    {draft.dimensions && (
                                        <p className="sg-hint">
                                            {t('fields.previousCargoSize')} {draft.dimensions}
                                        </p>
                                    )}
                                </fieldset>
                                <label className="sg-check create-switch">
                                    <input
                                        type="checkbox"
                                        role="switch"
                                        name="needsLoaders"
                                        checked={Number(draft.loaders) > 0}
                                        onChange={(event) =>
                                            update('loaders', event.target.checked ? '1' : '0')
                                        }
                                    />
                                    <span>
                                        <strong>{t('fields.needsLoaders')}</strong>
                                        <small className="sg-hint">{t('fields.needsLoadersHint')}</small>
                                    </span>
                                </label>
                            </>
                        )}
                        {type === 'parcel' && (
                            <>
                                <div className="sg-form-grid sg-form-grid--2">
                                    <CatalogSelect
                                        kind="PARCEL_CATEGORY"
                                        id={`${type}-category`}
                                        name="category"
                                        label="fields.parcelCategory"
                                        value={draft.category}
                                        error={errors.category}
                                        onChange={(value) => update('category', value)}
                                    />
                                    {field('weightKg', 'fields.weightKg', 'number')}
                                </div>
                                {field('description', 'fields.parcelDescription', 'textarea', 1000)}
                                {field('dimensions', 'fields.parcelDimensions', 'text', 200)}
                            </>
                        )}
                        {type === 'ride' && (
                            <>
                                {field('passengers', 'fields.passengers', 'number')}
                                {check('baggage')}
                            </>
                        )}
                        {type !== 'parcel' &&
                            field(
                                free ? 'conditions' : 'comment',
                                free ? 'freeTransport.conditions' : 'fields.comment',
                                'textarea',
                                1000,
                            )}
                        {photoOwner && !editing && (
                            <div className="create-photo-fields">
                                <PhotoPicker onChange={setFiles} disabled={busy} />
                            </div>
                        )}
                    </>,
                )}
                {section(
                    steps[2],
                    <>
                        {type === 'trip' &&
                            seats > 0 &&
                            field('pricePerPassenger', 'fields.pricePerPassenger', 'number')}
                        {type === 'trip' && draft.allowsParcels && (
                            <>
                                {field('parcelPrice', 'fields.parcelPrice', 'number')}
                                <p className="sg-hint">{t('fields.parcelPriceHint')}</p>
                            </>
                        )}
                        {(type === 'cargo' || type === 'animals' || type === 'parcel') &&
                            field('budget', 'fields.budget', 'number')}
                        {type === 'ride' && field('desiredPrice', 'fields.desiredPrice', 'number')}
                        {free && (
                            <>
                                {select(
                                    'priceUnit',
                                    'freeTransport.priceUnit',
                                    ['PER_TRIP', 'PER_HOUR', 'NEGOTIABLE'],
                                    'freeTransport.priceUnits',
                                )}
                                {draft.priceUnit !== 'NEGOTIABLE' &&
                                    field('price', 'freeTransport.price', 'number')}
                            </>
                        )}
                        {type === 'animals' && !editing && (
                            <AnimalRecipientFields
                                recipient={recipient}
                                errors={errors}
                                setErrors={setErrors}
                            />
                        )}
                        {select(
                            'contactMethod',
                            'fields.contactMethod',
                            ['CALL', 'WHATSAPP', 'TELEGRAM'],
                            'contactMethod',
                            true,
                        )}
                        {draft.contactMethod === 'TELEGRAM' && publicationInput('telegramContact')}
                        {phone.required ? (
                            <PhoneField phone={phone} />
                        ) : (
                            <div className="create-saved-phone">
                                <span className="sg-label">{t('fields.phone')}</span>
                                <p>{account?.phone}</p>
                            </div>
                        )}
                    </>,
                )}
                {section(
                    steps[3],
                    <>
                        <span className="sg-chip">{t(`orders.types.${type}`)}</span>
                        <dl className="create-summary">
                            {area ? (
                                summary('freeTransport.area', draft.area.text)
                            ) : (
                                <>
                                    {summary('search.from', draft.from.text)}
                                    {summary('search.to', draft.to.text)}
                                </>
                            )}
                            {free ? (
                                <>
                                    {summary(
                                        'freeTransport.availableFrom',
                                        draft.availableFrom && (
                                            <DateTime value={bishkekDateTime(draft.availableFrom)} />
                                        ),
                                    )}
                                    {summary(
                                        'freeTransport.availableUntil',
                                        draft.availableUntil && (
                                            <DateTime value={bishkekDateTime(draft.availableUntil)} />
                                        ),
                                    )}
                                </>
                            ) : (
                                <>
                                    {summary(
                                        'fields.date',
                                        draft.date && <DateTime value={draft.date} dateOnly />,
                                    )}
                                    {type !== 'parcel' && summary('fields.departureTime', draft.time)}
                                </>
                            )}
                            {type === 'trip' && (
                                <>
                                    {summary(
                                        'freeTransport.vehicle',
                                        account?.vehicle &&
                                            `${account.vehicle.brand} ${account.vehicle.model}`,
                                    )}
                                    {cargoTrip
                                        ? summary(
                                              'fields.onePassenger',
                                              t(draft.onePassenger ? 'common.yes' : 'common.no'),
                                          )
                                        : summary('fields.offeredSeats', draft.offeredSeats)}
                                    {draft.allowsPickupAtAddress &&
                                        summary('fields.pickupArea', draft.pickupArea)}
                                </>
                            )}
                            {type === 'animals' && (
                                <>
                                    {summary(
                                        'future.animals.type',
                                        draft.animalType && (
                                            <CatalogLabel kind="ANIMAL_TYPE" code={draft.animalType} />
                                        ),
                                    )}
                                    {summary('future.animals.count', draft.animalCount)}
                                </>
                            )}
                            {(type === 'cargo' ||
                                type === 'animals' ||
                                ((type === 'ride' || type === 'parcel') && draft.vehicleType)) &&
                                summary(
                                    'vehicle.fields.type',
                                    draft.vehicleType && t(`vehicleType.${draft.vehicleType}`),
                                )}
                            {type === 'cargo' && (
                                <>
                                    {summary('fields.cargoType', draft.cargoType)}
                                    {summary('fields.cargoSize', sizeLabel(draft))}
                                    {summary(
                                        'fields.needsLoaders',
                                        t(Number(draft.loaders) > 0 ? 'common.yes' : 'common.no'),
                                    )}
                                </>
                            )}
                            {(type === 'cargo' || type === 'parcel') &&
                                summary('fields.weightKg', draft.weightKg)}
                            {type === 'parcel' &&
                                draft.dimensions &&
                                summary('fields.parcelDimensions', draft.dimensions)}
                            {type === 'parcel' && (
                                <>
                                    {summary(
                                        'fields.parcelCategory',
                                        draft.category && (
                                            <CatalogLabel kind="PARCEL_CATEGORY" code={draft.category} />
                                        ),
                                    )}
                                    {summary('fields.parcelDescription', draft.description)}
                                </>
                            )}
                            {type === 'ride' && (
                                <>
                                    {summary('fields.passengers', draft.passengers)}
                                    {summary('fields.baggage', t(draft.baggage ? 'common.yes' : 'common.no'))}
                                </>
                            )}
                            {!(type === 'trip' && seats === 0) &&
                                summary(
                                    free
                                        ? 'freeTransport.price'
                                        : type === 'trip'
                                          ? 'fields.pricePerPassenger'
                                          : type === 'ride'
                                            ? 'fields.desiredPrice'
                                            : 'fields.budget',
                                    free && draft.priceUnit === 'NEGOTIABLE' ? (
                                        t('freeTransport.priceUnits.NEGOTIABLE')
                                    ) : price ? (
                                        <Money value={price} />
                                    ) : null,
                                )}
                            {type === 'trip' &&
                                draft.allowsParcels &&
                                draft.parcelPrice &&
                                summary('fields.parcelPrice', <Money value={draft.parcelPrice} />)}
                            {free &&
                                summary(
                                    'freeTransport.priceUnit',
                                    t(`freeTransport.priceUnits.${draft.priceUnit}`),
                                )}
                            {draft.contactMethod &&
                                summary('fields.contactMethod', t(`contactMethod.${draft.contactMethod}`))}
                            {draft.contactMethod === 'TELEGRAM' &&
                                summary('fields.telegramContact', draft.telegramContact)}
                            {summary('fields.phone', account?.phone || phone.phone)}
                            {type === 'animals' && !editing && (
                                <>
                                    {summary(
                                        'animalRecipient.who',
                                        t(
                                            recipient.type === 'SENDER'
                                                ? 'animalRecipient.sender'
                                                : 'animalRecipient.other',
                                        ),
                                    )}
                                    {recipient.type === 'OTHER' && (
                                        <>
                                            {summary('animalRecipient.name', recipient.name)}
                                            {summary('animalRecipient.phone', recipient.phone.phone)}
                                        </>
                                    )}
                                    {recipient.handoverComment &&
                                        summary('animalRecipient.comment', recipient.handoverComment)}
                                </>
                            )}
                            {draft.comment && type !== 'parcel' && summary('fields.comment', draft.comment)}
                            {free &&
                                draft.conditions &&
                                summary('freeTransport.conditions', draft.conditions)}
                            {photoOwner &&
                                !editing &&
                                summary(
                                    'photos.title',
                                    t('create.review.photoCount', { count: files.length }),
                                )}
                        </dl>
                        {type === 'trip' && <TripCapabilities trip={draft} />}
                        <p className="sg-hint">{t('create.review.hint')}</p>
                        <FormError error={error} fieldErrors={errors} />
                        <button
                            type="submit"
                            className="sg-btn sg-btn--primary sg-btn--block"
                            disabled={busy}
                            aria-busy={busy}
                        >
                            {t(
                                editing
                                    ? 'create.edit.submit'
                                    : free
                                      ? 'freeTransport.publish'
                                      : `create.${type}.submit`,
                            )}
                        </button>
                    </>,
                )}
            </form>
        </div>
    );
}
