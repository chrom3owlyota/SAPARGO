import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider, translate } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Shell } from '../src/components/Shell';
import { notificationsBackPath, notificationsLink } from '../src/navigation/notificationsReturn';
import NotificationsPage, { notificationLink } from '../src/pages/NotificationsPage';

let path = '';
function Location() {
    const location = useLocation();
    path = location.pathname + location.search + location.hash;
    return null;
}
async function settle(condition: () => boolean) {
    for (let n = 0; n < 150 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected notification state at ${path}`);
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => {
        element.click();
    });
}

export async function run() {
    for (const link of [
        'https://evil.example/details.html',
        '//evil.example/details.html',
        'javascript:alert(1)',
        '/admin.html',
    ])
        assert.equal(notificationLink(link, 'http://localhost'), null);
    assert.equal(notificationLink('/details.html?id=trip-1', 'http://localhost'), '/details.html?id=trip-1');
    for (const returnTo of [
        '//evil.example',
        'https://evil.example',
        '/notifications.html?category=REQUESTS',
    ])
        assert.equal(notificationsBackPath(new URLSearchParams({ returnTo }), null), '/');
    const reset = notificationsLink({
        pathname: '/reset-password.html',
        search: '',
        hash: '#token=example',
        state: null,
    });
    assert.equal(reset.to, '/notifications.html');
    assert.equal(
        notificationsBackPath(new URLSearchParams(), reset.state),
        '/reset-password.html#token=example',
    );
    for (const language of ['ru', 'ky'] as const)
        for (const key of [
            'readAll',
            'unread',
            'requiresAction',
            'categories.REQUESTS',
            'emptyCategory',
            'requestKinds.PARCEL',
        ])
            assert.notEqual(translate(language, `notifications.${key}`), `notifications.${key}`);

    const types: Record<string, string[]> = {
        REQUESTS: ['REQUEST_RECEIVED', 'REQUEST_ACCEPTED'],
        OFFERS: ['OFFER_NOT_SELECTED', 'OFFER_ACCEPTED'],
        TRANSPORT: ['ORDER_CANCELLED', 'ORDER_COMPLETED'],
    };
    const initial = [
        {
            id: 'expired',
            type: 'OFFER_NOT_SELECTED',
            read: false,
            createdAt: '2026-11-15T08:00:00+06:00',
            reason: 'expired',
        },
        { id: 'accepted', type: 'OFFER_ACCEPTED', read: false, createdAt: '2026-11-14T06:42:00+06:00' },
        {
            id: 'request-1',
            type: 'REQUEST_RECEIVED',
            read: false,
            createdAt: '2026-11-14T06:22:00+06:00',
            requestKind: 'PASSENGER',
            publicId: 'SGO00000001',
        },
        { id: 'cancelled', type: 'ORDER_CANCELLED', read: true, createdAt: '2026-11-14T06:20:00+06:00' },
        ...Array.from({ length: 22 }, (_, n) => ({
            id: `older-${n}`,
            type: 'ORDER_COMPLETED',
            read: false,
            createdAt: '2026-11-13T12:00:00+06:00',
        })),
        {
            id: 'request-2',
            type: 'REQUEST_RECEIVED',
            read: true,
            createdAt: '2026-11-12T08:00:00+06:00',
            requestKind: 'PARCEL',
        },
    ].map((item) => ({ ...item, from: 'Ош', to: 'Бишкек', link: '/details.html?type=trip&id=trip-1' }));
    let items = initial.map((item) => ({ ...item }));
    const driverItems = [{ ...initial[0], id: 'driver-only', read: false }];
    const actionable = new Set(['request-1', 'request-2']);
    let failAll = false;
    let failPage = false;
    let guest = false;
    let language: 'ru' | 'ky' = 'ru';
    let bulkCalls = 0;
    const calls: string[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        const current = url.searchParams.get('role') === 'DRIVER' ? driverItems : items;
        if (url.pathname.startsWith('/api/notifications'))
            assert.ok(['CLIENT', 'DRIVER'].includes(url.searchParams.get('role') || ''));
        const category = url.searchParams.get('category') || 'ALL';
        const filtered =
            category === 'ALL' ? current : current.filter((item) => types[category]?.includes(item.type));
        calls.push(url.pathname + url.search);
        if (url.pathname === '/api/account')
            return guest
                ? Response.json({ code: 'authentication_required' }, { status: 401 })
                : Response.json({
                      id: 'me',
                      name: 'Тест',
                      roles: ['CLIENT', 'DRIVER'],
                      language,
                      vehicle: { id: 'vehicle' },
                  });
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/photos') return Response.json([]);
        if (url.pathname === '/api/notifications/unread-count')
            return Response.json({ count: current.filter((item) => !item.read).length });
        if (url.pathname === '/api/notifications/actions')
            return Response.json(filtered.filter((item) => actionable.has(item.id)));
        if (url.pathname === '/api/chats/unread-count') return Response.json({ count: 0, dialogs: 0 });
        if (url.pathname === '/api/notifications/summary')
            return Response.json({
                counts: {
                    ALL: current.length,
                    ...Object.fromEntries(
                        Object.entries(types).map(([key, values]) => [
                            key,
                            current.filter((item) => values.includes(item.type)).length,
                        ]),
                    ),
                },
                unreadCount: current.filter((item) => !item.read).length,
            });
        if (url.pathname === '/api/notifications/read-all' && options?.method === 'POST') {
            bulkCalls++;
            assert.equal(new Headers(options.headers).get('X-CSRF-TOKEN'), 'test');
            if (failAll) return Response.json({ code: 'request_failed' }, { status: 500 });
            current.forEach((item) => {
                item.read = true;
            });
            return new Response(null, { status: 204 });
        }
        if (url.pathname.endsWith('/read') && options?.method === 'POST') {
            const id = url.pathname.split('/')[3];
            const item = current.find((item) => item.id === id);
            assert.ok(item);
            item.read = true;
            return Response.json(item);
        }
        if (url.pathname === '/api/notifications') {
            const page = Number(url.searchParams.get('page') || 0);
            if (page > 0 && failPage) return Response.json({ code: 'request_failed' }, { status: 500 });
            return Response.json({
                items: filtered.slice(page * 20, (page + 1) * 20),
                page,
                size: 20,
                totalElements: filtered.length,
            });
        }
        throw new Error(`Unexpected notification request: ${url.pathname}`);
    };
    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(entry = '/notifications.html', mobile = false) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        localStorage.setItem('sapargo.layout', mobile ? 'mobile' : 'desktop');
        localStorage.removeItem('sapargo.role.me');
        client = new QueryClient({
            defaultOptions: { queries: { retry: false, gcTime: 0, staleTime: Infinity } },
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={[entry]}>
                                    <Location />
                                    <Shell>
                                        <Routes>
                                            <Route
                                                path="/notifications.html"
                                                element={<NotificationsPage />}
                                            />
                                            <Route
                                                path="/details.html"
                                                element={<p id="detail">Карточка</p>}
                                            />
                                            <Route path="/" element={<p id="results">Результаты поиска</p>} />
                                            <Route path="/messages.html" element={<p>Диалог</p>} />
                                            <Route path="/login.html" element={<p>Вход</p>} />
                                        </Routes>
                                    </Shell>
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    try {
        const bell = '.sg-header__bell:not(.sg-header__chat)';
        const back = '.notifications__head .sg-back';
        await mount('/');
        assert.ok(document.querySelector('.sg-footer'));
        await mount('/login.html');
        assert.equal(document.querySelector('.sg-footer'), null);
        await mount('/?view=search');
        assert.equal(document.querySelector('.sg-footer'), null);
        for (const [source, mobile] of [
            ['/?view=search&from=Bishkek&page=2#results', true],
            ['/messages.html?type=PASSENGER&id=34777e36-c7af-4bbe-ac19-3ac91666c5ab', false],
        ] as const) {
            await mount(source, mobile);
            await click(bell);
            await settle(() => document.querySelectorAll('.notification-row').length === (mobile ? 20 : 21));
            assert.equal(document.querySelector(back)?.getAttribute('href'), source);
            await click('.notifications__filter:nth-child(2)');
            const filtered = path;
            assert.ok(filtered.includes('category=REQUESTS'));
            await click(bell);
            assert.equal(path, filtered);
            await mount(filtered, true);
            assert.equal(document.querySelector(back)?.getAttribute('href'), source);
            await click(back);
            assert.equal(path, source);
        }
        await mount('/notifications.html', true);
        assert.equal(document.querySelector(back)?.getAttribute('href'), '/');
        assert.equal(document.querySelector(back)?.getAttribute('aria-label'), 'Назад');
        await mount();
        assert.equal(
            document.querySelector(back)?.getAttribute('href'),
            '/',
            'Desktop also shows the back button',
        );
        await settle(() => document.querySelectorAll('.notification-row').length === 21);
        await settle(() => document.querySelector('.notifications__filter')?.textContent === 'Все · 27');
        assert.ok(document.querySelector('.notifications__toolbar .notifications__read-all'));
        assert.ok(document.querySelector('.notifications__toolbar .notifications__filters'));
        assert.equal(document.querySelector('.notifications__toolbar .notification-row'), null);
        assert.equal(document.querySelectorAll('.notification-group--actions .notification-row').length, 2);
        assert.equal(document.querySelectorAll('[data-notification-id="request-1"]').length, 1);
        assert.ok(document.querySelector('.notification-group--actions [data-notification-id="request-2"]'));
        assert.ok(!document.querySelector('[data-notification-id="request-2"].notification-row--unread'));
        assert.match(
            document.querySelector('[data-notification-id="request-1"]')!.textContent!,
            /Заявка пассажира · Ош → Бишкек · SGO00000001/,
        );
        assert.match(
            document.querySelector('[data-notification-id="request-2"]')!.textContent!,
            /Посылка в поездке/,
        );
        assert.ok(document.body.textContent?.includes('Срок действия объявления истёк.'));
        assert.equal(
            document.querySelector('[data-notification-id="accepted"] .notification-row__time')?.textContent,
            '06:42',
        );
        failPage = true;
        await click('.notifications__load-more');
        await settle(() => !!document.querySelector('.sg-state--error'));
        assert.equal(document.querySelectorAll('.notification-row').length, 21);
        failPage = false;
        await click('.sg-state--error button');
        await settle(() => document.querySelectorAll('.notification-row').length === 27);
        assert.ok(path.includes('pages=2'));
        await click('.notifications__filter:nth-child(2)');
        await settle(() => document.querySelectorAll('.notification-row').length === 2);
        assert.equal(path, '/notifications.html?category=REQUESTS');
        assert.ok(calls.some((value) => value.includes('category=REQUESTS')));
        failAll = true;
        await click('.notifications__read-all');
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.equal(document.querySelectorAll('.notification-row--unread').length, 1);
        failAll = false;
        const priorBulkCalls = bulkCalls;
        await act(async () => {
            const button = document.querySelector<HTMLButtonElement>('.notifications__read-all')!;
            button.click();
            button.click();
        });
        await settle(() => !document.querySelector('.notification-row--unread'));
        assert.equal(bulkCalls, priorBulkCalls + 1, 'Double click must send one bulk request');
        assert.ok(
            items.every((item) => item.read),
            'Read all must include unloaded pages and other categories',
        );
        assert.equal(document.querySelectorAll('.notification-group--actions .notification-row').length, 2);
        assert.ok(driverItems[0].read === false);
        assert.ok(document.querySelector<HTMLButtonElement>('.notifications__read-all')?.disabled);
        if (!document.querySelector('[data-role-choice="driver"]')) await click('.sg-header__menu');
        assert.ok(document.querySelector('[data-role-choice="driver"]'), 'Role switch lives in settings');
        await click('[data-role-choice="driver"]');
        await settle(() => document.querySelector('.notifications__filter')?.textContent === 'Все · 1');
        assert.equal(document.querySelector('.notification-count')?.textContent, '1');
        assert.equal(document.querySelector('.notification-group--actions'), null);
        await click('.notifications__filter:nth-child(3)');
        await settle(() => !!document.querySelector('[data-notification-id="driver-only"]'));
        assert.equal(document.querySelectorAll('.notification-row').length, 1);
        if (!document.querySelector('[data-role-choice="client"]')) await click('.sg-header__menu');
        assert.ok(document.querySelector('[data-role-choice="client"]'), 'Role switch lives in settings');
        await click('[data-role-choice="client"]');
        await settle(() => document.querySelector('.notifications__filter')?.textContent === 'Все · 27');
        assert.equal(path, '/notifications.html?category=OFFERS');

        items = initial.map((item) => ({ ...item }));
        await mount('/notifications.html', true);
        await settle(() => document.querySelectorAll('.notification-row').length === 20);
        assert.equal(document.querySelector('.notification-group--actions'), null);
        assert.equal(
            document.querySelector('.notification-row')?.getAttribute('data-notification-id'),
            'expired',
        );
        assert.equal(
            document.querySelectorAll('.notification-group:nth-child(2) .notification-row').length,
            3,
        );
        await click('[data-notification-id="request-1"]');
        await settle(() => !!document.querySelector('#detail'));
        assert.ok(items.find((item) => item.id === 'request-1')?.read);
        assert.equal(new URL(path, 'http://localhost').searchParams.get('returnTo'), '/notifications.html');

        language = 'ky';
        await mount('/notifications.html?category=REQUESTS', true);
        await settle(
            () => document.querySelector('.notifications__filter.is-active')?.textContent === 'Өтүнмөлөр · 2',
        );
        assert.ok(document.body.textContent?.includes('Ташууга жаңы өтүнмө'));
        items = [];
        await mount('/notifications.html?category=OFFERS');
        await settle(() => !!document.querySelector('.sg-state--empty'));
        assert.equal(document.querySelector('.notifications__toolbar .sg-state--empty'), null);
        assert.ok(document.body.textContent?.includes('Бул категорияда азырынча билдирүүлөр жок'));
        guest = true;
        const beforeGuest = calls.length;
        await mount();
        await settle(() => !!document.querySelector('.notifications a[href^="/login.html"]'));
        assert.ok(!calls.slice(beforeGuest).some((value) => value.startsWith('/api/notifications')));
        assert.equal(document.querySelector('.notifications__filters'), null);
        console.log(
            'Verified return to the source page, category filtering, counts, grouped responsive rows, pagination/retry, read-all across pages, CSRF, double clicks, errors, links, translations and guest access.',
        );
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
