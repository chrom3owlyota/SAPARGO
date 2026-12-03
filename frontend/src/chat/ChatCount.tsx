import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';

export function useChatUnread() {
    const { account } = useSession();
    return useQuery({
        queryKey: ['chat-unread', account?.id],
        enabled: !!account,
        queryFn: ({ signal }) =>
            request<{ count: number; dialogs: number }>('/api/chats/unread-count', { signal }),
        refetchInterval: account ? 30000 : false,
    });
}
export function ChatCount() {
    const { t } = useLanguage();
    const unread = useChatUnread();
    const dialogs = unread.data?.dialogs || 0;
    return dialogs > 0 ? (
        <span className="notification-count" aria-label={t('chat.unreadDialogs', { count: dialogs })}>
            {dialogs > 99 ? '99+' : dialogs}
        </span>
    ) : null;
}
