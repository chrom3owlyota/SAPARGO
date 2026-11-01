import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';

export function NotificationCount() {
    const { account } = useSession();
    const count = useQuery({
        queryKey: ['notification-count', account?.id],
        enabled: !!account,
        queryFn: ({ signal }) => request<{ count: number }>('/api/notifications/unread-count', { signal }),
        refetchInterval: account ? 60000 : false,
    });
    return count.data && count.data.count > 0 ? (
        <span className="notification-count">{count.data.count > 99 ? '99+' : count.data.count}</span>
    ) : null;
}
