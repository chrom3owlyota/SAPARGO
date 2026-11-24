import { Link, useNavigate } from 'react-router';
import { useState } from 'react';
import { useFavorites, FavoriteButton, type Favorite, type FavoriteState } from '../components/Favorites';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { request } from '../api';
import { FormError, Guest, Money, State } from '../components/ui';
import { usePublicationLink } from '../navigation/publicationReturn';
import { Price } from '../free-transport/components';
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
    EXPIRED: 'waiting',
    DELETED: 'danger',
};
function favoriteLabel(item: Favorite) {
    return item.listingType === 'CARGO_REQUEST' && item.requestType
        ? `favorites.kinds.${item.requestType}`
        : `favorites.types.${item.listingType}`;
}
function favoriteType(item: Favorite) {
    return item.requestType === 'ANIMALS' ? 'animals' : types[item.listingType];
}
export default function FavoritesPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const favorites = useFavorites();
    const navigate = useNavigate();
    const publicationLink = usePublicationLink();
    const [error, setError] = useState<unknown>();
    async function openParcel(item: Favorite) {
        try {
            const parcel = await request<{ tripId: string }>(`/api/parcel-requests/${item.listingId}`);
            navigate(publicationLink(`/details.html?type=trip&id=${parcel.tripId}`));
        } catch (caught) {
            setError(caught);
        }
    }
    return (
        <div className="sg-page">
            <div className="sg-container account-section">
                <h1>{t('future.favorites.title')}</h1>
                {!account ? (
                    <Guest next="/favorites.html" />
                ) : favorites.isPending ? (
                    <State />
                ) : favorites.isError ? (
                    <State state="error" retry={() => void favorites.refetch()} />
                ) : !favorites.data.length ? (
                    <State state="empty" title="favorites.empty" />
                ) : (
                    <div className="integration-list">
                        {favorites.data.map((item) => (
                            <article className="sg-card integration-card" key={item.id}>
                                <div className="integration-row">
                                    <strong>{t(favoriteLabel(item))}</strong>
                                    <FavoriteButton id={item.listingId} entry={item} />
                                </div>
                                {item.state && (
                                    <p>
                                        <span className={`sg-status sg-status--${stateTones[item.state]}`}>
                                            {t(`favorites.states.${item.state}`)}
                                        </span>
                                    </p>
                                )}
                                {item.available ? (
                                    <>
                                        <p>
                                            {item.from}
                                            {item.to ? ` → ${item.to}` : ''}
                                        </p>
                                        <p>
                                            {item.listingType === 'FREE_TRANSPORT' && item.priceUnit ? (
                                                <Price
                                                    item={{ price: item.price, priceUnit: item.priceUnit }}
                                                />
                                            ) : (
                                                <Money value={item.price} />
                                            )}
                                        </p>
                                        {item.listingType === 'PARCEL_REQUEST' ? (
                                            <button
                                                className="sg-btn sg-btn--outline"
                                                onClick={() => void openParcel(item)}
                                            >
                                                {t('my.open')}
                                            </button>
                                        ) : (
                                            <Link
                                                className="sg-btn sg-btn--outline"
                                                to={publicationLink(
                                                    `/details.html?type=${favoriteType(item)}&id=${item.listingId}`,
                                                )}
                                            >
                                                {t('my.open')}
                                            </Link>
                                        )}
                                    </>
                                ) : (
                                    <p>{t('favorites.unavailable')}</p>
                                )}
                            </article>
                        ))}
                    </div>
                )}
                <FormError error={error} />
            </div>
        </div>
    );
}
