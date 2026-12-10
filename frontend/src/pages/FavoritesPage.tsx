import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { useEffect, useState, type ReactNode } from 'react';
import { useFavorites, FavoriteButton, type Favorite, type FavoriteState } from '../components/Favorites';
import { useSession } from '../session';
import { locales, useLanguage } from '../i18n';
import { request } from '../api';
import { DateTime, FormError, Guest, Icon, Money, State } from '../components/ui';
import { usePublicationLink } from '../navigation/publicationReturn';
import { Price } from '../free-transport/components';
import { SectionTitle } from '../components/SectionTitle';

const types: Record<string, string> = {
    TRIP: 'trip',
    CARGO_REQUEST: 'cargo',
    PARCEL_ORDER: 'parcel',
    RIDE_REQUEST: 'ride',
    FREE_TRANSPORT: 'free-transport',
};
const stateTones: Record<FavoriteState, string> = {
    ACTIVE: 'active',
    WITHDRAWN: 'muted',
    COMPLETED: 'neutral',
    EXPIRED: 'muted',
    DELETED: 'danger',
};
const mainFilters = ['all', 'cargo', 'passengers'];
const extraFilters = ['trips', 'parcels', 'animals', 'transport'];
const icons: Record<string, string> = {
    cargo: 'package',
    passengers: 'user',
    trips: 'car',
    parcels: 'bag',
    animals: 'paw',
    transport: 'truck',
};
const scrollKey = 'sapargo.favorites.scroll';

function favoriteLabel(item: Favorite) {
    return item.listingType === 'CARGO_REQUEST' && item.requestType
        ? `favorites.kinds.${item.requestType}`
        : `favorites.types.${item.listingType}`;
}
function favoriteType(item: Favorite) {
    return item.requestType === 'ANIMALS' ? 'animals' : types[item.listingType];
}
function favoriteCategory(item: Favorite) {
    if (item.listingType === 'CARGO_REQUEST') return item.requestType === 'ANIMALS' ? 'animals' : 'cargo';
    if (item.listingType === 'RIDE_REQUEST') return 'passengers';
    if (item.listingType === 'TRIP') return 'trips';
    if (item.listingType === 'FREE_TRANSPORT') return 'transport';
    return 'parcels';
}
function isActive(item: Favorite) {
    return item.available && (!item.state || item.state === 'ACTIVE');
}
function saveScroll(path: string) {
    try {
        sessionStorage.setItem(scrollKey, JSON.stringify({ path, top: window.scrollY }));
    } catch {
        return;
    }
}
function takeScroll(path: string) {
    try {
        const saved = JSON.parse(sessionStorage.getItem(scrollKey) || 'null');
        sessionStorage.removeItem(scrollKey);
        return saved && saved.path === path && Number.isFinite(saved.top) ? Number(saved.top) : null;
    } catch {
        return null;
    }
}

function FavoriteCard({ item, onOpen }: { item: Favorite; onOpen: (item: Favorite) => void }) {
    const { t, language } = useLanguage();
    const publicationLink = usePublicationLink();
    const category = favoriteCategory(item);
    const active = isActive(item);
    const tone = ['passengers', 'trips'].includes(category) ? 'cool' : 'warm';
    const details: ReactNode[] = [];
    if (item.departureAt)
        details.push(
            <span key="departure">
                {t('favorites.departure')} <DateTime value={item.departureAt} />
            </span>,
        );
    else if (item.date)
        details.push(
            <span key="departure">
                {t('favorites.departure')} <DateTime value={item.date} dateOnly />
            </span>,
        );
    if (item.weightKg != null)
        details.push(
            <span key="weight">
                {t('favorites.weight', {
                    weight: new Intl.NumberFormat(locales[language]).format(Number(item.weightKg)),
                })}
            </span>,
        );
    if (item.passengers != null)
        details.push(<span key="passengers">{t('card.passengers', { count: item.passengers })}</span>);
    if (item.offeredSeats != null)
        details.push(<span key="seats">{t('favorites.seats', { count: item.offeredSeats })}</span>);
    return (
        <article className={`favorite-card${active ? '' : ' is-muted'}`}>
            <span className={`favorite-card__icon favorite-card__icon--${tone}`} aria-hidden="true">
                <Icon name={icons[category]} size={20} />
            </span>
            <div className="favorite-card__title">
                <span className="favorite-card__type">{t(favoriteLabel(item))}</span>
                <h2
                    className="favorite-card__route"
                    title={item.available ? [item.from, item.to].filter(Boolean).join(' → ') : undefined}
                >
                    {item.available ? (
                        <>
                            <span>{item.from}</span>
                            {item.to && (
                                <>
                                    <Icon name="arrow-right" size={16} />
                                    <span>{item.to}</span>
                                </>
                            )}
                        </>
                    ) : (
                        t('favorites.unavailable')
                    )}
                </h2>
            </div>
            <FavoriteButton id={item.listingId} entry={item} />
            <div className="favorite-card__meta">
                {item.state && (
                    <span className={`sg-status sg-status--${stateTones[item.state]}`}>
                        {t(`favorites.states.${item.state}`)}
                    </span>
                )}
                {details.length > 0 && <span className="favorite-card__details">{details}</span>}
            </div>
            {item.available && (
                <div className="favorite-card__foot">
                    <strong className="favorite-card__price">
                        {item.listingType === 'FREE_TRANSPORT' && item.priceUnit ? (
                            <Price item={{ price: item.price, priceUnit: item.priceUnit }} />
                        ) : item.price != null ? (
                            <Money value={item.price} />
                        ) : (
                            t('card.priceNotSet')
                        )}
                    </strong>
                    {active &&
                        (item.listingType === 'PARCEL_REQUEST' ? (
                            <button
                                type="button"
                                className="sg-btn sg-btn--outline favorite-card__open"
                                onClick={() => onOpen(item)}
                            >
                                {t('my.open')}
                            </button>
                        ) : (
                            <Link
                                className="sg-btn sg-btn--outline favorite-card__open"
                                to={publicationLink(
                                    `/details.html?type=${favoriteType(item)}&id=${item.listingId}`,
                                )}
                                onClick={() => onOpen(item)}
                            >
                                {t('my.open')}
                            </Link>
                        ))}
                </div>
            )}
        </article>
    );
}

