import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, parsePath, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { NavigationEffects } from '../src/navigation/NavigationEffects';
import MessagesPage from '../src/pages/MessagesPage';
import DetailsPage from '../src/pages/DetailsPage';
import PublicProfilePage from '../src/pages/PublicProfilePage';
import { chatListUrl, chatReturnPath, chatUrl, messagesUrl } from '../src/chat/chat';
import { publicProfileBackLink, publicProfileLink } from '../src/navigation/profileReturn';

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
    return (
        <output id="test-location" data-state={JSON.stringify(location.state)}>
            {location.pathname + location.search + location.hash}
        </output>
    );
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
    for (const source of [
        conversation,
        '/messages.html?q=Эрлан',
        '/details.html?type=trip&id=' + orderId,
        '/?view=my&page=3#orders',
        '/profile.html#vehicle',
    ]) {
        const link = new URL(publicProfileLink('driver', source), 'http://localhost');
        const sourceUrl = new URL(source, 'http://localhost');
        assert.equal(
            publicProfileBackLink(link.searchParams, null, false).to,
            sourceUrl.pathname + sourceUrl.search + sourceUrl.hash,
        );
    }
    assert.equal(
        publicProfileBackLink(new URLSearchParams(), { returnTo: conversation }, false).to,
        conversation,
    );
    for (const invalid of [
        'https://example.com',
        '//example.com',
        '/login.html',
        '/messages.html?type=BAD&id=' + orderId,
        '/messages.html?type=PASSENGER&id=wrong',
    ]) {
        assert.equal(
            publicProfileBackLink(new URLSearchParams({ returnTo: invalid }), null, false).to,
            '/?view=search',
        );
    }
    assert.deepEqual(publicProfileBackLink(new URLSearchParams(), null, true), {
        to: '/profile.html',
        label: 'nav.profile',
    });
    assert.equal(
        publicProfileBackLink(
            new URLSearchParams({ id: 'driver', returnTo: '/user.html?id=driver' }),
            null,
            false,
        ).to,
        '/?view=search',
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
        else if (url.pathname === '/api/users/driver')
            data = {
                id: 'driver',
                name: 'Эрлан',
                registeredAt: '2026-01-01T00:00:00Z',
                vehicle: null,
                completedTransports: 3,
                rating: 4.5,
                reviewsCount: 1,
            };
        else if (url.pathname === '/api/users/driver/reviews')
            data = { page: 0, size: 10, totalElements: 0, items: [], rating: { average: 4.5, count: 1 } };
        else if (url.pathname === '/api/users/missing')
            return Response.json({ code: 'not_found' }, { status: 404 });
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
    async function render(url: string, state: unknown = null) {
        await act(async () =>
            root.render(
                <QueryClientProvider client={client}>
                    <MemoryRouter key={url} initialEntries={[{ ...parsePath(url), state }]}>
                        <LanguageProvider>
                            <SessionProvider>
                                <LayoutProvider>
                                    <NavigationEffects />
                                    <Location />
                                    <Routes>
                                        <Route path="/messages.html" element={<MessagesPage />} />
                                        <Route path="/details.html" element={<DetailsPage />} />
                                        <Route path="/user.html" element={<PublicProfilePage />} />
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
    const priorLayout = localStorage.getItem('sapargo.layout');
    localStorage.setItem('sapargo.layout', 'mobile');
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
        const scrollY = Object.getOwnPropertyDescriptor(window, 'scrollY')!;
        const scrollTo = window.scrollTo;
        let currentScroll = 1280;
        Object.defineProperty(window, 'scrollY', { configurable: true, get: () => currentScroll });
        window.scrollTo = (options) => {
            if (typeof options === 'object' && typeof options.top === 'number') currentScroll = options.top;
        };
        let rowTop = 1390;
        const bounds = HTMLElement.prototype.getBoundingClientRect;
        HTMLElement.prototype.getBoundingClientRect = function () {
            return this.classList.contains('chat-dialog')
                ? ({ top: rowTop - currentScroll } as DOMRect)
                : bounds.call(this);
        };
        try {
            for (const reload of [false, true]) {
                await act(async () => document.querySelector<HTMLAnchorElement>('.chat-dialog')!.click());
                await settle(() => !!document.querySelector('.chat-head .chat-back'));
                if (reload) {
                    const entry = document.querySelector<HTMLElement>('#test-location')!;
                    await render(entry.textContent!, JSON.parse(entry.dataset.state!));
                    await settle(() => !!document.querySelector('.chat-head .chat-back'));
                    rowTop += 100; // A new conversation moved this row down the list.
                }
                currentScroll = 0;
                await act(async () =>
                    document.querySelector<HTMLAnchorElement>('.chat-head .chat-back')!.click(),
                );
                await settle(() => rowTop - currentScroll === 110);
            }
        } finally {
            HTMLElement.prototype.getBoundingClientRect = bounds;
            Object.defineProperty(window, 'scrollY', scrollY);
            window.scrollTo = scrollTo;
        }
        await act(async () => document.querySelector<HTMLAnchorElement>('.chat-dialog')!.click());
        await settle(() => document.documentElement.dataset.chat === 'open');
        const back = document.querySelector<HTMLAnchorElement>('.chat-head .chat-back')!;
        const backParams = new URL(back.href).searchParams;
        assert.equal(backParams.get('filter'), 'parcels');
        assert.equal(backParams.get('q'), 'НАРЫН');
        assert.equal(backParams.get('returnTo'), origin);
        const selectedPath = document.querySelector('#test-location')!.textContent;
        assert.equal(document.querySelector('.chat-head__order-link'), null);
        assert.equal(document.querySelector('.chat-order > a'), null);
        const orderLinks = document.querySelectorAll<HTMLAnchorElement>(
            '.chat-conversation a[href^="/details.html"]',
        );
        assert.equal(orderLinks.length, 1, 'There must be exactly one order action, inside the menu');
        assert.ok(orderLinks[0].closest('.chat-menu__items'));
        for (const link of document.querySelectorAll<HTMLAnchorElement>('.chat-menu__items a:last-child')) {
            assert.equal(
                new URL(link.href).searchParams.get('returnTo'),
                selectedPath,
                'Every order link must remember the selected chat',
            );
        }
        for (const selector of ['.chat-head__name', '.chat-menu__items a:first-child']) {
            const profileLink = document.querySelector<HTMLAnchorElement>(selector)!;
            const profilePath = profileLink.getAttribute('href')!;
            assert.equal(new URL(profileLink.href).searchParams.get('returnTo'), selectedPath);
            await act(async () => profileLink.click());
            await settle(() => !!document.querySelector('.public-profile__card'));
            assert.equal(document.documentElement.dataset.chat, undefined);
            assert.equal(document.querySelector('.public-profile__back')!.getAttribute('href'), selectedPath);
            await render(profilePath);
            await settle(() => !!document.querySelector('.public-profile__card'));
            assert.equal(
                document.querySelector('.public-profile__back')!.getAttribute('href'),
                selectedPath,
                'Refreshing a profile must retain the chat origin',
            );
            await act(async () =>
                document.querySelector<HTMLAnchorElement>('.public-profile__back')!.click(),
            );
            await settle(
                () =>
                    document.querySelector('#test-location')!.textContent === selectedPath &&
                    !!document.querySelector('.chat-head__name'),
            );
        }
        await render('/user.html?' + new URLSearchParams({ id: 'missing', returnTo: selectedPath! }));
        await settle(() => !!document.querySelector('.public-profile .sg-state--empty'));
        assert.equal(document.querySelector('.public-profile__back')!.getAttribute('href'), selectedPath);
        await act(async () => document.querySelector<HTMLAnchorElement>('.public-profile__back')!.click());
        await settle(() => !!document.querySelector('.chat-menu'));
        await act(async () => {
            document.querySelector<HTMLDetailsElement>('.chat-menu')!.open = true;
            document.querySelector<HTMLAnchorElement>('.chat-menu__items a[href^="/details.html"]')!.click();
        });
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
        if (priorLayout === null) localStorage.removeItem('sapargo.layout');
        else localStorage.setItem('sapargo.layout', priorLayout);
    }
}
