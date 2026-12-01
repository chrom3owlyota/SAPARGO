import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation, useNavigate, useSearchParams } from 'react-router';
import { LanguageProvider, useLanguage } from '../src/i18n';
import { usePageTitle } from '../src/navigation/pageTitle';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import MyPage from '../src/pages/MyPage';
import SearchPage from '../src/pages/SearchPage';
import FavoritesPage from '../src/pages/FavoritesPage';
import NotificationsPage from '../src/pages/NotificationsPage';
import DetailsPage from '../src/pages/DetailsPage';
import { NotFound } from '../src/components/ui';
import {
    listPath,
    listPage,
    publicationBackPath,
    publicationLink,
} from '../src/navigation/publicationReturn';

let path = '';
let navigateTo: ((to: string) => void) | undefined;
let switchLanguage: ((language: 'ru' | 'ky') => void) | undefined;
function Location() {
    const location = useLocation();
    const navigate = useNavigate();
    const { setLanguage } = useLanguage();
    usePageTitle();
    path = location.pathname + location.search + location.hash;
    navigateTo = (to) => void navigate(to);
    switchLanguage = setLanguage;
    return (
        <button id="browser-back" onClick={() => navigate(-1)}>
            Browser back
        </button>
    );
}
function Feed() {
    const [params] = useSearchParams();
    return params.get('view') === 'my' ? <MyPage /> : <SearchPage />;
}
async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear at ${path}`);
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => {
        element.click();
    });
}
const place = (label: string) => ({ label, localityKey: label, localityName: label });
const trip = {
    id: 'trip-1',
    publicId: 'SGO000001',
    driver: { id: 'driver', name: 'Водитель' },
    vehicle: { id: 'car', type: 'CAR', brand: 'Honda', model: 'Fit', color: 'WHITE', passengerCapacity: 4 },
    from: place('Бишкек'),
    to: place('Каракол'),
    departureAt: '2026-12-01T09:00:00Z',
    status: 'COMPLETED',
    offeredSeats: 2,
    availableSeats: 1,
    pricePerPassenger: '500',
    acceptingRequests: false,
};

const catalogVehicles = [
    ['CAR', 'PASSENGER'],
    ['MINIVAN', 'PASSENGER'],
    ['PORTER', 'CARGO'],
    ['GAZELLE', 'CARGO'],
    ['TRUCK', 'CARGO'],
].map(([code, usage]) => ({ code, nameRu: code, nameKy: code, active: true, appliesTo: [usage] }));
export async function run() {
    for (const value of [
        null,
        {},
        'https://example.com',
        '//example.com',
        '/\\example.com',
        '/login.html?next=/details.html',
        '/details.html?id=1',
        '/?view=unknown',
        '/%2fdetails.html',
        '/favorites.html\n',
    ])
        assert.equal(listPath(value), null, String(value));
    assert.equal(
        listPath('/index.html?view=my&scope=history&page=3#list'),
        '/?view=my&scope=history&page=3#list',
    );
    for (const value of ['-1', '1.5', '1e2', 'Infinity', '2147483648']) assert.equal(listPage(value), 0);
    assert.equal(listPage('3'), 3);
    assert.equal(publicationBackPath(new URLSearchParams('from=my'), null), '/?view=my');
    assert.equal(
        publicationBackPath(new URLSearchParams(), { returnTo: '/favorites.html' }),
        '/favorites.html',
    );
    assert.equal(publicationBackPath(new URLSearchParams('returnTo=%2Fdetails.html'), null), '/?view=search');
    const chat =
        '/messages.html?' +
        new URLSearchParams({
            type: 'PASSENGER',
            id: '9a53207c-100e-5684-9643-d84ca34114fb',
            q: 'Эрлан',
            filter: 'trips',
            returnTo: '/profile.html',
        });
    assert.equal(listPath(chat), null, 'A chat origin must not become a general list origin');
    const orderFromChat = publicationLink('/details.html?type=trip&id=trip-1', chat);
    assert.equal(new URL(orderFromChat, 'http://localhost').searchParams.get('returnTo'), chat);
    assert.equal(publicationBackPath(new URLSearchParams({ returnTo: chat }), null), chat);
    assert.equal(publicationBackPath(new URLSearchParams(), { returnTo: chat }), chat);
    for (const invalid of [
        '/messages.html',
        '/messages.html?type=BAD&id=9a53207c-100e-5684-9643-d84ca34114fb',
        '/messages.html?type=PASSENGER&id=bad',
        '//evil.example/messages.html?type=PASSENGER&id=9a53207c-100e-5684-9643-d84ca34114fb',
    ]) {
        assert.equal(publicationBackPath(new URLSearchParams({ returnTo: invalid }), null), '/?view=search');
    }

    const calls: URL[] = [];
    let detailStatus = 403;
    let failMore = false;
    let delayMore = false;
    let releaseMore: (() => void) | undefined;
    const unexpected: string[] = [];
    let favoriteType = 'TRIP';
    let markedRead = false;
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        calls.push(url);
        const page = Number(url.searchParams.get('page') || 0);
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/account')
            data = { id: 'me', name: 'Пользователь', language: 'ru', roles: ['CLIENT'], vehicle: null };
        else if (url.pathname === '/api/my/activity')
            data = {
                page,
                size: 20,
                totalElements: 80,
                items: [
                    {
                        id: 'publication-1',
                        publicId: 'SGO000001',
                        type: 'trip',
                        group: 'history',
                        publication: true,
                        route: { from: place('Бишкек'), to: place('Каракол') },
                        price: '500',
                        priceKind: 'PER_PASSENGER',
                        status: 'COMPLETED',
                        statusType: 'trip',
                        targetType: 'trip',
                        targetId: 'trip-1',
                        action: 'OPEN',
                    },
                ],
            };
        else if (url.pathname === '/api/favorites')
            data =
                favoriteType === 'CARGO_REQUEST'
                    ? ['CARGO', 'ANIMALS', null].map((requestType, index) => ({
                          id: `fav-${index}`,
                          listingType: favoriteType,
                          listingId: `cargo-${index}`,
                          requestType,
                          available: requestType !== null,
                          from: 'Бишкек',
                          to: 'Каракол',
                          price: '500',
                      }))
                    : [
                          {
                              id: 'fav-1',
                              listingType: favoriteType,
                              listingId: 'trip-1',
                              available: true,
                              from: 'Бишкек',
                              to: 'Каракол',
                              price: '500',
                          },
                      ];
        else if (url.pathname === '/api/parcel-requests/trip-1') data = { tripId: 'trip-1' };
        else if (url.pathname.endsWith('/read') && options?.method === 'POST') {
            markedRead = true;
            data = {};
        } else if (url.pathname === '/api/notifications/summary')
            data = {
                counts: { ALL: 3, REQUESTS: 0, OFFERS: 0, TRANSPORT: 3 },
                unreadCount: markedRead ? 0 : 3,
            };
        else if (url.pathname === '/api/notifications/actions') data = [];
        else if (url.pathname === '/api/notifications')
            data = {
                page,
                size: 1,
                totalElements: 3,
                items: [
                    {
                        id: `notice-${page}`,
                        type: 'ORDER_COMPLETED',
                        read: markedRead,
                        createdAt: '2026-11-19T09:00:00Z',
                        link: '/details.html?type=trip&id=trip-1',
                    },
                ],
            };
        else if (url.pathname === '/api/trips') {
            if (page > 0 && delayMore)
                await new Promise<void>((resolve) => {
                    releaseMore = resolve;
                });
            if (page > 0 && failMore) return Response.json({ code: 'request_failed' }, { status: 500 });
            data = { page, size: 1, totalElements: 3, items: [{ ...trip, id: `trip-${page}` }] };
        } else if (/^\/api\/trips\/trip-\d+$/.test(url.pathname)) {
            if (detailStatus !== 200)
                return Response.json(
                    { code: detailStatus === 403 ? 'forbidden' : 'not_found' },
                    { status: detailStatus },
                );
            data = trip;
        } else if (['/api/photos', '/api/promotions/active'].includes(url.pathname)) data = [];
        else if (url.pathname === '/api/catalog')
            data = url.searchParams.get('kind') === 'VEHICLE_TYPE' ? catalogVehicles : [];
        else if (url.pathname === '/api/reviews/ratings')
            data = [{ userId: 'driver', average: null, count: 0 }];
        else if (url.pathname.startsWith('/api/my/'))
            data = { items: [], totalElements: 0, page: 0, size: 50 };
        else {
            unexpected.push(url.pathname);
            throw new Error(`Unexpected navigation test request ${url}`);
        }
        return Response.json(data);
    };

    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(
        entry: string | { pathname: string; search: string; state: unknown },
        history?: string[],
    ) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        client = new QueryClient({
            defaultOptions: { queries: { retry: false, gcTime: 0, staleTime: Infinity } },
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <SessionProvider>
                            <LayoutProvider>
                                <MemoryRouter initialEntries={[...(history || []), entry]}>
                                    <Location />
                                    <Routes>
                                        <Route path="/" element={<Feed />} />
                                        <Route path="/details.html" element={<DetailsPage />} />
                                        <Route path="/favorites.html" element={<FavoritesPage />} />
                                        <Route path="/notifications.html" element={<NotificationsPage />} />
                                        <Route path="*" element={<NotFound />} />
                                    </Routes>
                                </MemoryRouter>
                            </LayoutProvider>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    const back = '.details > a.sg-inline-action';
    async function checkBack(source: string, selector: string) {
        await mount(source);
        await settle(() => !!document.querySelector(selector));
        await click(selector);
        await settle(() => path.startsWith('/details.html'));
        assert.equal(new URL(path, 'http://localhost').searchParams.get('returnTo'), source);
        const detail = path;
        // A fresh router AND query cache simulate refreshing the card or opening a new tab.
        await mount(detail, [source]);
        await settle(() => !!document.querySelector(back));
        assert.equal(document.querySelector(back)!.getAttribute('href'), source);
        await click(back);
        await settle(() => path === source && !!document.querySelector(selector));
        await click('#browser-back');
        assert.equal(path, source, 'Back must not bounce to the detail page');
    }
    try {
        for (const tab of ['publications', 'requests'])
            for (const scope of ['active', 'history']) {
                const source = `/?view=my&tab=${tab}&scope=${scope}&page=2`;
                await checkBack(source, '.order-card a.feed-card__details');
                assert.ok(
                    calls.some(
                        (url) =>
                            url.pathname === '/api/my/activity' &&
                            url.searchParams.get('page') === '2' &&
                            url.searchParams.get('scope') === scope,
                    ),
                );
            }
        await click('.my-list-heading a');
        assert.equal(new URL(path, 'http://localhost').searchParams.has('page'), false);
        await mount('/?view=my&tab=publications&scope=history&page=2');
        await click('.my-section-tabs button');
        assert.equal(new URL(path, 'http://localhost').searchParams.has('page'), false);

        await checkBack('/favorites.html?sort=recent#saved', '.integration-card a.sg-btn');
        favoriteType = 'PARCEL_REQUEST';
        await checkBack('/favorites.html', '.integration-card button.sg-btn');
        favoriteType = 'CARGO_REQUEST';
        await mount('/favorites.html');
        await settle(() => document.querySelectorAll('.integration-card').length === 3);
        const cards = [...document.querySelectorAll('.integration-card')];
        assert.deepEqual(
            cards.map((card) => card.querySelector('strong')!.textContent),
            ['Перевозка груза', 'Перевозка животных', 'Груз или животные'],
        );
        assert.deepEqual(
            cards.slice(0, 2).map((card) => {
                const href = new URL(
                    card.querySelector('a.sg-btn')!.getAttribute('href')!,
                    'http://localhost',
                );
                return `${href.searchParams.get('type')}:${href.searchParams.get('id')}`;
            }),
            ['cargo:cargo-0', 'animals:cargo-1'],
        );
        favoriteType = 'TRIP';
        await checkBack('/notifications.html?pages=3', '.notification-row');
        assert.ok(markedRead, 'Opening a notification must still mark it as read');
        await settle(() => document.querySelectorAll('.notification-row').length === 3);

        const source =
            '/?view=search&mode=passenger&vehicleType=CAR&minSeats=2&maxPrice=700&sort=price&pages=3';
        await checkBack(source, '.feed-card__details');
        await settle(() => document.querySelectorAll('.feed-card__details').length === 3);
        assert.equal(document.querySelector<HTMLSelectElement>('#search-vehicle')!.value, 'CAR');
        assert.equal(document.querySelector<HTMLInputElement>('#search-maxPrice')!.value, '700');

        await mount('/?view=search&mode=passenger');
        await settle(() => !!document.querySelector('.feed-more button'));
        failMore = true;
        await click('.feed-more button');
        await settle(() => !!document.querySelector('.sg-state--error'));
        assert.equal(
            new URL(path, 'http://localhost').searchParams.has('pages'),
            false,
            'A failed load must not advance depth',
        );
        failMore = false;

        await mount('/?view=search&mode=passenger');
        await settle(() => !!document.querySelector('.feed-more button'));
        const vehicleFilter = document.querySelector<HTMLSelectElement>('#search-vehicle')!;
        await act(async () => {
            vehicleFilter.value = 'CAR';
            vehicleFilter.dispatchEvent(new Event('change', { bubbles: true }));
        });
        await click('.feed-more button');
        await settle(() => new URL(path, 'http://localhost').searchParams.get('pages') === '2');
        assert.equal(vehicleFilter.value, 'CAR', 'Loading more must preserve unapplied filter edits');
        delayMore = true;
        await click('.feed-more button');
        await settle(() => !!releaseMore);
        await click('.feed-card__details');
        const pendingDetail = path;
        await act(async () => {
            releaseMore!();
            await new Promise((resolve) => setTimeout(resolve, 20));
        });
        assert.equal(path, pendingDetail, 'Finishing a list request must not overwrite a card URL');
        delayMore = false;

        for (const suffix of [
            '',
            '&returnTo=%2Fdetails.html%3Fid%3Dtrip-1',
            '&returnTo=https%3A%2F%2Fevil.example',
        ]) {
            await mount('/details.html?type=trip&id=trip-1' + suffix);
            assert.equal(document.querySelector(back)!.getAttribute('href'), '/?view=search');
        }
        await mount('/details.html?type=unknown&id=trip-1&returnTo=%2Ffavorites.html');
        assert.equal(document.querySelector(back)!.getAttribute('href'), '/favorites.html');
        assert.deepEqual(unexpected, []);
        detailStatus = 404;
        await mount(orderFromChat);
        await settle(() => !!document.querySelector('.sg-state--empty'));
        assert.equal(document.querySelector(back)!.getAttribute('href'), chat);
        await checkBack('/favorites.html', '.integration-card a.sg-btn');
        await mount('/details.html?type=trip&id=trip-1');
        await settle(() => !!document.querySelector('.sg-state--empty'));
        assert.equal(document.querySelector('.sg-state__title')!.textContent, 'Публикация не найдена');
        assert.equal(document.querySelector('.sg-state a.sg-btn')!.getAttribute('href'), '/?view=search');
        assert.equal(document.querySelector('.sg-state button'), null, 'Not found must not offer a retry');
        await click('.sg-state a.sg-btn');
        assert.equal(path, '/?view=search');
        detailStatus = 503;
        await mount('/details.html?type=trip&id=trip-1');
        await settle(() => !!document.querySelector('.sg-state--error button'));
        detailStatus = 200;
        await click('.sg-state--error button');
        await settle(() => !!document.querySelector('.details-layout'));
        await mount(orderFromChat);
        await settle(() => !!document.querySelector('.details-layout'));
        assert.equal(
            document.querySelector(back)!.getAttribute('href'),
            chat,
            'A refreshed successful order must also return to its chat',
        );
        await mount('/missing-page.html');
        assert.equal(document.querySelector('.sg-state__title')!.textContent, 'Страница не найдена');
        assert.equal(document.querySelector('.sg-state button'), null);
        await mount('/');
        await act(async () => navigateTo!('/missing-page.html'));
        assert.equal(document.querySelector('.sg-state__title')!.textContent, 'Страница не найдена');
        assert.equal(document.querySelector('.sg-state a.sg-btn')!.getAttribute('href'), '/?view=search');
        await mount(publicationLink('/details.html?type=trip&id=trip-1', '/favorites.html'));
        await settle(() => !!document.querySelector('.details-layout'));
        assert.equal(document.querySelector(back)!.getAttribute('href'), '/favorites.html');
        const titles: Record<string, string> = {
            '/': 'Главная',
            '/?view=search': 'Поиск',
            '/?view=my': 'Мои',
            '/create.html?type=trip': 'Разместить объявление',
            '/details.html?type=trip&id=trip-1': 'Объявление',
            '/login.html': 'Вход',
            '/register.html': 'Регистрация',
            '/favorites.html': 'Избранное',
            '/notifications.html': 'Уведомления',
            '/complaints.html': 'Жалобы',
            '/balance.html': 'Баланс',
            '/messages.html': 'Сообщения',
            '/missing-page.html': 'Страница не найдена',
        };
        for (const [url, title] of Object.entries(titles)) {
            await mount(url);
            assert.equal(document.title, `${title} · SaparGo`, url);
        }
        for (const url of ['/user.html?id=user-1', '/admin.html']) {
            document.title = 'Own title';
            await mount(url);
            assert.equal(document.title, 'Own title', `${url} keeps its own title`);
        }
        await mount('/?view=my');
        await act(async () => navigateTo!('/favorites.html'));
        assert.equal(document.title, 'Избранное · SaparGo');
        await click('#browser-back');
        assert.equal(document.title, 'Мои · SaparGo');
        await act(async () => switchLanguage!('ky'));
        assert.equal(document.title, 'Менин · SaparGo');
        await act(async () => navigateTo!('/login.html'));
        assert.equal(document.title, 'Кирүү · SaparGo');
        await act(async () => switchLanguage!('ru'));
        assert.equal(document.title, 'Вход · SaparGo');
        console.log(
            'Verified list origin, all My tabs/scopes/page, fresh reloads, favorites parcel resolution, notifications/read/depth, search filters/depth, direct/unsafe links, 403/404 and successful cards, tab titles, not found and retry states.',
        );
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
