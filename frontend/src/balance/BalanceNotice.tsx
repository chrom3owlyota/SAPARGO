import { Link, useLocation } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Money } from '../components/ui';
import { sectionLink } from '../navigation/sectionReturn';

export interface DriverBalance {
    amount: string | number;
    currency: string;
    restricted: boolean;
}

export function useBalance() {
    const { account } = useSession();
    return useQuery({
        queryKey: ['balance', account?.id],
        queryFn: ({ signal }) => request<DriverBalance>('/api/balance', { signal }),
        enabled: !!account?.roles.includes('DRIVER'),
        refetchInterval: 30_000,
    });
}

export function BalanceNotice() {
    const { role } = useSession();
    const { t } = useLanguage();
    const balance = useBalance();
    const location = useLocation();
    if (role !== 'driver' || !balance.data?.restricted) return null;
    return (
        <aside className="sg-container restriction-banner" role="status">
            <strong>
                {t('balance.debtTitle')}: <Money value={balance.data.amount} />
            </strong>
            <p>{t('balance.debtText')}</p>
            <Link className="sg-inline-action" to={sectionLink('/balance.html', location)}>
                {t('balance.title')}
            </Link>
        </aside>
    );
}
