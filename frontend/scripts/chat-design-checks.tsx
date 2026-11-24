import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import MessagesPage from '../src/pages/MessagesPage';
import DetailsPage from '../src/pages/DetailsPage';
import { chatListUrl, chatReturnPath, chatUrl, messagesUrl } from '../src/chat/chat';

const orderId = '9a53207c-100e-5684-9643-d84ca34114fb';
const parcelId = '9a53207c-100e-5684-9643-d84ca34114fc';
const origin = '/?view=search&mode=trips&from=%D0%91%D0%B8%D1%88%D0%BA%D0%B5%D0%BA&page=2#results';
async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), 'The expected redesigned chat state did not appear');
}
function Location() {
    const location = useLocation();
    return <output id="test-location">{location.pathname + location.search + location.hash}</output>;
}
export async function run() {
    const entry = messagesUrl(origin);
    assert.equal(new URL(entry, 'https://sapargo.invalid').searchParams.get('returnTo'), origin);
    assert.equal(chatReturnPath('https://example.com'), null);
    assert.equal(chatReturnPath('//example.com'), null);
    assert.equal(chatReturnPath('/messages.html'), null);
    assert.equal(chatReturnPath('/login.html'), null);
    const conversation = chatUrl('PASSENGER', orderId, entry + '&q=Эрлан&filter=trips');
    assert.equal(new URL(conversation, 'https://sapargo.invalid').searchParams.get('q'), 'Эрлан');
    assert.ok(
        !new URL(
            chatListUrl(new URLSearchParams(conversation.split('?')[1])),
            'https://sapargo.invalid',
        ).searchParams.has('type'),
    );

    let completed = false;
    let unavailable = false;
    let sends = 0;
    const requestedPages: number[] = [];
    const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
    client.setQueryData(['account'], { id: 'client', name: 'Клиент', language: 'ru', roles: ['CLIENT'] });
    const root = createRoot(document.getElementById('root')!);
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (url.pathname === '/api/chats') {
            const page = Number(url.searchParams.get('page'));
            requestedPages.push(page);
            data = {
                page,
                size: 1,
                totalElements: 2,
                items: [
                    {
                        orderType: page ? 'PARCEL_ORDER' : 'PASSENGER',
                        orderId: page ? parcelId : orderId,
                        orderStatus: 'CONFIRMED',
                        canSend: true,
                        myRole: 'CUSTOMER',
                        interlocutor: { id: 'driver', name: page ? 'Темир' : 'Эрлан' },
                        from: page ? 'Нарын' : 'Бишкек',
                        to: 'Токмок',
                        lastMessage: null,
                        unreadCount: 2,
                        lastActivityAt: '2026-11-14T08:00:00Z',
                        departureAt: null,
                        date: null,
                    },
                ],
            };
        } else if (url.pathname === '/api/photos') data = [];
        else if (url.pathname.startsWith('/api/trips/'))
            return Response.json({ code: 'not_found' }, { status: 404 });
        else if (url.pathname === '/api/chats/auto-reply') data = { enabled: false, text: '' };
        else if (/\/review$/.test(url.pathname)) data = { canReview: false, myReview: { rating: 4 } };
        else if (/\/messages$/.test(url.pathname)) {
            if (options?.method === 'POST') sends++;
            data = { items: [], hasMore: false };
        } else if (/^\/api\/chats\/[A-Z_]+\//.test(url.pathname)) {
            if (unavailable) throw new TypeError('Connection lost');
            data = {
                orderType: 'PASSENGER',
                orderId,
                orderStatus: completed ? 'COMPLETED' : 'CONFIRMED',
                canSend: !completed,
                myRole: 'CUSTOMER',
                interlocutor: { id: 'driver', name: 'Эрлан' },
                conditions: {
                    from: { localityName: 'Бишкек' },
                    to: { localityName: 'Токмок' },
                    departureAt: '2026-11-24T02:00:00Z',
                },
                link: '/details.html?type=trip&id=' + orderId,
            };
        } else throw new Error(`Unexpected request: ${url}`);
        return Response.json(data);
    };
    async function render(url: string) {
        await act(async () =>
            root.render(
                <QueryClientProvider client={client}>
                    <MemoryRouter key={url} initialEntries={[url]}>
                        <LanguageProvider>
                            <SessionProvider>
                                <LayoutProvider>
                                    <Location />
                                    <Routes>
                                        <Route path="/messages.html" element={<MessagesPage />} />
                                        <Route path="/details.html" element={<DetailsPage />} />
                                        <Route path="*" element={<p>Origin</p>} />
                                    </Routes>
                                </LayoutProvider>
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
    }
    try {
        await render(entry);
        await settle(() => document.querySelectorAll('.chat-dialog').length === 1);
        assert.equal(document.querySelector('.chat-page__back')!.getAttribute('href'), origin);
        assert.equal(document.documentElement.dataset.chat, undefined);
        await act(async () => document.querySelectorAll<HTMLButtonElement>('.chat-filter')[2].click());
        await settle(
            () =>
                requestedPages.includes(1) &&
                document.querySelector('.chat-dialog__name')?.textContent === 'Темир',
        );
        assert.equal(
            document.querySelectorAll('.chat-dialog').length,
            1,
            'Filtering must include dialogs after the first page',
        );
        await act(async () => {
            const input = document.querySelector<HTMLInputElement>('#chat-search')!;
            Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, 'НАРЫН');
            input.dispatchEvent(new Event('input', { bubbles: true }));
        });
        assert.equal(document.querySelectorAll('.chat-dialog').length, 1, 'Route search must ignore case');
        await act(async () => document.querySelector<HTMLAnchorElement>('.chat-dialog')!.click());
        await settle(() => document.documentElement.dataset.chat === 'open');
        const back = document.querySelector<HTMLAnchorElement>('.chat-head .chat-back')!;
        const backParams = new URL(back.href).searchParams;
        assert.equal(backParams.get('filter'), 'parcels');
        assert.equal(backParams.get('q'), 'НАРЫН');
        assert.equal(backParams.get('returnTo'), origin);
        const selectedPath = document.querySelector('#test-location')!.textContent;
        for (const link of document.querySelectorAll<HTMLAnchorElement>(
            'a.chat-head__order-link, .chat-order > a, .chat-menu__items a:last-child',
        )) {
            assert.equal(
                new URL(link.href).searchParams.get('returnTo'),
                selectedPath,
                'Every order link must remember the selected chat',
            );
        }
        await act(async () => document.querySelector<HTMLAnchorElement>('.chat-order > a')!.click());
        await settle(() => !!document.querySelector('.details > a.sg-inline-action'));
        assert.equal(
            document.documentElement.dataset.chat,
            undefined,
            'Opening an order restores the site navigation',
        );
        assert.equal(
            document.querySelector('.details > a.sg-inline-action')!.getAttribute('href'),
            selectedPath,
        );
        await act(async () =>
            document.querySelector<HTMLAnchorElement>('.details > a.sg-inline-action')!.click(),
        );
        await settle(
            () =>
                document.querySelector('#test-location')!.textContent === selectedPath &&
                !!document.querySelector('.chat-head .chat-back'),
        );
        await act(async () => document.querySelector<HTMLAnchorElement>('.chat-head .chat-back')!.click());
        await settle(() => !document.documentElement.dataset.chat);
        assert.equal(document.querySelector<HTMLInputElement>('#chat-search')!.value, 'НАРЫН');
        await act(async () => document.querySelector<HTMLAnchorElement>('.chat-page__back')!.click());
        await settle(() => document.querySelector('#test-location')!.textContent === origin);

        completed = true;
        await render(chatUrl('PASSENGER', orderId, entry));
        await settle(() => document.querySelectorAll('.chat-completion__stars .is-filled').length === 4);
        assert.equal(document.querySelector<HTMLTextAreaElement>('#chat-input')!.disabled, true);
        assert.equal(document.querySelector<HTMLButtonElement>('.chat-composer__send')!.disabled, true);
        assert.equal(document.querySelector('.chat-quick-replies'), null);
        await act(async () =>
            document
                .querySelector('form.chat-composer')!
                .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })),
        );
        assert.equal(sends, 0, 'Completed dialogs must never submit a message');
        assert.equal(
            document.querySelectorAll('.chat-completion__stars span').length,
            5,
            'Render the saved score instead of an invented five-star rating',
        );

        unavailable = true;
        await render(chatUrl('RIDE', parcelId, entry));
        await settle(() => !!document.querySelector('.chat-conversation--state .chat-back'));
        assert.equal(
            document.documentElement.dataset.chat,
            'open',
            'The mobile dialog frame also applies to errors',
        );
        await act(async () =>
            document.querySelector<HTMLAnchorElement>('.chat-conversation--state .chat-back')!.click(),
        );
        await settle(() => !document.documentElement.dataset.chat);
    } finally {
        await act(async () => root.unmount());
        client.clear();
    }
}
