import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Conversation } from '../src/chat/Conversation';
import type { ChatMessage } from '../src/chat/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

const id = '9a53207c-100e-5684-9643-d84ca34114fb';
const path = `/api/chats/PASSENGER/${id}`;
const createdAt = '2026-11-28T09:05:00+06:00';
function message(messageId: number, text: string, mine: boolean): ChatMessage {
    return {
        id: messageId,
        text,
        mine,
        clientMessageId: mine ? `client-${messageId}` : null,
        createdAt,
        automatic: false,
        senderId: mine ? 'client' : 'driver',
        senderRole: mine ? 'CUSTOMER' : 'DRIVER',
    };
}
async function settle(condition: () => boolean, rounds = 100) {
    for (let n = 0; n < rounds && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 100));
        });
    assert.ok(condition(), `The expected UI state did not appear: ${document.body.textContent}`);
}

export async function run() {
    assert.ok(ru.chat.read && ru.chat.sent && kg.chat.read && kg.chat.sent);
    await scenario(false);
    await scenario(true);
}

async function scenario(closed: boolean) {
    const messages = [
        message(9, 'Здравствуйте', false),
        message(10, 'Добрый день', true),
        message(11, 'Во сколько?', true),
    ];
    let peerRead = 0;
    const readBodies: number[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        const method = options?.method || 'GET';
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/photos') data = [];
        else if (url.pathname === path)
            data = {
                orderType: 'PASSENGER',
                orderStatus: closed ? 'COMPLETED' : 'CONFIRMED',
                canSend: !closed,
                myRole: 'CUSTOMER',
                interlocutor: { id: 'driver', name: 'Водитель' },
                conditions: null,
                link: null,
                lastMessageId: 11,
                lastReadMessageId: 0,
                unreadCount: 1,
                interlocutorLastReadMessageId: peerRead,
            };
        else if (url.pathname === `${path}/read`) {
            readBodies.push(JSON.parse(String(options?.body)).lastMessageId);
            data = {};
        } else if (url.pathname === `${path}/messages` && method === 'GET') {
            const cursor = Number(url.searchParams.get('after') || 0);
            data = {
                items: messages.filter((item) => item.id > cursor),
                hasMore: false,
                interlocutorLastReadMessageId: peerRead,
            };
        } else throw new Error(`Unexpected request: ${method} ${url}`);
        return Response.json(data);
    };
    const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
    client.setQueryData(['account'], { id: 'client', name: 'Клиент', language: 'ru', roles: ['CLIENT'] });
    const root = createRoot(document.getElementById('root')!);
    const bubbles = () => [...document.querySelectorAll('.chat-message:not(.chat-message--pending)')];
    const status = (index: number) => bubbles()[index].querySelector('.chat-bubble__status');
    try {
        await act(async () =>
            root.render(
                <QueryClientProvider client={client}>
                    <MemoryRouter>
                        <LanguageProvider>
                            <SessionProvider>
                                <LayoutProvider>
                                    <Conversation type="PASSENGER" id={id} />
                                </LayoutProvider>
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
        await settle(() => bubbles().length === 3);

        for (const bubble of bubbles()) {
            const time = bubble.querySelector('time')!;
            assert.equal(time.getAttribute('dateTime'), createdAt);
            assert.match(time.textContent!, /\d{1,2}:\d{2}/, 'Every message shows its time');
        }
        assert.equal(status(0), null, 'Incoming messages have no read mark');
        for (const index of [1, 2]) {
            assert.ok(status(index), 'Outgoing message has a status');
            assert.ok(!status(index)!.classList.contains('is-read'));
            assert.ok(!bubbles()[index].textContent!.includes(ru.chat.read), 'Not read yet');
        }
        await settle(() => readBodies.length > 0);
        assert.deepEqual([...new Set(readBodies)], [9], 'Opening the chat marks only incoming messages');

        peerRead = 10;
        await settle(() => !!status(1)?.classList.contains('is-read'), 80);
        assert.ok(bubbles()[1].textContent!.includes(ru.chat.read));
        assert.ok(!status(2)!.classList.contains('is-read'), 'Later message is still unread');

        peerRead = 11;
        await settle(() => !!status(2)?.classList.contains('is-read'), 80);
        assert.ok(bubbles()[2].textContent!.includes(ru.chat.read), 'Status updates without reload');
        if (closed) {
            assert.ok(document.querySelector('textarea')?.disabled, 'Closed chat still does not allow sending');
        }
    } finally {
        await act(async () => root.unmount());
        client.clear();
    }
}