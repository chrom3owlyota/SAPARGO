import { itemSizeLabel } from '../publications/itemSize';
import { PublicId } from '../components/PublicId';
import { PromotionCard } from '../promotions/PromotionCard';
import { activeEffects, listingTypes, nextExpiry, type Effect } from '../promotions/api';
import { DateInput, dateError } from '../components/DateInput';
import { RatingBadge } from '../components/RatingBadge';
import { useEffect, useState, type FormEvent } from 'react';
import { useSearchMapPanel } from '../navigation/useSearchMapPanel';
import { Link, useSearchParams } from 'react-router';
import { usePublicationLink } from '../navigation/publicationReturn';
import { useListDepth } from '../navigation/useListDepth';
import { useSearchReturn } from '../navigation/searchReturn';
import { SearchCover } from '../components/SearchCover';
import { useInfiniteQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { Avatar, DateTime, Field, Icon, Money, RouteTitle, State, today } from '../components/ui';
import { emptyPlace, PlaceInput, type PlaceValue } from '../components/PlaceInput';
import { FreeTransportCard } from '../free-transport/components';
import type { Cargo, FreeTransport, Page, Parcel, Place, Publication, Ride, Role, Trip } from '../types';
import { FavoriteButton } from '../components/Favorites';
import { PhotoPreview } from '../components/Photos';
import { BackLink } from '../components/Back';

const modes = ['passenger', 'parcel', 'freeTransport', 'rides', 'parcelOrders', 'cargo', 'animals'] as const;
export type Mode = (typeof modes)[number];
export const endpoints: Record<Mode, string> = {
    passenger: 'trips',
    parcel: 'trips',
    freeTransport: 'free-transports',
    rides: 'ride-requests',
    parcelOrders: 'parcel-orders',
    cargo: 'cargo-requests',
    animals: 'animal-requests',
};

const promotionTypes: Record<Mode, string> = {
    passenger: 'TRIP',
    parcel: 'TRIP',
    freeTransport: 'FREE_TRANSPORT',
    rides: 'RIDE_REQUEST',
    parcelOrders: 'PARCEL_ORDER',
    cargo: 'CARGO',
    animals: 'ANIMALS',
};

const placeFields = ['Key', 'Label', 'Name', 'Lat', 'Lon'] as const;
const cargoSorts = ['DEPARTURE', 'PUBLISHED', 'PRICE_ASC', 'PRICE_DESC'] as const;
const rideSorts = ['DEPARTURE', 'PUBLISHED', 'PASSENGERS_DESC', 'PASSENGERS_ASC'] as const;
function readPlace(params: URLSearchParams, name: string): PlaceValue {
    const key = params.get(`${name}Key`);
    const label = params.get(`${name}Label`) || params.get(`${name}Name`) || '';
    const lat = params.get(`${name}Lat`),
        lon = params.get(`${name}Lon`);
    const latitude = Number(lat),
        longitude = Number(lon);
    const located = !!lat && !!lon && Number.isFinite(latitude) && Number.isFinite(longitude);
    return {
        text: label,
        place: key
            ? {
                  label,
                  localityKey: key,
                  localityName: params.get(`${name}Name`) || label,
                  ...(located ? { latitude, longitude } : {}),
              }
            : null,
    };
}
function writePlace(next: URLSearchParams, name: string, place: Place) {
    next.set(`${name}Key`, place.localityKey);
    next.set(`${name}Label`, place.label);
    next.set(`${name}Name`, place.localityName);
    if (place.latitude != null && place.longitude != null) {
        next.set(`${name}Lat`, String(place.latitude));
        next.set(`${name}Lon`, String(place.longitude));
    }
}
function routeParams(params: URLSearchParams, start: Record<string, string>) {
    const next = new URLSearchParams(start);
    for (const name of ['from', 'to'])
        for (const field of placeFields) {
            const value = params.get(name + field);
            if (value) next.set(name + field, value);
        }
    for (const name of ['date', 'vehicleType', 'serviceCategory']) {
        const value = params.get(name);
        if (value) next.set(name, value);
    }
    return next;
}
function createType(mode: Mode, role: Role) {
    if (role === 'driver') return mode === 'rides' || mode === 'parcelOrders' ? 'trip' : 'free-transport';
    return mode === 'parcel'
        ? 'parcel'
        : mode === 'freeTransport'
          ? 'cargo'
          : mode === 'animals'
            ? 'animals'
            : 'ride';
}
function EmptyResults({ mode, role, params }: { mode: Mode; role: Role; params: URLSearchParams }) {
    const { t } = useLanguage();
    const type = createType(mode, role);
    return (
        <State state="empty" text="search.empty.lead">
            <div className="search-empty__actions">
                <Link
                    className="sg-btn sg-btn--primary"
                    to={`/create.html?${new URLSearchParams({ type, fromSearch: params.toString() })}`}
                >
                    <Icon name="plus" size={20} />
                    {t(`search.empty.create.${type}`)}
                </Link>
                {role === 'client' && (mode === 'passenger' || mode === 'parcel') && (
                    <Link
                        className="sg-btn sg-btn--outline"
                        to={`/?${routeParams(params, { view: 'search', mode: 'freeTransport' })}`}
                    >
                        {t('search.freeTransport.open')}
                    </Link>
                )}
            </div>
        </State>
    );
}
function filters(params: URLSearchParams) {
    return {
        from: readPlace(params, 'from'),
        to: readPlace(params, 'to'),
        area: readPlace(params, 'area'),
        date: params.get('date') || '',
        freeMode: params.get('freeMode') || '',
        vehicleType: params.get('vehicleType') || '',
        serviceCategory: params.get('serviceCategory') || '',
        minSeats: params.get('minSeats') || '',
        maxPrice: params.get('maxPrice') || '',
    };
}

export function PublicationCard({
    item,
    mode,
    effects,
}: {
    item: Publication;
    mode: Mode;
    effects?: Effect[];
}) {
    const { t, language } = useLanguage();
    const publicationLink = usePublicationLink();
    if (mode === 'freeTransport') return <FreeTransportCard item={item as FreeTransport} effects={effects} />;
    const trip = item as Trip,
        cargo = item as Cargo,
        parcel = item as Parcel,
        ride = item as Ride;
    const type =
        mode === 'animals' || cargo.requestType === 'ANIMALS'
            ? 'animals'
            : mode === 'cargo'
              ? 'cargo'
              : mode === 'parcelOrders'
                ? 'parcel'
                : mode === 'rides'
                  ? 'ride'
                  : 'trip';
    const person =
        type === 'trip'
            ? trip.driver
            : type === 'cargo' || type === 'animals'
              ? cargo.client
              : type === 'parcel'
                ? parcel.sender
                : ride.passenger;
    const price =
        type === 'trip'
            ? trip.pricePerPassenger
            : type === 'ride'
              ? ride.desiredPrice
              : type === 'cargo' || type === 'animals'
                ? cargo.budget
                : parcel.budget;
    return (
        <PromotionCard type={listingTypes[type]} id={item.id} effects={effects}>
            <div className="publication-tools">
                <PublicId value={item.publicId} />
                <FavoriteButton type={type} id={item.id} />
            </div>
            <div className="feed-card__top">
                <span className="sg-chip">{t(`orders.types.${type}`)}</span>
                {type === 'trip' && (
                    <span className="feed-card__flag">
                        {t('card.seatsFree', { count: trip.availableSeats })}
                    </span>
                )}
            </div>
            {type === 'trip' ? (
                <PhotoPreview ownerType="VEHICLE" ownerId={trip.vehicle?.id} />
            ) : type === 'cargo' || type === 'animals' ? (
                <PhotoPreview ownerType="CARGO_REQUEST" ownerId={item.id} />
            ) : type === 'parcel' ? (
                <PhotoPreview ownerType="PARCEL_ORDER" ownerId={item.id} />
            ) : null}
            <h3 className="sg-route">
                <RouteTitle from={item.from} to={item.to} />
            </h3>
            <p className="sg-muted">
                <DateTime
                    value={
                        type === 'parcel'
                            ? parcel.time
                                ? `${parcel.date}T${parcel.time}:00+06:00`
                                : parcel.date
                            : trip.departureAt
                    }
                    dateOnly={type === 'parcel' && !parcel.time}
                />
            </p>
            {(type === 'cargo' || type === 'parcel') &&
                itemSizeLabel(type === 'parcel' ? parcel : cargo, language) && (
                    <p className="feed-card__dimensions">
                        {itemSizeLabel(type === 'parcel' ? parcel : cargo, language)}
                    </p>
                )}
            {type === 'cargo' && <h4 className="feed-card__cargo-type">{cargo.cargoType}</h4>}
            {(type === 'cargo' || type === 'animals') && cargo.serviceCategory && (
                <span className="sg-chip feed-card__service">
                    <CatalogLabel kind="SERVICE_CATEGORY" code={cargo.serviceCategory} />
                </span>
            )}
            {type === 'animals' && (
                <h4 className="feed-card__cargo-type">
                    <CatalogLabel kind="ANIMAL_TYPE" code={cargo.animalType ?? ''} /> · {cargo.animalCount}
                </h4>
            )}
            {type === 'parcel' && <p className="my-row__description">{parcel.description}</p>}
            <div className="feed-card__person">
                <Avatar name={person.name} userId={person.id} />
                <span>{person.name}</span>
                <RatingBadge userId={person.id} />
            </div>
            <div className="feed-card__footer">
                <strong
                    className={`feed-card__price${mode === 'parcel' && trip.parcelPrice == null ? ' feed-card__price--muted' : ''}`}
                >
                    {mode === 'parcel' ? (
                        trip.parcelPrice == null ? (
                            t('card.parcelPriceNegotiable')
                        ) : (
                            <Money value={trip.parcelPrice} />
                        )
                    ) : (
                        <Money value={price} />
                    )}
                </strong>
                <Link
                    className="sg-btn sg-btn--outline sg-btn--sm feed-card__details"
                    to={publicationLink(`/details.html?type=${type}&id=${item.id}`)}
                >
                    {t('card.details')}
                </Link>
            </div>
        </PromotionCard>
    );
}

export default function SearchPage() {
    const [params, setParams] = useSearchParams();
    const { t } = useLanguage();
    const vehicleLabel = useCatalogLabel('VEHICLE_TYPE');
    const serviceLabel = useCatalogLabel('SERVICE_CATEGORY');
    const { role, isAdmin } = useSession();
    const searchReturn = useSearchReturn();
    const available: readonly Mode[] = isAdmin
        ? modes
        : role === 'driver'
          ? ['rides', 'parcelOrders', 'cargo', 'animals']
          : ['passenger', 'parcel', 'freeTransport', 'animals'];
    const requestedMode = params.get('mode') as Mode;
    const mode = available.includes(requestedMode) ? requestedMode : available[0];
    const title = t(
        `search.titles.${mode === 'animals' && (role === 'driver' || isAdmin) ? 'animalRequests' : mode}`,
    );
    const [draft, setDraft] = useState(() => filters(params));
    const [moreFilters, setMoreFilters] = useState(true);
    const map = useSearchMapPanel();
    const [errors, setErrors] = useState<Record<string, string>>({});
    useEffect(() => {
        const root = document.documentElement;
        const expandOnDesktop = () => {
            if (root.dataset.layout === 'desktop') {
                setMoreFilters(true);
                map.reset();
            }
        };
        const observer = new window.MutationObserver(expandOnDesktop);
        observer.observe(root, { attributes: true, attributeFilter: ['data-layout'] });
        expandOnDesktop();
        return () => observer.disconnect();
    }, []);
    const filterParams = new URLSearchParams(params);
    filterParams.delete('pages');
    filterParams.delete('sort');
    const filterQuery = filterParams.toString();
    useEffect(() => {
        setDraft(filters(new URLSearchParams(filterQuery)));
        setErrors({});
    }, [filterQuery]);
    const applied = filters(params);
    const seatFilter = mode === 'passenger' || mode === 'freeTransport' || mode === 'rides';
    const free = mode === 'freeTransport';
    const area = free && draft.freeMode === 'AREA';
    const rawSort = params.get('sort');
    const cargoMode = mode === 'cargo' || mode === 'animals';
    const sortable = cargoMode || mode === 'rides';
    const sorts: readonly string[] = mode === 'rides' ? rideSorts : cargoSorts;
    const vehicleOptions = useCatalogOptions(
        'VEHICLE_TYPE',
        mode === 'cargo' ? 'CARGO' : mode === 'passenger' || mode === 'rides' ? 'PASSENGER' : undefined,
    ).options;
    const serviceOptions = useCatalogOptions(
        'SERVICE_CATEGORY',
        mode === 'animals' ? 'ANIMALS' : 'CARGO',
    ).options;
    const sort = sortable && sorts.some((value) => value === rawSort) ? rawSort : null;
    const searchParams = {
        fromLocalityKey: free && applied.freeMode === 'AREA' ? undefined : applied.from.place?.localityKey,
        toLocalityKey: free && applied.freeMode === 'AREA' ? undefined : applied.to.place?.localityKey,
        date: applied.date,
        vehicleType: applied.vehicleType,
        serviceCategory: mode === 'cargo' || mode === 'animals' ? applied.serviceCategory : undefined,
        minSeats: seatFilter ? applied.minSeats : undefined,
        maxPrice: applied.maxPrice,
        mode: free ? applied.freeMode : mode === 'passenger' || mode === 'parcel' ? mode : undefined,
        areaLocalityKey: free && applied.freeMode === 'AREA' ? applied.area.place?.localityKey : undefined,
        sort: sort || undefined,
    };
    const results = useInfiniteQuery({
        queryKey: ['search', mode, searchParams],
        initialPageParam: 0,
        queryFn: async ({ pageParam, signal }) => {
            const page = await request<Page<Publication>>(
                query(`/api/${endpoints[mode]}`, { ...searchParams, page: pageParam, size: 9 }),
                { signal },
            );
            const effects = await activeEffects(
                promotionTypes[mode],
                page.items.map((item) => item.id),
                signal,
            );
            return { ...page, effects };
        },
        refetchInterval: (query) =>
            nextExpiry(
                (query.state.data?.pages ?? []).flatMap((page) =>
                    page.effects.map((effect) => effect.endsAt),
                ),
            ),
        getNextPageParam: (last, pages) =>
            pages.reduce((sum, page) => sum + page.items.length, 0) < last.totalElements
                ? last.page + 1
                : undefined,
    });
    const totalFound = results.isSuccess ? results.data.pages[0]?.totalElements : undefined;
    const loadMore = useListDepth(results);
    function submit(event: FormEvent) {
        event.preventDefault();
        const invalid: Record<string, string> = {};
        for (const name of area ? (['area'] as const) : (['from', 'to'] as const))
            if (draft[name].text.trim() && !draft[name].place) invalid[name] = 'choose_place';
        const dateProblem = dateError(draft.date, false, today());
        if (dateProblem) invalid.date = dateProblem;
        if (
            seatFilter &&
            draft.minSeats &&
            (!/^\d+$/.test(draft.minSeats) ||
                Number(draft.minSeats) < 1 ||
                Number(draft.minSeats) > 2147483647)
        )
            invalid.minSeats = 'out_of_range';
        if (draft.maxPrice && !/^\d{1,10}(\.\d{1,2})?$/.test(draft.maxPrice))
            invalid.maxPrice = 'invalid_money';
        setErrors(invalid);
        if (invalid.minSeats || invalid.maxPrice) setMoreFilters(true);
        const invalidField = Object.keys(invalid)[0];
        if (invalidField) {
            requestAnimationFrame(() => {
                const mobileDate =
                    invalidField === 'date' && document.documentElement.dataset.layout === 'mobile';
                document
                    .getElementById(mobileDate ? 'search-date-picker' : `search-${invalidField}`)
                    ?.focus();
            });
            return;
        }
        const next = new URLSearchParams({ view: 'search', mode });
        for (const name of area ? (['area'] as const) : (['from', 'to'] as const)) {
            const place = draft[name].place;
            if (place) writePlace(next, name, place);
        }
        for (const name of [
            'date',
            'vehicleType',
            'serviceCategory',
            'minSeats',
            'maxPrice',
            'freeMode',
        ] as const)
            if (
                draft[name] &&
                (name !== 'minSeats' || seatFilter) &&
                (name !== 'freeMode' || free) &&
                (name !== 'serviceCategory' || cargoMode)
            )
                next.set(name, draft[name]);
        if (sort) next.set('sort', sort);
        setParams(next);
        // Run after the router's normal scroll reset for the new query string.
        requestAnimationFrame(() =>
            requestAnimationFrame(() => {
                document.getElementById('search-results')?.scrollIntoView?.({
                    block: 'start',
                    behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
                });
            }),
        );
    }
    const placeField = (name: 'from' | 'to' | 'area') => (
        <Field
            id={`search-${name}`}
            name={name}
            label={name === 'area' ? 'freeTransport.area' : `search.${name}`}
            error={errors[name]}
            errorAbove
            reserveErrors={['choose_place']}
            className={`search-route__${name}`}
        >
            <PlaceInput
                id={`search-${name}`}
                value={draft[name]}
                error={errors[name]}
                onChange={(value) => {
                    setDraft({ ...draft, [name]: value });
                    if (errors[name]) setErrors((previous) => ({ ...previous, [name]: '' }));
                }}
            />
        </Field>
    );
    return (
        <div className="feed-app search-app">
            <section
                ref={map.page}
                className={`sg-container search-page${map.active ? ' search-page--map-active' : ''}${map.expanded ? ' search-page--map' : ''}`}
                id="search-page"
            >
                <div className="search-heading">
                    <div>
                        {!isAdmin && (
                            <p className="search-heading__context">{t(`dashboard.context.${role}`)}</p>
                        )}
                        <h1>{title}</h1>
                    </div>
                </div>
                <form className="search-layout" id="search-form" noValidate onSubmit={submit}>
                    <div className="search-map" id="search-map">
                        <SearchCover
                            from={area ? undefined : draft.from.place}
                            to={area ? undefined : draft.to.place}
                            area={area ? draft.area.place : undefined}
                            expanded={map.active}
                        />
                        <div className="search-mobile-heading">
                            <BackLink
                                className="search-back search-back--mobile sg-round-button"
                                to={searchReturn.href}
                                onClick={searchReturn.onClick}
                                aria-label={t('common.back')}
                            />
                            <h1>{title}</h1>
                        </div>
                    </div>
                    <div
                        ref={map.sheet}
                        className="search-sheet"
                        id="search-menu"
                        inert={map.expanded}
                        aria-hidden={map.expanded || undefined}
                        onPointerDown={(event) => map.pointerDown(event, true)}
                        onPointerMove={map.pointerMove}
                        onPointerUp={map.pointerUp}
                        onTransitionEnd={map.transitionEnd}
                        onPointerCancel={map.pointerCancel}
                    >
                        <button
                            ref={map.handle}
                            type="button"
                            className="search-sheet__handle"
                            id="search-map-toggle"
                            aria-label={t('search.design.expandMap')}
                            title={t('search.design.expandMap')}
                            aria-expanded={map.active}
                            aria-controls="search-map"
                            onClick={map.activateHandle}
                        />
                        <div
                            className="feed-modes search-modes"
                            role="radiogroup"
                            aria-label={t('feed.lookingFor')}
                        >
                            {available.map((value) => (
                                <button
                                    key={value}
                                    type="button"
                                    className={`feed-mode${mode === value ? ' is-active' : ''}`}
                                    role="radio"
                                    aria-checked={mode === value}
                                    data-mode={value}
                                    onClick={() =>
                                        setParams(routeParams(params, { view: 'search', mode: value }))
                                    }
                                >
                                    {t(
                                        isAdmin &&
                                            (value === 'rides' ||
                                                value === 'parcelOrders' ||
                                                value === 'parcel')
                                            ? `adminWorkspace.searchModes.${value}`
                                            : `dashboard.searchModes.${value}`,
                                    )}
                                </button>
                            ))}
                        </div>
                        <section className="search-route search-panel" aria-labelledby="search-route-title">
                            <h2 className="search-step" id="search-route-title">
                                <span className="search-step__number" aria-hidden="true">
                                    1
                                </span>
                                {t('search.design.route')}
                            </h2>
                            {free && (
                                <Field
                                    id="search-free-mode"
                                    label="freeTransport.mode"
                                    className="search-route__mode"
                                >
                                    <select
                                        className="sg-select"
                                        id="search-free-mode"
                                        value={draft.freeMode}
                                        onChange={(event) =>
                                            setDraft({ ...draft, freeMode: event.target.value })
                                        }
                                    >
                                        <option value="">{t('freeTransport.anyMode')}</option>
                                        {['ROUTE', 'AREA'].map((value) => (
                                            <option key={value} value={value}>
                                                {t(`freeTransport.modes.${value}`)}
                                            </option>
                                        ))}
                                    </select>
                                </Field>
                            )}
                            {area ? (
                                placeField('area')
                            ) : (
                                <div className="search-route__fields sg-route-fields">
                                    {placeField('from')}
                                    <button
                                        type="button"
                                        className="sg-icon-btn search-route__swap"
                                        id="search-swap"
                                        aria-label={t('search.swap')}
                                        title={t('search.swap')}
                                        onClick={() => {
                                            setDraft({ ...draft, from: draft.to, to: draft.from });
                                            setErrors((previous) => ({ ...previous, from: '', to: '' }));
                                        }}
                                    >
                                        <Icon name="swap" size={20} />
                                    </button>
                                    {placeField('to')}
                                </div>
                            )}
                        </section>
                        <section className="search-when search-panel" aria-labelledby="search-when-title">
                            <h2 className="search-step" id="search-when-title">
                                <span className="search-step__number" aria-hidden="true">
                                    2
                                </span>
                                {t('search.design.when')}
                            </h2>
                            <Field
                                id="search-date"
                                name="date"
                                label="search.date"
                                error={errors.date}
                                reserveErrors={[
                                    'invalid_date',
                                    'date_not_past',
                                    'date_out_of_range',
                                    'date_too_far',
                                ]}
                            >
                                <DateInput
                                    id="search-date"
                                    value={draft.date}
                                    min={today()}
                                    error={errors.date}
                                    compactOnMobile
                                    onError={(date) => setErrors((previous) => ({ ...previous, date }))}
                                    onChange={(date) => setDraft({ ...draft, date })}
                                />
                            </Field>
                        </section>
                        <section
                            className="search-filters search-panel"
                            aria-labelledby="search-filters-title"
                        >
                            <div className="search-filters__head">
                                <h2 className="search-step" id="search-filters-title">
                                    <span className="search-step__number" aria-hidden="true">
                                        3
                                    </span>
                                    {t('search.design.filters')}
                                </h2>
                                <button
                                    type="button"
                                    className="search-filters-toggle sg-btn--outline"
                                    aria-expanded={moreFilters}
                                    aria-controls="extra-filters"
                                    onClick={() => setMoreFilters(!moreFilters)}
                                >
                                    {t(moreFilters ? 'search.design.hide' : 'search.design.show')}
                                </button>
                            </div>
                            <div id="extra-filters" className="search-filters__fields" hidden={!moreFilters}>
                                {(seatFilter
                                    ? (['minSeats', 'maxPrice'] as const)
                                    : (['maxPrice'] as const)
                                ).map((name) => (
                                    <Field
                                        key={name}
                                        id={`search-${name}`}
                                        name={name}
                                        label={
                                            name === 'minSeats' && mode === 'rides'
                                                ? 'search.minPassengers'
                                                : `search.${name}`
                                        }
                                        error={errors[name]}
                                        reserveErrors={
                                            name === 'minSeats' ? ['out_of_range'] : ['invalid_money']
                                        }
                                    >
                                        <input
                                            className="sg-input"
                                            id={`search-${name}`}
                                            type="number"
                                            inputMode={name === 'minSeats' ? 'numeric' : 'decimal'}
                                            min={name === 'minSeats' ? '1' : '0'}
                                            step={name === 'minSeats' ? '1' : '0.01'}
                                            value={draft[name]}
                                            aria-invalid={!!errors[name]}
                                            aria-describedby={
                                                errors[name] ? `search-${name}-error` : undefined
                                            }
                                            onChange={(event) =>
                                                setDraft({ ...draft, [name]: event.target.value })
                                            }
                                            placeholder={t(`search.${name}Placeholder`)}
                                        />
                                    </Field>
                                ))}
                                <Field
                                    id="search-vehicle"
                                    label="search.vehicleType"
                                    className="search-filters__vehicle"
                                >
                                    <select
                                        className="sg-select"
                                        id="search-vehicle"
                                        value={draft.vehicleType}
                                        onChange={(event) =>
                                            setDraft({ ...draft, vehicleType: event.target.value })
                                        }
                                    >
                                        <option value="">
                                            {t(
                                                mode === 'cargo'
                                                    ? 'search.anyVehicle'
                                                    : 'search.anyTripVehicle',
                                            )}
                                        </option>
                                        {vehicleOptions.map((option) => (
                                            <option key={option.value} value={option.value}>
                                                {option.label}
                                            </option>
                                        ))}
                                    </select>
                                </Field>
                                {cargoMode && serviceOptions.length > 0 && (
                                    <Field
                                        id="search-service"
                                        label="fields.serviceCategory"
                                        className="search-filters__vehicle"
                                    >
                                        <select
                                            className="sg-select"
                                            id="search-service"
                                            value={draft.serviceCategory}
                                            onChange={(event) =>
                                                setDraft({ ...draft, serviceCategory: event.target.value })
                                            }
                                        >
                                            <option value="">{t('search.anyServiceCategory')}</option>
                                            {serviceOptions.map((option) => (
                                                <option key={option.value} value={option.value}>
                                                    {option.label}
                                                </option>
                                            ))}
                                        </select>
                                    </Field>
                                )}
                            </div>
                        </section>
                    </div>
                    <div
                        className="search-submit-bar"
                        inert={map.active}
                        aria-hidden={map.active || undefined}
                    >
                        <button type="submit" className="sg-btn search-submit" id="search-submit">
                            {totalFound !== undefined && (
                                <span
                                    className="search-submit__count"
                                    role="status"
                                    aria-label={t('search.foundCount', { count: totalFound })}
                                >
                                    {totalFound}
                                </span>
                            )}
                            <Icon name="search" size={20} />
                            {t('search.submit')}
                        </button>
                    </div>
                </form>
                <button
                    ref={map.strip}
                    type="button"
                    className="search-map-island"
                    id="search-map-restore"
                    hidden={!map.active}
                    tabIndex={map.expanded ? 0 : -1}
                    aria-hidden={!map.expanded || undefined}
                    aria-label={t('search.design.restoreSearch')}
                    aria-expanded={!map.expanded}
                    aria-controls="search-menu"
                    onClick={map.close}
                    onPointerDown={(event) => map.pointerDown(event, false)}
                    onPointerMove={map.pointerMove}
                    onPointerUp={map.pointerUp}
                    onPointerCancel={map.pointerCancel}
                >
                    <span className="search-map-island__handle" aria-hidden="true" />
                    <span>
                        <Icon name="chevron-up" size={18} />
                        {t('search.design.searchOptions')}
                    </span>
                </button>
                <div
                    className="search-results-area"
                    id="search-results"
                    inert={map.active}
                    aria-hidden={map.active || undefined}
                >
                    <div className="search-applied" aria-label={t('search.appliedFilters')}>
                        {applied.date && (
                            <span className="sg-chip">
                                <DateTime value={applied.date} numeric />
                            </span>
                        )}
                        {applied.vehicleType && (
                            <span className="sg-chip">{vehicleLabel(applied.vehicleType)}</span>
                        )}
                        {cargoMode && applied.serviceCategory && (
                            <span className="sg-chip">{serviceLabel(applied.serviceCategory)}</span>
                        )}
                        {seatFilter && applied.minSeats && (
                            <span className="sg-chip">
                                {t(mode === 'rides' ? 'search.minPassengers' : 'search.minSeats')}:{' '}
                                {applied.minSeats}
                            </span>
                        )}
                        {applied.maxPrice && (
                            <span className="sg-chip">
                                {t('search.maxPrice')}: <Money value={applied.maxPrice} />
                            </span>
                        )}
                        {free && applied.freeMode && (
                            <span className="sg-chip">{t(`freeTransport.modes.${applied.freeMode}`)}</span>
                        )}
                    </div>
                    <div className="feed-results">
                        <div className="feed-results__head">
                            <div>
                                <h2>{t(`feed.titles.${mode}`)}</h2>
                                <p className="sg-muted">{t(`feed.subtitles.${mode}`)}</p>
                                {role === 'client' && (mode === 'passenger' || mode === 'parcel') && (
                                    <p className="search-free-hint">
                                        {t('search.freeTransport.hint')}{' '}
                                        <Link
                                            to={`/?${routeParams(params, { view: 'search', mode: 'freeTransport' })}`}
                                        >
                                            {t('search.freeTransport.open')}
                                        </Link>
                                    </p>
                                )}
                            </div>
                            {sortable && (
                                <label className="search-sort">
                                    <span className="sg-label">{t('search.sort.label')}</span>
                                    <select
                                        className="sg-select"
                                        id="search-sort"
                                        value={sort || 'DEPARTURE'}
                                        onChange={(event) => {
                                            const next = new URLSearchParams(params);
                                            next.delete('pages');
                                            if (event.target.value === 'DEPARTURE') next.delete('sort');
                                            else next.set('sort', event.target.value);
                                            setParams(next);
                                        }}
                                    >
                                        {sorts.map((value) => (
                                            <option key={value} value={value}>
                                                {t(`search.sort.${mode === 'rides' ? 'rides.' : ''}${value}`)}
                                            </option>
                                        ))}
                                    </select>
                                </label>
                            )}
                            <button
                                className="sg-btn sg-btn--ghost sg-btn--sm"
                                onClick={() => {
                                    setDraft({
                                        ...filters(new URLSearchParams()),
                                        from: emptyPlace(),
                                        to: emptyPlace(),
                                        area: emptyPlace(),
                                    });
                                    setParams({ view: 'search', mode });
                                }}
                            >
                                {t('search.reset')}
                            </button>
                        </div>
                        <div className="feed-grid" id="results" aria-live="polite">
                            {results.isPending ? (
                                <State />
                            ) : results.isError ? (
                                <State state="error" retry={() => void results.refetch()} />
                            ) : results.data.pages[0].totalElements === 0 ? (
                                <EmptyResults mode={mode} role={role} params={params} />
                            ) : (
                                results.data.pages.flatMap((page) =>
                                    page.items.map((item) => (
                                        <PublicationCard
                                            key={item.id}
                                            item={item}
                                            mode={mode}
                                            effects={page.effects.filter(
                                                (effect) => effect.listingId === item.id,
                                            )}
                                        />
                                    )),
                                )
                            )}
                        </div>
                        {results.hasNextPage && (
                            <div className="feed-more">
                                <button
                                    className="sg-btn sg-btn--outline"
                                    disabled={results.isFetchingNextPage}
                                    onClick={() => void loadMore()}
                                >
                                    {t('feed.loadMore')}
                                </button>
                            </div>
                        )}
                    </div>
                </div>
            </section>
        </div>
    );
}
import { CatalogLabel, useCatalogLabel, useCatalogOptions } from '../components/Catalog';
