import { useQuery } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Guest, State } from '../components/ui';
import { BackButton } from '../components/Back';
import { query, request } from '../api';
import type { Page } from '../types';
import { mapActivity, type MyActivity } from './activity';
import { OrderCard, type OrderRecord } from './OrderCard';
import { listPage } from '../navigation/publicationReturn';

export function useOrders(scope = 'active', publications = false, page = 0, size = 20) {
    const { account, role } = useSession();
    return useQuery<Page<OrderRecord>>({
        queryKey: ['orders', account?.id, role, scope, publications, page, size],
        enabled: !!account,
        queryFn: async ({ signal }) => {
            const result = await request<Page<MyActivity>>(
                query('/api/my/activity', {
                    role,
                    scope,
                    section: publications ? 'publications' : 'orders',
                    page,
                    size,
                }),
                { signal },
            );
            return { ...result, items: result.items.map(mapActivity) };
        },
    });
}
export function Orders({
    scope = 'active',
    publications = false,
    limit,
}: {
    scope?: string;
    publications?: boolean;
    limit?: number;
}) {
    const { account } = useSession();
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const page = limit ? 0 : listPage(params.get('page'));
    const setPage = (value: number) => {
        const next = new URLSearchParams(params);
        if (value) next.set('page', String(value));
        else next.delete('page');
        setParams(next);
    };
    const orders = useOrders(scope, publications, page, limit ?? 20);
    if (!account) return <Guest next="/?view=my" />;
    if (orders.isPending) return <State />;
    if (orders.isError)
        return <State state="error" text="orders.loadError" retry={() => void orders.refetch()} />;
    const records = orders.data.items;
    if (!records.length)
        return (
            <State
                state="empty"
                title={
                    scope === 'history'
                        ? 'orders.emptyHistory'
                        : publications
                          ? 'orders.emptyPublications'
                          : 'orders.emptyActive'
                }
                text={
                    scope === 'history'
                        ? 'my.empty.historyText'
                        : publications
                          ? 'orders.publishHint'
                          : 'orders.emptyHint'
                }
            >
                {scope !== 'history' && (
                    <Link
                        className="sg-btn sg-btn--outline"
                        to={publications ? '/create.html' : '/?view=search'}
                    >
                        {t(publications ? 'nav.create' : 'nav.search')}
                    </Link>
                )}
            </State>
        );
    return (
        <div className="orders-list">
            {records.map((record) => (
                <OrderCard key={record.id} record={record} />
            ))}
            {!limit && orders.data.totalElements > orders.data.size && (
                <nav className="review-pages" aria-label={t('future.pagination')}>
                    <BackButton
                        className="sg-btn sg-btn--outline"
                        label={t('future.previous')}
                        disabled={!page}
                        onClick={() => setPage(page - 1)}
                    />
                    <span>{t('future.pageNumber', { page: page + 1 })}</span>
                    <button
                        className="sg-btn sg-btn--outline"
                        disabled={(page + 1) * orders.data.size >= orders.data.totalElements}
                        onClick={() => setPage(page + 1)}
                    >
                        {t('future.next')}
                    </button>
                </nav>
            )}
        </div>
    );
}
