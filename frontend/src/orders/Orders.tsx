import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Guest, State } from '../components/ui';
import { loadOrders } from './load-orders';
import { OrderCard, type OrderRecord } from './OrderCard';

export function useOrders(scope = 'active') {
    const { account, role } = useSession();
    return useQuery<{ orders: OrderRecord[]; publications: OrderRecord[] }>({
        queryKey: ['orders', account?.id, role, scope],
        enabled: !!account,
        queryFn: ({ signal }) => loadOrders(account, role, scope, signal),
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
    const orders = useOrders(scope);
    if (!account) return <Guest next="/?view=my" />;
    if (orders.isPending) return <State />;
    if (orders.isError)
        return <State state="error" text="orders.loadError" retry={() => void orders.refetch()} />;
    const records = publications ? orders.data.publications : orders.data.orders;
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
            {records.slice(0, limit).map((record) => (
                <OrderCard key={record.id} record={record} />
            ))}
        </div>
    );
}
