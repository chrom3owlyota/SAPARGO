import { ItemSizeFields } from '../components/ItemSizeFields';
import { dimensionsFrom, dimensionFields } from '../publications/itemSize';
import { DateInput, TimeInput } from '../components/DateInput';
import {
    CatalogLabel,
    CatalogSelect,
    passengerLimit,
    useCatalog,
    useCatalogLabel,
    useCatalogOptions,
} from '../components/Catalog';
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useDraft } from '../useDraft';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import {
    bishkekDateTime,
    DateTime,
    Field,
    FormError,
    Icon,
    Money,
    State,
    useDateTime,
} from '../components/ui';
import { useCreationBack } from '../navigation/creationReturn';
import { VehicleRestrictionNotice } from '../components/VehicleRestrictionNotice';
import { CreationFrame, useCreationMobile } from '../publications/CreationFrame';
import { PlaceInput, type PlaceValue } from '../components/PlaceInput';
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
    sizeLabel,
    type PublicationDraft,
} from '../publications/draft';
import type { AnimalRecipient, Publication, PublicationType } from '../types';
import { TripCapabilities } from '../components/TripCapabilities';
import { PhotoPicker } from '../components/PhotoPicker';
import { downloadPhotos, Photos, uploadPhotos, type PhotoOwner } from '../components/Photos';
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
    const location = useLocation();
    const type = params.get('type') as PublicationType | null;
    const goBack = useCreationBack();
    const editId = params.get('edit');
    const repeatId = params.get('repeat');
    const sourceId = editId || repeatId;
    const choices: PublicationType[] =
        role === 'driver' ? ['trip', 'free-transport'] : ['ride', 'parcel', 'cargo', 'animals'];
    if (!account) return null;
    const known = type && Object.hasOwn(endpoints, type);
    return (
        <div
            className={`sg-page creation-page${known && choices.includes(type) ? ' creation-page--form' : ''}`}
        >
            <div className="sg-container create">
                <div className="create-page__head">
                    <button type="button" className="sg-btn sg-btn--soft create-back" onClick={goBack}>
                        <Icon name="arrow-left" />
                        {t('common.back')}
                    </button>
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
                                onClick={() => {
                                    const next = new URLSearchParams(params);
                                    next.set('type', value);
                                    next.set('back', 'create');
                                    next.delete('edit');
                                    next.delete('repeat');
                                    setParams(next, {
                                        state: {
                                            creationChooser:
                                                location.pathname + location.search + location.hash,
                                        },
                                    });
                                }}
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
type FormSource = {
    mode: 'edit' | 'repeat';
    id: string;
    initial: Partial<PublicationDraft>;
    recipient?: AnimalRecipient;
    photos?: File[];
};
function sourcePhotoOwner(type: PublicationType): PhotoOwner | undefined {
    if (type === 'cargo' || type === 'animals') return 'CARGO_REQUEST';
    if (type === 'parcel') return 'PARCEL_ORDER';
    return undefined;
}
function SourcedForm({ type, id, mode }: { type: PublicationType; id: string; mode: FormSource['mode'] }) {
    const { account } = useSession();
    const result = useQuery({
        queryKey: ['publication', type, id],
        queryFn: ({ signal }) =>
            request<Publication>(`/api/${endpoints[type]}/${encodeURIComponent(id)}`, { signal }),
    });
    const hasRecipient = ['cargo', 'parcel', 'animals'].includes(type);
    const recipient = useQuery({
        queryKey: ['creation-recipient', account?.id, type, id],
        queryFn: () =>
            request<AnimalRecipient>(`/api/${endpoints[type]}/${encodeURIComponent(id)}/recipient`),
        enabled: hasRecipient,
        gcTime: 0,
    });
    const photoOwner = sourcePhotoOwner(type);
    const photos = useQuery({
        queryKey: ['creation-photos', account?.id, type, id],
        queryFn: ({ signal }) => downloadPhotos(photoOwner!, id, signal),
        enabled: mode === 'repeat' && !!photoOwner,
        gcTime: 0,
    });
    const usesTelegram =
        ['ride', 'cargo', 'animals'].includes(type) &&
        !!result.data &&
        'contactMethod' in result.data &&
        result.data.contactMethod === 'TELEGRAM';
    const telegram = useQuery({
        queryKey: ['creation-telegram', account?.id, type, id],
        queryFn: ({ signal }) =>
            request<{ telegramContact: string | null }>(
                `/api/${endpoints[type]}/${encodeURIComponent(id)}/telegram-contact`,
                { signal },
            ),
        enabled: usesTelegram,
        gcTime: 0,
    });
    if (hasRecipient && recipient.isPending) return <State />;
    if (hasRecipient && recipient.isError)
        return <State state="error" retry={() => void recipient.refetch()} />;
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    if (usesTelegram && telegram.isPending) return <State />;
    if (usesTelegram && telegram.isError)
        return <State state="error" retry={() => void telegram.refetch()} />;
    if (mode === 'repeat' && photoOwner && photos.isPending) return <State />;
    if (mode === 'repeat' && photoOwner && photos.isError)
        return <State state="error" retry={() => void photos.refetch()} />;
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
            source={{
                mode,
                id,
                initial: {
                    ...draftFromPublication(type, item, mode === 'edit'),
                    ...(usesTelegram && { telegramContact: telegram.data?.telegramContact ?? '' }),
                },
                recipient: hasRecipient ? recipient.data : undefined,
                photos: mode === 'repeat' ? photos.data : undefined,
            }}
        />
    );
}
function PublicationForm({ type, source }: { type: PublicationType; source?: FormSource }) {
    const location = useLocation();
    const editing = source?.mode === 'edit';
    const { account } = useSession();
    const { t } = useLanguage();
    const dateTime = useDateTime();
    const navigate = useNavigate();
    const client = useQueryClient();
    const phone = usePhone();
    const recipient = useAnimalRecipient(source?.recipient);
    const catalog = useCatalog(
        type === 'animals' ? 'ANIMAL_TYPE' : 'PARCEL_CATEGORY',
        type === 'animals' || type === 'parcel',
    );
    const vehicleCatalog = useCatalogOptions(
        'VEHICLE_TYPE',
        type === 'ride'
            ? 'PASSENGER'
            : type === 'cargo'
              ? 'CARGO'
              : type === 'animals'
                ? 'ANIMALS'
                : undefined,
        editing ? source?.initial.vehicleType : undefined,
    );
    const vehicleOptions = vehicleCatalog.options;
    const serviceOptions = useCatalogOptions(
        'SERVICE_CATEGORY',
        type === 'animals' ? 'ANIMALS' : 'CARGO',
        editing ? source?.initial.serviceCategory : undefined,
    ).options;
    const vehicleLabel = useCatalogLabel('VEHICLE_TYPE');
    const serviceLabel = useCatalogLabel('SERVICE_CATEGORY');
    const draftKey = `sapargo.publicationDraft.${account?.id}.${type}${source ? `.${source.mode}.${source.id}` : ''}`;
    const [draft, setDraft, clearDraft] = useDraft(draftKey, () => ({
        ...newDraft(),
        contactMethod: 'CALL',
        telegramContact: source ? '' : (account?.phone ?? ''),
        ...source?.initial,
    }));
    useEffect(() => {
        if (!draft.sizeChanged && dimensionFields.every((name) => !draft[name])) {
            const previous = dimensionsFrom(draft);
            if (dimensionFields.some((name) => previous[name]))
                setDraft((value) => ({ ...value, ...previous }));
        }
    }, [draft.sizeChanged, draft.lengthCm, draft.widthCm, draft.heightCm]);
    const [params, setParams] = useSearchParams();
    useEffect(() => {
        const source = params.get('fromSearch');
        if (!source) return;
        const prefill = prefillDraft(type, new URLSearchParams(source));
        if (prefill) setDraft((previous) => (previous.createdId ? previous : { ...previous, ...prefill }));
        const next = new URLSearchParams(params);
        next.delete('fromSearch');
        next.set('backSearch', source);
        setParams(next, { replace: true, state: location.state });
    }, [params, setParams, setDraft, type]);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const [step, setStep] = useState(0);
    const [pickup, setPickup] = useState<PlaceValue>({ text: draft.pickupArea, place: null });
    useEffect(() => {
        // Older saved passenger drafts did not have a default contact method.
        if (!draft.contactMethod) setDraft((previous) => ({ ...previous, contactMethod: 'CALL' }));
    }, [draft.contactMethod, setDraft]);
    const usesPhone = draft.contactMethod !== 'TELEGRAM';
    const mobile = useCreationMobile();
    const focusFrame = useRef<number | null>(null);
    useEffect(
        () => () => {
            if (focusFrame.current !== null) cancelAnimationFrame(focusFrame.current);
        },
        [],
    );
    const lock = useRef(false);
    const [files, setFiles] = useState<File[]>(() => source?.photos ?? []);
    const createdId = draft.createdId;
    const publishedId = useRef(createdId);
    const photoOwner = sourcePhotoOwner(type);
    const free = type === 'free-transport';
    const area = free && draft.mode === 'AREA';
    const cargoTrip = type === 'trip' && cargoVehicle(account?.vehicle?.type);
    const seats = draftSeats(draft, account);
    const steps = [
        free ? (area ? 'creationUi.availability' : 'creationUi.routePeriod') : 'create.sections.routeTime',
        `creationUi.details.${type}`,
        type === 'trip' || free ? 'creationUi.priceContact' : 'creationUi.budgetContact',
        'creationUi.review',
    ];
    const formId = `${type}-form`;
    const actionLabel = editing
        ? 'create.edit.submit'
        : free
          ? 'freeTransport.publish'
          : `create.${type}.submit`;
    function fieldStep(name: string) {
        if (
            [
                'from',
                'to',
                'area',
                'date',
                'time',
                'mode',
                'departureAt',
                'availableFrom',
                'availableUntil',
            ].includes(name)
        )
            return 0;
        if (
            [
                'budget',
                'price',
                'desiredPrice',
                'pricePerPassenger',
                'parcelPrice',
                'priceUnit',
                'contactMethod',
                'telegramContact',
                'phone',
                'phoneCountry',
            ].includes(name) ||
            (name.startsWith('recipient.') && type === 'animals')
        )
            return 2;
        return 1;
    }
    function showStep(next: number, invalid = false) {
        setStep(next);
        if (focusFrame.current !== null) cancelAnimationFrame(focusFrame.current);
        focusFrame.current = requestAnimationFrame(() => {
            focusFrame.current = null;
            const form = document.getElementById(formId);
            if (invalid) {
                const field = [
                    ...(form?.querySelectorAll<HTMLElement>(
                        '.has-error input, .has-error select, .has-error textarea, .has-error button',
                    ) || []),
                ].find(
                    (element) =>
                        !element.closest('[hidden]') &&
                        (!mobile ||
                            element.closest('[data-active]')?.getAttribute('data-active') !== 'false'),
                );
                field?.focus({ preventScroll: true });
                field?.scrollIntoView({ block: 'nearest' });
            } else if (mobile) {
                window.scrollTo({ top: 0, behavior: 'instant' });
                form?.querySelector<HTMLElement>('.publication-creation__step-title')?.focus({
                    preventScroll: true,
                });
            }
        });
    }
    function focusInvalid(problems: Record<string, string>) {
        const indexes = Object.keys(problems).map(fieldStep);
        showStep(indexes.length ? Math.min(...indexes) : 2, true);
    }
    function nextStep() {
        if (busy || !account) return;
        const result = collectForm();
        const current = Object.fromEntries(
            Object.entries(result.errors).filter(([name]) => fieldStep(name) === step),
        );
        const phoneValid = step !== 2 || (usesPhone ? phone.validate() : !phone.required);
        setErrors(current);
        setError(undefined);
        if (Object.keys(current).length || !phoneValid) {
            if (!phoneValid && !usesPhone) setError(new ApiError(409, 'phone_required'));
            showStep(step, true);
            return;
        }
        showStep(Math.min(step + 1, 3));
    }
    const maxPassengers = passengerLimit(vehicleCatalog.result.data, draft.vehicleType);
    const update = <K extends keyof PublicationDraft>(name: K, value: PublicationDraft[K]) => {
        setDraft((previous) => ({ ...previous, [name]: value }));
        setErrors((previous) => {
            const next = { ...previous };
            delete next[name];
            return next;
        });
        setError(undefined);
    };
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
        showCounter = false,
    ) {
        const id = `${type}-${name}`;
        if (name === 'offeredSeats' || name === 'passengers') {
            const value = Number(draft[name]);
            const min = name === 'passengers' ? 1 : 0;
            const max = name === 'passengers' ? maxPassengers : (account?.vehicle?.passengerCapacity ?? 0);
            return (
                <Field
                    id={id}
                    name={name}
                    label={label}
                    error={errors[name]}
                    params={name === 'passengers' ? { max } : undefined}
                    className="publication-creation__seats"
                >
                    <div className="publication-creation__counter">
                        <button
                            type="button"
                            aria-label={t('creationUi.fewerSeats')}
                            disabled={!Number.isFinite(value) || value <= min}
                            onClick={() => update(name, String(value - 1))}
                        >
                            −
                        </button>
                        <input
                            id={id}
                            name={name}
                            type="number"
                            inputMode="numeric"
                            min={min}
                            max={max}
                            step={1}
                            value={draft[name]}
                            aria-invalid={!!errors[name]}
                            aria-describedby={errors[name] ? `${id}-error` : undefined}
                            onChange={(event) => update(name, event.target.value)}
                        />
                        <button
                            type="button"
                            aria-label={t('creationUi.moreSeats')}
                            disabled={!Number.isFinite(value) || value >= max}
                            onClick={() => update(name, String(value + 1))}
                        >
                            +
                        </button>
                    </div>
                </Field>
            );
        }
        if (['pricePerPassenger', 'parcelPrice', 'price', 'budget', 'desiredPrice'].includes(name)) {
            const raw = String(draft[name] ?? '');
            const valid = /^(?:\d{1,10}(?:\.\d{1,2})?)?$/.test(raw);
            const cents = Math.round(Number(raw || 0) * 100);
            const changePrice = (direction: number) =>
                update(name, String(Math.min(999999999999, Math.max(0, cents + direction * 5000)) / 100));
            return (
                <Field id={id} name={name} label={label} error={errors[name]}>
                    <div className="publication-creation__price-control">
                        <button
                            type="button"
                            className="publication-creation__round"
                            aria-label={`${t('creationUi.lowerPrice')} · ${t(label)}`}
                            disabled={!valid || cents <= 0}
                            onClick={() => changePrice(-1)}
                        >
                            −
                        </button>
                        <div className="publication-creation__price-input">
                            <input
                                id={id}
                                name={name}
                                inputMode="decimal"
                                autoComplete="off"
                                maxLength={13}
                                value={raw.replace('.', ',')}
                                aria-invalid={!!errors[name]}
                                aria-describedby={errors[name] ? `${id}-error` : undefined}
                                onChange={(event) => update(name, event.target.value.replace(',', '.'))}
                            />
                            <span>{t('creationUi.currency')}</span>
                        </div>
                        <button
                            type="button"
                            className="publication-creation__round"
                            aria-label={`${t('creationUi.higherPrice')} · ${t(label)}`}
                            disabled={!valid || cents >= 999999999999}
                            onClick={() => changePrice(1)}
                        >
                            +
                        </button>
                    </div>
                </Field>
            );
        }
        return (
            <Field id={id} name={name} label={label} error={errors[name]}>
                {inputType === 'textarea' ? (
                    <>
                        <textarea
                            className="sg-textarea"
                            id={id}
                            name={name}
                            value={String(draft[name] ?? '')}
                            placeholder={t(
                                name === 'description'
                                    ? 'creationUi.contentsPlaceholder'
                                    : 'creationUi.commentPlaceholder',
                            )}
                            rows={3}
                            maxLength={maxLength}
                            aria-invalid={!!errors[name]}
                            aria-describedby={`${id}-counter${errors[name] ? ` ${id}-error` : ''}`}
                            onChange={(event) => update(name, event.target.value)}
                        />
                        <p className="sg-hint create-counter" id={`${id}-counter`}>
                            {t('create.counter', {
                                count: String(draft[name] ?? '').length,
                                max: maxLength ?? 1000,
                            })}
                        </p>
                    </>
                ) : inputType === 'time' ? (
                    <TimeInput
                        id={id}
                        value={String(draft[name] ?? '')}
                        date={String(draft.date)}
                        error={errors[name]}
                        label={t(label)}
                        notPast
                        compact
                        optional={type === 'parcel'}
                        onChange={(value) => update(name, value)}
                    />
                ) : inputType === 'date' || inputType === 'datetime-local' ? (
                    <DateInput
                        id={id}
                        value={String(draft[name] ?? '')}
                        error={errors[name]}
                        required
                        compact={inputType === 'date'}
                        onError={(problem) => fieldError(name, problem)}
                        withTime={inputType === 'datetime-local'}
                        notPast={name !== 'availableFrom'}
                        onChange={(value) => update(name, value)}
                    />
                ) : (
                    <>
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
                            aria-describedby={
                                [
                                    showCounter && maxLength ? `${id}-counter` : '',
                                    errors[name] ? `${id}-error` : '',
                                ]
                                    .filter(Boolean)
                                    .join(' ') || undefined
                            }
                            onChange={(event) => update(name, event.target.value)}
                        />
                        {showCounter && maxLength && (
                            <p className="sg-hint create-counter" id={`${id}-counter`}>
                                {t('create.counter', {
                                    count: String(draft[name] ?? '').length,
                                    max: maxLength,
                                })}
                            </p>
                        )}
                    </>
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
        if (name === 'contactMethod')
            return (
                <Field id={`${type}-${name}`} name={name} label={label} error={errors[name]}>
                    <div
                        className="publication-creation__contacts"
                        role="group"
                        id={`${type}-${name}`}
                        aria-label={t(label)}
                    >
                        {options.map((value) => (
                            <button
                                key={value}
                                type="button"
                                className="publication-creation__chip"
                                aria-pressed={draft[name] === value}
                                onClick={() => update(name, value)}
                            >
                                {t(`${prefix}.${value}`)}
                            </button>
                        ))}
                    </div>
                </Field>
            );
        return (
            <Field
                id={`${type}-${name}`}
                name={name}
                label={label}
                error={errors[name]}
                errorAbove={name === 'mode'}
            >
                <select
                    className="sg-select"
                    id={`${type}-${name}`}
                    value={String(draft[name] ?? '')}
                    aria-invalid={!!errors[name]}
                    aria-describedby={errors[name] ? `${type}-${name}-error` : undefined}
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
    const choice = (
        name: 'vehicleType' | 'serviceCategory',
        label: string,
        options: { value: string; label: string }[],
        blank: string,
    ) => (
        <Field id={`${type}-${name}`} name={name} label={label} error={errors[name]}>
            <select
                id={`${type}-${name}`}
                className="sg-select"
                value={draft[name]}
                onChange={(event) => {
                    const value = event.target.value;
                    update(name, value);
                    if (type !== 'ride' || name !== 'vehicleType') return;
                    const limit = passengerLimit(vehicleCatalog.result.data, value);
                    if (Number(draft.passengers) > limit) update('passengers', String(limit));
                }}
            >
                <option value="">{t(blank)}</option>
                {options.map((option) => (
                    <option key={option.value} value={option.value}>
                        {option.label}
                    </option>
                ))}
            </select>
        </Field>
    );
    const serviceCategoryField =
        serviceOptions.length > 0 &&
        choice('serviceCategory', 'fields.serviceCategory', serviceOptions, 'fields.noServiceCategory');
    const check = (
        name: 'allowsParcels' | 'allowsBaggage' | 'allowsSmallCargo' | 'allowsPickupAtAddress' | 'allowsPets',
    ) => (
        <button
            key={name}
            type="button"
            className={
                name === 'allowsPets' ? 'publication-creation__pet-toggle' : 'publication-creation__chip'
            }
            aria-pressed={draft[name]}
            disabled={name === 'allowsSmallCargo' && !draft.allowsParcels}
            onClick={() => {
                const checked = !draft[name];
                setDraft((previous) => ({
                    ...previous,
                    [name]: checked,
                    ...(name === 'allowsParcels' && !checked ? { allowsSmallCargo: false } : {}),
                }));
                if (name === 'allowsParcels' && checked)
                    setErrors((previous) => {
                        const next = { ...previous };
                        for (const key of ['onePassenger', 'offeredSeats'])
                            if (next[key] === 'trip_needs_capability') delete next[key];
                        return next;
                    });
            }}
        >
            {name === 'allowsPets' && <Icon name={draft.allowsPets ? 'check' : 'paw'} size={16} />}
            {t(`creationUi.${name}`)}
        </button>
    );
    const section = (title: string, children: ReactNode, index: number, variant: string) => (
        <section
            className={`publication-creation__panel publication-creation__${variant}`}
            data-active={step === index}
            data-form-step={index}
            aria-labelledby={`${type}-${variant}-title`}
        >
            <h2 className="publication-creation__section-title" id={`${type}-${variant}-title`}>
                <span>
                    {variant === 'route'
                        ? 1
                        : variant === 'schedule'
                          ? type === 'cargo' || type === 'parcel'
                              ? 3
                              : 2
                          : variant === 'vehicle'
                            ? type === 'cargo' || type === 'parcel'
                                ? 2
                                : 3
                            : 4}
                </span>
                {t(title)}
            </h2>
            {children}
        </section>
    );
    function collectForm(): ReturnType<typeof collectPublication> {
        if (!account) return { body: {}, errors: {} };
        const result = createdId
            ? { body: {}, errors: {} }
            : collectPublication(type, draft, account, { editing, maxPassengers });
        if (!createdId && (type === 'animals' || type === 'parcel')) {
            const name = type === 'animals' ? 'animalType' : 'category';
            if (!catalog.data?.some((item) => item.code === draft[name]))
                result.errors[name] = 'catalog_inactive';
        }
        if (!createdId && ['cargo', 'parcel', 'animals'].includes(type) && (!editing || recipient.dirty)) {
            const collected = recipient.collect();
            Object.assign(result.errors, collected.errors);
            Object.assign(result.body, { recipient: collected.body });
        }
        return result;
    }
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (mobile && step < 3) {
            nextStep();
            return;
        }
        if (lock.current || !account) return;
        const result = collectForm();
        const phoneValid = !!createdId || (usesPhone ? phone.validate() : !phone.required);
        setErrors(result.errors);
        setError(undefined);
        if (Object.keys(result.errors).length || !phoneValid) {
            if (!phoneValid && !usesPhone) setError(new ApiError(409, 'phone_required'));
            focusInvalid(result.errors);
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            if (!createdId && usesPhone) await phone.save();
            const created = publishedId.current
                ? { id: publishedId.current }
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
            publishedId.current = created.id;
            if (photoOwner && !editing) {
                // Save a recovery checkpoint without scheduling a draft write after successful cleanup.
                try {
                    sessionStorage.setItem(draftKey, JSON.stringify({ ...draft, createdId: created.id }));
                } catch {
                    /* Storage can be disabled. */
                }
                await uploadPhotos(photoOwner, created.id, files);
            }
            await client.invalidateQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' });
            clearDraft();
            navigate(`/details.html?type=${type}&id=${created.id}&returnTo=%2F`, { replace: true });
        } catch (caught) {
            if (photoOwner && !editing && publishedId.current)
                setDraft((previous) => ({ ...previous, createdId: publishedId.current }));
            setError(caught);
            if (caught instanceof ApiError) {
                setErrors(caught.fieldErrors);
                if (Object.keys(caught.fieldErrors).length) focusInvalid(caught.fieldErrors);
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
                    to={`/details.html?type=${type}&id=${createdId}&returnTo=%2F`}
                    onClick={clearDraft}
                >
                    {t('my.open')}
                </Link>
            </section>
        );
    const summary = (label: string, value: ReactNode) => (
        <div className="publication-creation__summary-row" key={label}>
            <dt>{t(label)}</dt>
            <dd>{value || t('create.review.notSet')}</dd>
        </div>
    );
    const detailsFirst = type === 'cargo' || type === 'parcel';
    const displayedSize = sizeLabel(draft) || (draft.sizeChanged ? '' : draft.dimensions);
    const photoFields =
        photoOwner && !editing ? (
            <div className="create-photo-fields">
                <PhotoPicker initial={files} onChange={setFiles} disabled={busy} />
            </div>
        ) : null;
    const commentField = field(
        free ? 'conditions' : 'comment',
        free ? 'freeTransport.conditions' : 'fields.comment',
        type === 'animals' ? 'text' : 'textarea',
        1000,
    );
    const scheduleSection = section(
        free ? 'creationUi.period' : type === 'parcel' ? 'creationUi.parcelPickup' : 'creationUi.departure',
        <>
            <div
                className={`publication-creation__dates${free ? ' publication-creation__dates--period' : ''}`}
            >
                {free ? (
                    <>
                        {field('availableFrom', 'freeTransport.availableFrom', 'datetime-local')}
                        {field('availableUntil', 'freeTransport.availableUntil', 'datetime-local')}
                    </>
                ) : (
                    <>
                        {field('date', 'creationUi.chooseDate', 'date')}
                        {field(
                            'time',
                            type === 'parcel' ? 'creationUi.parcelTime' : 'creationUi.chooseTime',
                            'time',
                        )}
                    </>
                )}
            </div>
            {free && <p className="sg-hint">{t('freeTransport.timeHint')}</p>}
            {type === 'parcel' && <p className="sg-hint">{t('creationUi.parcelScheduleHint')}</p>}
        </>,
        0,
        'schedule',
    );
    const routeSection = section(
        'create.sections.route',
        <>
            {free && select('mode', 'freeTransport.mode', ['ROUTE', 'AREA'], 'freeTransport.modes')}
            <div className={area ? undefined : 'sg-route-fields'}>
                {(area ? (['area'] as const) : (['from', 'to'] as const)).map((name) => (
                    <Field
                        key={name}
                        id={`${type}-${name}`}
                        name={name}
                        label={name === 'area' ? 'freeTransport.area' : `search.${name}`}
                        error={errors[name]}
                        errorAbove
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
        </>,
        0,
        'route',
    );
    return (
        <CreationFrame
            type={type}
            mode={source?.mode}
            draft={draft}
            steps={steps}
            step={step}
            busy={busy}
            formId={formId}
            actionLabel={actionLabel}
            onSubmit={submit}
            onNext={nextStep}
            onStep={showStep}
            route={routeSection}
            error={<FormError error={error} fieldErrors={errors} />}
            notice={(type === 'trip' || free) && <VehicleRestrictionNotice action="publish" />}
        >
            <div className="publication-creation__main-column" data-stacked={!detailsFirst && !free}>
                {!detailsFirst && scheduleSection}
                {section(
                    steps[1],
                    <>
                        {(type === 'trip' || free) && account?.vehicle && (
                            <div className="publication-creation__car">
                                <VehicleArt type={account.vehicle.type} />
                                <div>
                                    <span>{t('creationUi.yourVehicle')}</span>
                                    <strong>
                                        {account.vehicle.brand} {account.vehicle.model}
                                    </strong>
                                </div>
                                <Link
                                    className="publication-creation__chip publication-creation__car-edit"
                                    to="/profile.html#vehicle"
                                >
                                    {t('creationUi.change')}
                                </Link>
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
                                    field('offeredSeats', 'creationUi.passengerSeats', 'number')
                                )}
                                <div className="publication-creation__capabilities">
                                    {(
                                        [
                                            'allowsParcels',
                                            'allowsBaggage',
                                            'allowsSmallCargo',
                                            'allowsPickupAtAddress',
                                        ] as const
                                    ).map(check)}
                                </div>
                                {draft.allowsPickupAtAddress && (
                                    <Field
                                        id={`${type}-pickupArea`}
                                        name="pickupArea"
                                        label="fields.pickupArea"
                                        error={errors.pickupArea}
                                        errorAbove
                                    >
                                        <PlaceInput
                                            id={`${type}-pickupArea`}
                                            value={pickup}
                                            error={errors.pickupArea}
                                            onChange={(value) => {
                                                setPickup(value);
                                                update('pickupArea', value.text);
                                            }}
                                        />
                                    </Field>
                                )}
                            </>
                        )}
                        {(type === 'ride' || type === 'parcel') &&
                            choice(
                                'vehicleType',
                                'fields.preferredVehicleType',
                                vehicleOptions,
                                'search.anyTripVehicle',
                            )}
                        {type === 'animals' && (
                            <div className="sg-form-grid sg-form-grid--2 publication-creation__animal-details">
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
                                {choice(
                                    'vehicleType',
                                    'vehicle.fields.type',
                                    vehicleOptions,
                                    'common.choose',
                                )}
                                {serviceCategoryField}
                                {commentField}
                            </div>
                        )}
                        {type === 'cargo' && (
                            <>
                                <div className="sg-form-grid sg-form-grid--2">
                                    {choice(
                                        'vehicleType',
                                        'vehicle.fields.type',
                                        vehicleOptions,
                                        'common.choose',
                                    )}
                                    {serviceCategoryField}
                                    {field('cargoType', 'fields.cargoType', 'text', 200, true)}
                                </div>
                                <div className="publication-creation__cargo-size">
                                    {field('weightKg', 'fields.weightKg', 'number')}
                                    <ItemSizeFields
                                        id={`${type}-size`}
                                        value={draft}
                                        errors={errors}
                                        legacy={draft.sizeChanged ? undefined : draft.dimensions}
                                        cargo
                                        onChange={(name, value) => {
                                            setDraft((previous) => ({
                                                ...previous,
                                                [name]: value,
                                                sizeChanged: true,
                                            }));
                                            setErrors((previous) => {
                                                const next = { ...previous };
                                                delete next[`size.${name}`];
                                                return next;
                                            });
                                        }}
                                    />
                                </div>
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
                                <div className="publication-creation__details-extras">
                                    {commentField}
                                    {photoFields}
                                </div>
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
                                <ItemSizeFields
                                    id={`${type}-size`}
                                    value={draft}
                                    errors={errors}
                                    legacy={draft.sizeChanged ? undefined : draft.dimensions}
                                    onChange={(name, value) => {
                                        setDraft((previous) => ({
                                            ...previous,
                                            [name]: value,
                                            sizeChanged: true,
                                        }));
                                        setErrors((previous) => {
                                            const next = { ...previous };
                                            delete next[`size.${name}`];
                                            return next;
                                        });
                                    }}
                                />
                                <div className="publication-creation__details-extras">
                                    {field('description', 'fields.parcelDescription', 'textarea', 1000)}
                                    {photoFields}
                                </div>
                            </>
                        )}
                        {type === 'ride' && (
                            <>
                                {field('passengers', 'fields.passengers', 'number')}
                                <div className="publication-creation__baggage-comment">
                                    <label className="publication-creation__baggage-switch">
                                        <input
                                            type="checkbox"
                                            role="switch"
                                            name="baggage"
                                            checked={draft.baggage}
                                            onChange={(event) => update('baggage', event.target.checked)}
                                        />
                                        <span
                                            className="publication-creation__switch-track"
                                            aria-hidden="true"
                                        />
                                        <span className="publication-creation__switch-text">
                                            <strong>{t('creationUi.baggageSwitch')}</strong>
                                            <small aria-hidden="true">
                                                {t(draft.baggage ? 'common.yes' : 'common.no')}
                                            </small>
                                        </span>
                                    </label>
                                    {commentField}
                                </div>
                            </>
                        )}
                        {!['parcel', 'cargo', 'ride', 'animals'].includes(type) && commentField}
                        {free && (
                            <div className="publication-creation__capabilities">{check('allowsPets')}</div>
                        )}
                        {(type === 'cargo' || type === 'parcel') && (
                            <AnimalRecipientFields
                                recipient={recipient}
                                errors={errors}
                                setErrors={setErrors}
                                prefix="deliveryRecipient"
                            />
                        )}
                        {type === 'animals' && photoFields}
                    </>,
                    1,
                    'vehicle',
                )}
                {detailsFirst && scheduleSection}
            </div>
            {section(
                steps[2],
                <>
                    {type === 'trip' &&
                        seats > 0 &&
                        field('pricePerPassenger', 'creationUi.passengerPrice', 'number')}
                    {type === 'trip' && draft.allowsParcels && (
                        <>
                            {field('parcelPrice', 'fields.parcelPrice', 'number')}
                            <p className="sg-hint">{t('fields.parcelPriceHint')}</p>
                        </>
                    )}
                    {type === 'trip' && seats > 0 && (
                        <div className="publication-creation__total">
                            <span>{t('creationUi.allSeats')}</span>
                            <strong>
                                {draft.pricePerPassenger &&
                                Number.isFinite(Number(draft.pricePerPassenger)) ? (
                                    <Money value={Number(draft.pricePerPassenger) * seats} />
                                ) : (
                                    '—'
                                )}
                            </strong>
                        </div>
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
                    {type === 'animals' && (
                        <AnimalRecipientFields recipient={recipient} errors={errors} setErrors={setErrors} />
                    )}
                    {select(
                        'contactMethod',
                        'fields.contactMethod',
                        ['CALL', 'WHATSAPP', 'TELEGRAM'],
                        'contactMethod',
                        true,
                    )}
                    <div className="publication-creation__contact-slot">
                        <div className="publication-creation__contact-reserve" aria-hidden="true">
                            <span className="sg-label">{t('fields.telegramContact')}</span>
                            <div className="publication-creation__contact-placeholder" />
                            <p className="sg-hint">{t('publicationFields.telegramHint')}</p>
                        </div>
                        <div className="publication-creation__contact-content">
                            {draft.contactMethod === 'TELEGRAM' && publicationInput('telegramContact')}
                            {!usesPhone && phone.required && (
                                <p className="sg-hint">
                                    {t('creationUi.profilePhoneRequired')}{' '}
                                    <Link to="/profile.html">{t('nav.profile')}</Link>
                                </p>
                            )}
                            {usesPhone &&
                                (phone.required ? (
                                    <PhoneField phone={phone} />
                                ) : (
                                    <div className="publication-creation__phone">
                                        <span className="sg-label">{t('fields.phone')}</span>
                                        <p>
                                            <Icon name="phone" size={18} />
                                            <strong>
                                                {account?.phone?.replace(
                                                    /^(\+996)(\d{3})(\d{3})(\d{3})$/,
                                                    '$1 $2 $3 $4',
                                                )}
                                            </strong>
                                        </p>
                                    </div>
                                ))}
                        </div>
                    </div>
                    <div className="publication-creation__desktop-review">
                        <h3>
                            {area
                                ? draft.area.text
                                : [draft.from.text, draft.to.text].filter(Boolean).join(' → ') ||
                                  t('create.sections.route')}
                        </h3>
                        <p>
                            {free
                                ? [draft.availableFrom, draft.availableUntil]
                                      .filter(Boolean)
                                      .map((value) => dateTime(bishkekDateTime(value)) ?? value)
                                      .join(' — ')
                                : draft.date &&
                                  (dateTime(
                                      draft.time
                                          ? bishkekDateTime(`${draft.date}T${draft.time}`)
                                          : draft.date,
                                      {
                                          dateOnly: !draft.time,
                                      },
                                  ) ??
                                      [draft.date, draft.time].filter(Boolean).join(' · '))}
                        </p>
                        <button
                            type="submit"
                            className="publication-creation__publish"
                            disabled={busy}
                            aria-busy={busy}
                        >
                            {t(actionLabel)}
                        </button>
                    </div>
                </>,
                2,
                'pricing',
            )}
            {section(
                steps[3],
                <>
                    <span className="sg-chip">{t(`orders.types.${type}`)}</span>
                    <dl className="publication-creation__summary">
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
                                {(type !== 'parcel' || draft.time) &&
                                    summary('fields.departureTime', draft.time)}
                            </>
                        )}
                        {type === 'trip' && (
                            <>
                                {summary(
                                    'freeTransport.vehicle',
                                    account?.vehicle && `${account.vehicle.brand} ${account.vehicle.model}`,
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
                                draft.vehicleType && vehicleLabel(draft.vehicleType),
                            )}
                        {(type === 'cargo' || type === 'animals') &&
                            draft.serviceCategory &&
                            summary('fields.serviceCategory', serviceLabel(draft.serviceCategory))}
                        {type === 'cargo' && (
                            <>
                                {summary('fields.cargoType', draft.cargoType)}
                                {summary('fields.cargoSize', displayedSize)}
                                {summary(
                                    'fields.needsLoaders',
                                    t(Number(draft.loaders) > 0 ? 'common.yes' : 'common.no'),
                                )}
                            </>
                        )}
                        {(type === 'cargo' || type === 'parcel') &&
                            summary('fields.weightKg', draft.weightKg)}
                        {type === 'parcel' &&
                            displayedSize &&
                            summary('fields.parcelDimensions', displayedSize)}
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
                        {usesPhone && summary('fields.phone', account?.phone || phone.phone)}
                        {['animals', 'cargo', 'parcel'].includes(type) && (
                            <>
                                {summary(
                                    type === 'animals' ? 'animalRecipient.who' : 'deliveryRecipient.who',
                                    t(
                                        recipient.type === 'SENDER'
                                            ? `${type === 'animals' ? 'animalRecipient' : 'deliveryRecipient'}.sender`
                                            : `${type === 'animals' ? 'animalRecipient' : 'deliveryRecipient'}.other`,
                                    ),
                                )}
                                {recipient.type === 'OTHER' && (
                                    <>
                                        {summary(
                                            `${type === 'animals' ? 'animalRecipient' : 'deliveryRecipient'}.name`,
                                            recipient.name,
                                        )}
                                        {summary(
                                            `${type === 'animals' ? 'animalRecipient' : 'deliveryRecipient'}.phone`,
                                            recipient.phone.phone,
                                        )}
                                    </>
                                )}
                                {recipient.handoverComment &&
                                    summary(
                                        `${type === 'animals' ? 'animalRecipient' : 'deliveryRecipient'}.comment`,
                                        recipient.handoverComment,
                                    )}
                            </>
                        )}
                        {draft.comment && type !== 'parcel' && summary('fields.comment', draft.comment)}
                        {free &&
                            summary(
                                'creationUi.allowsPets',
                                t(draft.allowsPets ? 'common.yes' : 'common.no'),
                            )}
                        {free && draft.conditions && summary('freeTransport.conditions', draft.conditions)}
                        {photoOwner &&
                            !editing &&
                            summary('photos.title', t('create.review.photoCount', { count: files.length }))}
                    </dl>
                    {type === 'trip' && <TripCapabilities trip={draft} />}
                    <button type="button" className="publication-creation__chip" onClick={() => showStep(0)}>
                        {t('creationUi.change')}
                    </button>
                </>,
                3,
                'review',
            )}
        </CreationFrame>
    );
}
