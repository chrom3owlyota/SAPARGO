import { Link, useLocation } from 'react-router';
import { useLanguage } from '../i18n';
import { Icon } from '../components/ui';
import { chatUrl } from './chat';
import type { ChatOrderType } from './types';

export function ChatLink({ type, id }: { type: ChatOrderType; id: string }) {
    const { t } = useLanguage();
    const location = useLocation();
    return (
        <Link
            className="sg-btn sg-btn--outline sg-btn--sm chat-link"
            to={chatUrl(type, id, location.pathname + location.search + location.hash)}
        >
            <Icon name="message" size={18} />
            {t('chat.open')}
        </Link>
    );
}