export default function FavoritesPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const favorites = useFavorites();
    const navigate = useNavigate();
    const location = useLocation();
    const [params, setParams] = useSearchParams();
    const publicationLink = usePublicationLink();
    const [error, setError] = useState<unknown>();
    const path = location.pathname + location.search;
    const items = favorites.data || [];
    const counts: Record<string, number> = { all: items.length };
    for (const item of items) {
        const category = favoriteCategory(item);
        counts[category] = (counts[category] || 0) + 1;
    }
    const requested = params.get('filter') || 'all';
    const filter = [...mainFilters, ...extraFilters].includes(requested) ? requested : 'all';
    const filters = [...mainFilters, ...extraFilters.filter((name) => counts[name] || name === filter)];
    const visible = filter === 'all' ? items : items.filter((item) => favoriteCategory(item) === filter);
    const ready = favorites.isSuccess;

    useEffect(() => {
        if (!ready) return;
        const top = takeScroll(path);
        if (top == null) return;
        let second = 0;
        const first = window.requestAnimationFrame(() => {
            second = window.requestAnimationFrame(() => window.scrollTo({ top, behavior: 'instant' }));
        });
        return () => {
            window.cancelAnimationFrame(first);
            window.cancelAnimationFrame(second);
        };
    }, [ready, path]);

    function choose(name: string) {
        const next = new URLSearchParams(params);
        if (name === 'all') next.delete('filter');
        else next.set('filter', name);
        setParams(next, { replace: true });
    }
    async function open(item: Favorite) {
        saveScroll(path);
        if (item.listingType !== 'PARCEL_REQUEST') return;
        try {
            const parcel = await request<{ tripId: string }>(`/api/parcel-requests/${item.listingId}`);
            navigate(publicationLink(`/details.html?type=trip&id=${parcel.tripId}`));
        } catch (caught) {
            setError(caught);
        }
    }
    return (
        <div className="sg-page favorites-page">
            <div className="sg-container account-section">
                <div className="favorites-head">
                    <SectionTitle fallback="/profile.html">{t('future.favorites.title')}</SectionTitle>
                    {ready && (
                        <span className="favorites-head__count">
                            <span className="favorites-head__full">
                                {t('favorites.count', { count: items.length })}
                            </span>
                            <span className="favorites-head__short">{items.length}</span>
                        </span>
                    )}
                </div>
                {!account ? (
                    <Guest next="/favorites.html" />
                ) : favorites.isPending ? (
                    <State />
                ) : favorites.isError ? (
                    <State state="error" retry={() => void favorites.refetch()} />
                ) : !items.length ? (
                    <State state="empty" title="favorites.empty" />
                ) : (
                    <>
                        <div
                            className="favorites-filters"
                            role="group"
                            aria-label={t('favorites.filtersLabel')}
                        >
                            {filters.map((name) => (
                                <button
                                    key={name}
                                    type="button"
                                    className={`favorites-filter${filter === name ? ' is-active' : ''}`}
                                    aria-pressed={filter === name}
                                    onClick={() => choose(name)}
                                >
                                    {t(`favorites.filters.${name}`)} · {counts[name] || 0}
                                </button>
                            ))}
                        </div>
                        {visible.length ? (
                            <div className="favorites-grid">
                                {visible.map((item) => (
                                    <FavoriteCard
                                        key={item.id}
                                        item={item}
                                        onOpen={(entry) => void open(entry)}
                                    />
                                ))}
                            </div>
                        ) : (
                            <State state="empty" title="favorites.emptyCategory" />
                        )}
                    </>
                )}
                <FormError error={error} />
            </div>
        </div>
    );
}
