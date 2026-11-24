import { lazy, Suspense } from 'react';
import { useLanguage } from '../i18n';
import type { Place } from '../types';
import { MapBoundary } from './MapBoundary';
import { Money } from './ui';

const Map = lazy(async () => ({ default: (await import('./RouteMap')).RouteMap }));
const located = (place?: Place | null) => place?.latitude != null && place?.longitude != null;

export function SearchCover({
    from,
    to,
    area,
    prices,
}: {
    from?: Place | null;
    to?: Place | null;
    area?: Place | null;
    prices: (string | number)[];
}) {
    const { t } = useLanguage();
    const illustration = (
        <div className="search-cover__illustration" aria-hidden="true">
            <svg
                className="search-cover__desktop"
                viewBox="0 0 1200 380"
                preserveAspectRatio="none"
                fill="none"
            >
                <path fill="#e8d5be" d="m347 116 84-85 39 52 56-62 85 95H347ZM1075 53l64-53 85 53h-149Z" />
                <path fill="#eadbc9" d="M0 311c198-30 279 10 452-2 226-16 358-62 748-15v86H0v-69Z" />
                <path fill="#cfe3e6" d="M959 139c71-19 156-12 241 10v163c-84 8-157-25-209-80l-32-93Z" />
                <path
                    className="search-cover__road-edge"
                    d="M462 286c115 14 169-87 309-86 115 1 137-39 209-84"
                />
                <path className="search-cover__road" d="M462 286c115 14 169-87 309-86 115 1 137-39 209-84" />
                <circle cx="462" cy="286" r="11" fill="white" stroke="#bc4616" strokeWidth="5" />
                <circle cx="980" cy="116" r="12" fill="#201d19" />
                <circle cx="980" cy="116" r="4" fill="white" />
            </svg>
            <svg
                className="search-cover__mobile"
                viewBox="0 0 390 244"
                preserveAspectRatio="none"
                fill="none"
            >
                <path fill="#e8d5be" d="M0 56 33 7l31 49H0Zm46-28L84 0l24 28H46ZM292 14l38-42 40 42h-78Z" />
                <path fill="#eadbc9" d="M0 201c43-17 86 2 134-5 87-15 170-30 256-4v52H0v-43Z" />
                <path fill="#cfe3e6" d="M265 107c34-15 87-12 125 5v89c-45 14-86-10-117-50l-8-44Z" />
                <path className="search-cover__road-edge" d="M83 202c40 1 58-56 93-62 48-6 68-46 102-64" />
                <path className="search-cover__road" d="M83 202c40 1 58-56 93-62 48-6 68-46 102-64" />
                <circle cx="83" cy="202" r="7" fill="white" stroke="#bc4616" strokeWidth="3.5" />
                <circle cx="278" cy="76" r="8" fill="#201d19" />
                <circle cx="278" cy="76" r="2.7" fill="white" />
            </svg>
            {from && <span className="search-cover__city search-cover__city--from">{from.localityName}</span>}
            {to && <span className="search-cover__city search-cover__city--to">{to.localityName}</span>}
            {prices.slice(0, 3).map((price, index) => (
                <span className={`search-cover__price search-cover__price--${index + 1}`} key={index}>
                    <Money value={price} />
                </span>
            ))}
        </div>
    );
    return (
        <div className="search-cover">
            {located(from) || located(to) || located(area) ? (
                <MapBoundary>
                    <Suspense fallback={illustration}>
                        <Map from={from} to={to} area={area} variant="search" />
                    </Suspense>
                </MapBoundary>
            ) : (
                illustration
            )}
            <span className="sg-visually-hidden">{t('search.design.mapDescription')}</span>
        </div>
    );
}
