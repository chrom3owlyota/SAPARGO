import { useEffect, useState, type FormEventHandler, type ReactNode } from 'react';
import { useLanguage } from '../i18n';
import { useLayout } from '../layout';
import { useCreationBack } from '../navigation/creationReturn';
import { useSearchMapPanel } from '../navigation/useSearchMapPanel';
import { SearchCover } from '../components/SearchCover';
import { FieldErrorReserve, Icon } from '../components/ui';
import type { PublicationDraft } from './draft';
import type { PublicationType } from '../types';

const placeErrors = ['required', 'choose_place', 'invalid_length', 'out_of_range'];
const dateErrors = ['required', 'invalid_date', 'date_not_past', 'date_out_of_range', 'must_be_future'];
const moneyErrors = ['required', 'invalid_money', 'out_of_range', 'invalid_precision'];
const sizeErrors = ['required', 'out_of_range', 'invalid_precision'];
const textErrors = ['required', 'too_long', 'invalid_length'];
const phoneErrors = [
    'required',
    'invalid_phone',
    'unsupported_phone_country',
    'phone_country_required',
    'phone_country_mismatch',
    'phone_catalog_unavailable',
];
const publicationFieldErrors = {
    from: placeErrors,
    to: placeErrors,
    area: placeErrors,
    mode: ['required'],
    pickupArea: textErrors,
    date: dateErrors,
    time: ['required', 'must_be_future'],
    availableFrom: dateErrors,
    availableUntil: [...dateErrors, 'period_order'],
    offeredSeats: [
        'required',
        'out_of_range',
        'trip_needs_capability',
        'cargo_one_passenger',
        'passenger_capacity',
    ],
    onePassenger: ['out_of_range', 'trip_needs_capability', 'cargo_one_passenger', 'passenger_capacity'],
    passengers: ['required', 'out_of_range'],
    pricePerPassenger: moneyErrors,
    parcelPrice: [...moneyErrors, 'requires_parcels'],
    desiredPrice: moneyErrors,
    price: moneyErrors,
    priceUnit: ['required'],
    budget: moneyErrors,
    weightKg: ['required', 'parcel_weight', 'out_of_range', 'invalid_precision'],
    'size.lengthCm': sizeErrors,
    'size.widthCm': sizeErrors,
    'size.heightCm': sizeErrors,
    animalCount: ['required', 'out_of_range', 'invalid_precision'],
    animalType: ['required', 'catalog_inactive'],
    category: ['required', 'catalog_inactive'],
    cargoType: textErrors,
    comment: textErrors,
    conditions: textErrors,
    description: textErrors,
    vehicleType: ['required'],
    contactMethod: ['required'],
    telegramContact: ['required', 'invalid_length'],
    phone: phoneErrors,
    'recipient.type': ['required'],
    'recipient.name': textErrors,
    'recipient.phone': phoneErrors,
    'recipient.handoverComment': textErrors,
};

export function useCreationMobile() {
    const { choice } = useLayout();
    const [narrow, setNarrow] = useState(() => matchMedia('(max-width: 767px)').matches);
    useEffect(() => {
        const media = matchMedia('(max-width: 767px)');
        const update = () => setNarrow(media.matches);
        media.addEventListener('change', update);
        return () => media.removeEventListener('change', update);
    }, []);
    return choice === 'mobile' || (choice === 'auto' && narrow);
}

