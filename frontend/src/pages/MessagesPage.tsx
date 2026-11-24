import { Link, useSearchParams } from 'react-router';
import { useLanguage } from '../i18n';
import { Icon, State } from '../components/ui';
import { AutoReply } from '../chat/AutoReply';
import { Conversation } from '../chat/Conversation';
import { DialogList } from '../chat/DialogList';
import { chatReturnPath, chatTypes } from '../chat/chat';
import type { ChatOrderType } from '../chat/types';

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export default function MessagesPage() {
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const type = params.get('type') || '';
    const id = params.get('id') || '';
    const selected = chatTypes.includes(type as ChatOrderType) && uuid.test(id);
    return (
        <div className="sg-page chat-screen">
            <div className={`sg-container chat-page${selected ? ' has-selection' : ''}`}>
                <div className="chat-page__head">
                    <div className="chat-page__title">
                        <Link
                            className="chat-page__back chat-round-button"
                            to={chatReturnPath(params.get('returnTo')) || '/'}
                            aria-label={t('common.back')}
                        >
                            <Icon name="arrow-left" size={20} />
                        </Link>
                        <h1>{t('chat.title')}</h1>
                    </div>
                    <AutoReply />
                </div>
                <div className="chat-layout">
                    <aside className="chat-layout__list">
                        <DialogList selected={selected ? `${type}:${id}` : ''} />
                    </aside>
                    <section className="chat-layout__main">
                        {selected ? (
                            <Conversation key={`${type}:${id}`} type={type} id={id} />
                        ) : (
                            <div className="chat-placeholder">
                                <State state="empty" title={type || id ? 'chat.notFound' : 'chat.select'} />
                            </div>
                        )}
                    </section>
                </div>
            </div>
        </div>
    );
}
