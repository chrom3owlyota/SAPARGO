import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';

export function NotificationCount() {
    const { account, role } = useSession();
    const count = useQuery({
        queryKey: ['notification-count', account?.id, role],
        enabled: !!account,
        queryFn: ({ signal }) =>
            request<{ count: number }>(
                query('/api/notifications/unread-count', { role: role.toUpperCase() }),
                { signal },
            ),
        refetchInterval: account ? 60000 : false,
    });
    return count.data && count.data.count > 0 ? (
        <span className="notification-count">{count.data.count > 99 ? '99+' : count.data.count}</span>
    ) : null;
}