export function CreationFrame({
    type,
    mode,
    draft,
    steps,
    step,
    busy,
    formId,
    actionLabel,
    onSubmit,
    onNext,
    onStep,
    route,
    children,
    error,
    notice,
}: {
    type: PublicationType;
    mode?: 'edit' | 'repeat';
    draft: PublicationDraft;
    steps: string[];
    step: number;
    busy: boolean;
    formId: string;
    actionLabel: string;
    onSubmit: FormEventHandler<HTMLFormElement>;
    onNext: () => void;
    onStep: (step: number) => void;
    route: ReactNode;
    children: ReactNode;
    error: ReactNode;
    notice?: ReactNode;
}) {
    const { t } = useLanguage();
    const mobile = useCreationMobile();
    const back = useCreationBack();
    const map = useSearchMapPanel();
    const area = type === 'free-transport' && draft.mode === 'AREA';
    const heading = mode
        ? `${t(`create.${mode}.title`)} · ${t(`create.choose.${type}`)}`
        : t(`create.${type}.title`);
    const mobileHeading = mode
        ? `${t(`create.${mode}.title`)} · ${t(`create.choose.${type}`)}`
        : t(`creationUi.titles.${type}`);
    useEffect(() => {
        if (!mobile) map.reset();
    }, [mobile]);
    useEffect(() => {
        map.reset();
    }, [step]);
    return (
        <section
            ref={map.page}
            data-type={type}
            data-step={step + 1}
            className={`publication-creation${map.active ? ' publication-creation--map-active' : ''}${map.expanded ? ' publication-creation--map search-page--map' : ''}`}
        >
            <button
                type="button"
                className="sg-btn sg-btn--soft publication-creation__source-back"
                onClick={back}
                aria-label={t('creationUi.backToSource')}
            >
                <Icon name="arrow-left" />
                {t('common.back')}
            </button>
            <h1 className="publication-creation__title">{heading}</h1>
            {!mobile && notice}
            <form
                className="publication-creation__form"
                id={formId}
                onSubmit={onSubmit}
                noValidate
                aria-busy={busy}
                onKeyDown={(event) => {
                    if (
                        event.key === 'Enter' &&
                        event.target instanceof HTMLInputElement &&
                        !event.defaultPrevented
                    )
                        event.preventDefault();
                }}
            >
                <div className="publication-creation__hero search-map" id="creation-map">
                    <SearchCover
                        from={area ? null : draft.from.place}
                        to={area ? null : draft.to.place}
                        area={area ? draft.area.place : null}
                        expanded={map.active}
                    />
                    {!mobile && <FieldErrorReserve value={publicationFieldErrors}>{route}</FieldErrorReserve>}
                    <div className="publication-creation__toolbar">
                        <button
                            type="button"
                            className="publication-creation__back"
                            onClick={back}
                            aria-label={t('creationUi.backToSource')}
                        >
                            <Icon name="arrow-left" />
                        </button>
                        <span title={mobileHeading}>{mobileHeading}</span>
                    </div>
                    <button
                        type="button"
                        className="publication-creation__map-expand"
                        onClick={map.open}
                        aria-controls="creation-map"
                        aria-expanded={map.expanded}
                    >
                        <Icon name="map" size={18} />
                        {t('creationUi.expandMap')}
                    </button>
                </div>
                <div
                    ref={map.sheet}
                    className="publication-creation__sheet"
                    id="creation-sheet"
                    inert={map.expanded}
                    aria-hidden={map.expanded || undefined}
                    onPointerDown={(event) => map.pointerDown(event, true)}
                    onPointerMove={map.pointerMove}
                    onPointerUp={map.pointerUp}
                    onPointerCancel={map.pointerCancel}
                    onTransitionEnd={map.transitionEnd}
                >
                    <button
                        ref={map.handle}
                        type="button"
                        className="publication-creation__grab"
                        id="search-map-toggle"
                        aria-label={t('creationUi.expandMap')}
                        title={t('creationUi.expandMap')}
                        aria-expanded={map.active}
                        aria-controls="creation-map"
                        onClick={map.activateHandle}
                    />
                    <div className="publication-creation__progress" aria-label={t('create.steps.progress')}>
                        <ol>
                            {steps.map((heading, index) => (
                                <li
                                    key={heading}
                                    className={index <= step ? 'is-reached' : ''}
                                    aria-current={index === step ? 'step' : undefined}
                                >
                                    <span className="sg-visually-hidden">{t(heading)}</span>
                                </li>
                            ))}
                        </ol>
                        <div>
                            <h2 className="publication-creation__step-title" tabIndex={-1}>
                                {t(steps[step])}
                            </h2>
                            <span className="publication-creation__step-count" aria-live="polite">
                                {step + 1} / {steps.length}
                            </span>
                        </div>
                    </div>
                    <div className="publication-creation__panels">
                        {mobile && notice}
                        <FieldErrorReserve value={publicationFieldErrors}>
                            {mobile && route}
                            {children}
                        </FieldErrorReserve>
                    </div>
                    {error}
                </div>
                <div
                    className="publication-creation__footer"
                    inert={map.expanded}
                    aria-hidden={map.expanded || undefined}
                >
                    <button
                        type="button"
                        className="publication-creation__back"
                        aria-label={t(step ? 'creationUi.previousStep' : 'creationUi.backToSource')}
                        disabled={busy}
                        onClick={() => (step ? onStep(step - 1) : back())}
                    >
                        <Icon name="arrow-left" />
                    </button>
                    {step === steps.length - 1 ? (
                        <button
                            key="publish-review"
                            type="submit"
                            className="publication-creation__publish"
                            disabled={busy}
                            aria-busy={busy}
                        >
                            {t(actionLabel)}
                        </button>
                    ) : (
                        <button
                            key="next-step"
                            type="button"
                            className="publication-creation__publish"
                            onClick={(event) => {
                                event.preventDefault();
                                onNext();
                            }}
                            disabled={busy}
                        >
                            {t('creationUi.next')}
                        </button>
                    )}
                </div>
            </form>
            <button
                ref={map.strip}
                type="button"
                className="publication-creation__map-return"
                id="creation-map-restore"
                hidden={!map.active}
                tabIndex={map.expanded ? 0 : -1}
                aria-hidden={!map.expanded || undefined}
                aria-label={t('creationUi.restoreForm')}
                aria-controls="creation-sheet"
                onClick={map.close}
                onPointerDown={(event) => map.pointerDown(event, false)}
                onPointerMove={map.pointerMove}
                onPointerUp={map.pointerUp}
                onPointerCancel={map.pointerCancel}
            >
                <span aria-hidden="true" />
                <span>
                    <Icon name="chevron-up" size={18} />
                    {t('creationUi.restoreForm')}
                </span>
            </button>
        </section>
    );
}
