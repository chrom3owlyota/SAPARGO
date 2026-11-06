import type { ReactNode } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { activeEffects, nextExpiry, type Effect } from './api';

function useEffects(type: string, id: string, effects?: Effect[]) {
    const single = useQuery({
        queryKey: ['promotions', 'active', type, id],
        enabled: effects === undefined,
        queryFn: ({ signal }) => activeEffects(type, [id], signal),
        refetchInterval: (query) => nextExpiry((query.state.data ?? []).map((effect) => effect.endsAt)),
    });
    return (effects ?? single.data ?? []).filter((effect) => Date.parse(effect.endsAt) > Date.now());
}

function Badges({ effects }: { effects: Effect[] }) {
    const { t } = useLanguage();
    if (!effects.length) return null;
    return (
        <div className="promo-badges">
            {effects.map((effect) => (
                <span key={effect.kind} className={'sg-chip promo-' + effect.kind.toLowerCase()}>
                    {t('promotion.badges.' + effect.kind)}
                </span>
            ))}
        </div>
    );
}

export function ListingBadges({ type, id }: { type: string; id: string }) {
    return <Badges effects={useEffects(type, id)} />;
}

export function PromotionCard({
    type,
    id,
    effects,
    children,
}: {
    type: string;
    id: string;
    effects?: Effect[];
    children: ReactNode;
}) {
    const active = useEffects(type, id, effects);
    const highlighted = active.some((effect) => effect.kind === 'HIGHLIGHT');
    return (
        <article className={'sg-card feed-card feed-card--linked' + (highlighted ? ' promo-highlight' : '')}>
            <Badges effects={active} />
            {children}
        </article>
    );
}
