import { collectPublication, draftFromPublication, newDraft } from '../src/publications/draft';
import { addDays } from '../src/components/DateInput';
import { today } from '../src/components/ui';
import type { Account, Trip, Ride, Parcel } from '../src/types';
import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { BrowserRouter, Link, useLocation, useNavigate } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Shell } from '../src/components/Shell';
import SearchPage from '../src/pages/SearchPage';
import { SearchReturnProvider, searchBackPath } from '../src/navigation/searchReturn';

let currentPath = '';
let currentKey = '';
function TestApp() {
    const location = useLocation();
    const navigate = useNavigate();
    currentPath = location.pathname + location.search + location.hash;
    currentKey = location.key;
    const params = new URLSearchParams(location.search);
    const search = params.get('view') === 'search';
    return (
        <SearchReturnProvider>
            <Shell>
                <button id="browser-back" onClick={() => navigate(-1)}>
                    Back
                </button>
                <button id="browser-forward" onClick={() => navigate(1)}>
                    Forward
                </button>
                {search ? (
                    <>
                        <SearchPage />
                        <Link
                            id="open-detail"
                            to={`/details.html?${new URLSearchParams({ returnTo: currentPath })}`}
                        >
                            Detail
                        </Link>
                    </>
                ) : (
                    <>
                        <p id="source">{currentPath}</p>
                        <Link id="open-search" to="/?view=search&mode=passenger">
                            Search
                        </Link>
                        {params.has('returnTo') && (
                            <Link id="return-from-detail" to={params.get('returnTo')!}>
                                Return
                            </Link>
                        )}
                    </>
                )}
            </Shell>
        </SearchReturnProvider>
    );
}

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected state did not appear at ${currentPath}`);
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => {
        element.click();
    });
}
function backHref() {
    return document.querySelector<HTMLAnchorElement>('.search-back')?.getAttribute('href');
}

export async function run() {
    for (const unsafe of [
        null,
        {},
        'https://example.com',
        '//example.com',
        '/\\example.com',
        '/?view=search',
        '/unknown.html',
        '/profile.html\n',
    ])
        assert.equal(searchBackPath(unsafe), null);
    assert.equal(searchBackPath('/index.html?view=my&page=3#orders'), '/?view=my&page=3#orders');
    const requests: URL[] = [];
    let testRole: 'client' | 'driver' = 'client';
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        requests.push(url);
        let data: unknown = { items: [], page: 0, size: 9, totalElements: 0 };
        if (url.pathname === '/api/account')
            data = {
                id: 'me',
                name: 'Пользователь',
                email: 'test@example.test',
                language: 'ru',
                roles: testRole === 'driver' ? ['CLIENT', 'DRIVER'] : ['CLIENT'],
                vehicle:
                    testRole === 'driver'
                        ? { id: 'car', type: 'CAR', brand: 'Toyota', model: 'Camry', passengerCapacity: 4 }
                        : null,
            };
        else if (url.pathname.includes('unread-count')) data = { count: 0, dialogs: 0 };
        else if (url.pathname === '/api/favorites') data = [];
        return new Response(JSON.stringify(data), { headers: { 'Content-Type': 'application/json' } });
    };
    let root: Root | null = null;
    let client: QueryClient | null = null;
    async function unmount() {
        if (root)
            await act(async () => {
                root!.unmount();
            });
        client?.clear();
        root = null;
    }
    async function mount(path?: string) {
        await unmount();
        localStorage.setItem('sapargo.role.me', testRole);
        if (path) {
            sessionStorage.clear();
            window.history.replaceState(null, '', path);
        }
        client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () => {
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <BrowserRouter>
                                    <TestApp />
                                </BrowserRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            );
        });
        await settle(
            () =>
                !!document.querySelector(
                    path?.includes('view=search') || (!path && currentPath.includes('view=search'))
                        ? '#search-page'
                        : '#source',
                ),
        );
    }
    try {
        for (const source of [
            '/',
            '/?view=my&scope=history&page=3#orders',
            '/profile.html#vehicle',
            '/favorites.html?sort=price',
            '/notifications.html?filter=unread',
            '/messages.html?chat=123',
            '/details.html?type=trip&id=source',
        ]) {
            await mount(source);
            const originalKey = currentKey;
            await click('#open-search');
            assert.equal(backHref(), source);
            await click('.sg-date__shortcuts button');
            await click('#search-submit');
            await settle(() => new URL(currentPath, 'http://localhost').searchParams.has('date'));
            await click('[data-mode="parcel"]');
            await click('[data-mode="freeTransport"]');
            assert.equal(backHref(), source, 'Mode and filter changes retain the entry page');
            await click('.search-back--mobile');
            await settle(() => currentPath === source);
            assert.equal(currentKey, originalKey, 'Back returns to the original history entry');
        }

        await mount('/favorites.html?sort=price');
        await click('#open-search');
        await click('[data-mode="parcel"]');
        await mount();
        assert.equal(backHref(), '/favorites.html?sort=price', 'Reload retains the search origin');
        await click('.search-back--mobile');
        await settle(() => currentPath === '/favorites.html?sort=price');

        await mount('/profile.html#vehicle');
        await click('#open-search');
        await click('#open-detail');
        await click('#return-from-detail');
        assert.equal(backHref(), '/profile.html#vehicle', 'A detail round trip retains the entry page');
        await click('#browser-back');
        await settle(() => currentPath.startsWith('/details.html'));
        await click('#browser-back');
        await settle(() => currentPath.includes('view=search'));
        assert.equal(backHref(), '/profile.html#vehicle');

        await mount('/?view=search&mode=passenger');
        assert.equal(backHref(), '/', 'Direct searches have a safe fallback');
        assert.equal(document.querySelector('.search-filters-toggle')?.getAttribute('aria-expanded'), 'true');
        await click('.search-filters-toggle');
        assert.equal(document.querySelector<HTMLElement>('#extra-filters')?.hidden, true);
        await act(async () => {
            document.documentElement.dataset.layout = 'desktop';
        });
        assert.equal(
            document.querySelector<HTMLElement>('#extra-filters')?.hidden,
            false,
            'Desktop filters reopen after changing the layout',
        );

        await act(async () => {
            document.documentElement.dataset.layout = 'mobile';
        });
        await click('.search-date-more');
        assert.ok(document.querySelector('.sg-calendar'), 'The mobile shortcuts retain a full calendar');
        await click('.sg-calendar__month button:last-child');
        await click('.sg-calendar__month button:last-child');
        const day = document.querySelector<HTMLButtonElement>('.sg-calendar__grid button:not(:disabled)')!;
        const dateLabel = day.getAttribute('aria-label');
        await act(async () => {
            day.click();
        });
        assert.equal(document.querySelector<HTMLInputElement>('#search-date')?.value, dateLabel);
        assert.equal(document.querySelector('.sg-calendar'), null);
        await click('#search-submit');
        assert.ok(new URL(currentPath, 'http://localhost').searchParams.has('date'));

        for (const [role, mode, seats, endpoint] of [
            ['client', 'passenger', true, 'trips'],
            ['client', 'parcel', false, 'trips'],
            ['client', 'freeTransport', true, 'free-transports'],
            ['client', 'animals', false, 'animal-requests'],
            ['driver', 'rides', true, 'ride-requests'],
            ['driver', 'parcelOrders', false, 'parcel-orders'],
            ['driver', 'cargo', false, 'cargo-requests'],
            ['driver', 'animals', false, 'animal-requests'],
        ] as const) {
            testRole = role;
            await mount(`/?view=search&mode=${mode}`);
            await settle(
                () =>
                    document.querySelector(`[data-mode="${mode}"]`)?.getAttribute('aria-checked') === 'true',
            );
            assert.equal(!!document.querySelector('#search-minSeats'), seats, `${role}/${mode}: seat filter`);
            assert.ok(document.querySelector('#search-maxPrice'), `${mode}: price filter`);
            assert.ok(document.querySelector('#search-vehicle'), `${mode}: vehicle filter`);
            assert.equal(document.querySelector('.search-back--desktop'), null, 'No desktop back button');
            assert.ok(
                document.querySelector('.search-back--mobile.sg-round-button'),
                'Mobile back uses the messages button',
            );
            const change = async (selector: string, value: string) => {
                await act(async () => {
                    const element = document.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
                    const select = element instanceof HTMLSelectElement;
                    Object.getOwnPropertyDescriptor(
                        select ? HTMLSelectElement.prototype : HTMLInputElement.prototype,
                        'value',
                    )!.set!.call(element, value);
                    element.dispatchEvent(new Event(select ? 'change' : 'input', { bubbles: true }));
                });
            };
            await change('#search-maxPrice', '500.25');
            const vehicle = mode === 'cargo' || mode === 'animals' ? 'PORTER' : 'CAR';
            await change('#search-vehicle', vehicle);
            if (seats) await change('#search-minSeats', '2');
            const before = requests.length;
            await click('#search-submit');
            await settle(() =>
                requests
                    .slice(before)
                    .some(
                        (url) =>
                            url.pathname === `/api/${endpoint}` &&
                            url.searchParams.get('maxPrice') === '500.25',
                    ),
            );
            const applied = requests
                .slice(before)
                .find(
                    (url) =>
                        url.pathname === `/api/${endpoint}` && url.searchParams.get('maxPrice') === '500.25',
                )!;
            assert.equal(applied.searchParams.get('vehicleType'), vehicle);
            assert.equal(applied.searchParams.get('minSeats'), seats ? '2' : null);
        }

        const account = { id: 'me', vehicle: { type: 'CAR', passengerCapacity: 4 } } as Account;
        const point = {
            label: 'Бишкек',
            localityName: 'Бишкек',
            localityKey: 'kg:bishkek',
            latitude: 42.87,
            longitude: 74.59,
        };
        const form = {
            ...newDraft(),
            from: { text: point.label, place: point },
            to: { text: point.label, place: point },
            date: addDays(today(), 2),
            time: '12:00',
            offeredSeats: '2',
            pricePerPassenger: '700',
            parcelPrice: '300.50',
            allowsParcels: true,
            contactMethod: 'CALL',
            vehicleType: 'MINIVAN',
            category: 'BOX',
            description: 'Посылка',
            weightKg: '1',
            budget: '500',
        };
        const trip = collectPublication('trip', form, account);
        assert.deepEqual(trip.errors, {});
        assert.equal(trip.body.pricePerPassenger, '700');
        assert.equal(trip.body.parcelPrice, '300.50', 'Parcel and passenger prices stay separate');
        assert.equal(
            collectPublication('trip', { ...form, allowsParcels: false }, account).body.parcelPrice,
            null,
        );
        assert.equal(
            collectPublication('trip', { ...form, parcelPrice: '-1' }, account).errors.parcelPrice,
            'invalid_money',
        );
        for (const type of ['ride', 'parcel'] as const) {
            assert.equal(collectPublication(type, form, account).body.vehicleType, 'MINIVAN');
            assert.equal(
                collectPublication(type, { ...form, vehicleType: '' }, account).body.vehicleType,
                null,
            );
            assert.equal(
                collectPublication(type, { ...form, vehicleType: 'PLANE' }, account).errors.vehicleType,
                'invalid',
            );
        }
        assert.equal(
            draftFromPublication(
                'trip',
                {
                    ...trip.body,
                    driver: {},
                    pricePerPassenger: '700',
                    parcelPrice: '300.50',
                } as unknown as Trip,
                false,
            ).parcelPrice,
            '300.50',
        );
        assert.equal(
            draftFromPublication(
                'ride',
                { passenger: {}, passengers: 2, vehicleType: 'MINIVAN' } as unknown as Ride,
                false,
            ).vehicleType,
            'MINIVAN',
        );
        assert.equal(
            draftFromPublication('parcel', { sender: {}, vehicleType: 'CAR' } as unknown as Parcel, false)
                .vehicleType,
            'CAR',
        );

        await settle(() => requests.some((url) => url.pathname === '/api/trips'));
        console.log(
            'Verified seven entry pages, exact history return after edits, refresh, detail round trips, browser navigation, safe direct links, all client/driver filter combinations, publication field round trips and the full mobile calendar.',
        );
    } finally {
        await unmount();
    }
}
