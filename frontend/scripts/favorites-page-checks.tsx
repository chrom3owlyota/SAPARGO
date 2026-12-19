import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import FavoritesPage from '../src/pages/FavoritesPage';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

function favorite(id: string, listingType: string, extra: Record<string, unknown>) {
    return {
        id,
        listingType,
        listingId: `listing-${id}`,
        requestType: null,
        available: true,
        title: '',
        status: 'OPEN',
        from: 'Бишкек',
        to: 'Кант',
        price: '600',
        priceUnit: null,
        state: 'ACTIVE',
        departureAt: '2099-11-27T09:00:00+06:00',
        date: null,
        weightKg: null,
        passengers: null,
        offeredSeats: null,
        ...extra,
    };
}

let path = '';
function Probe() {
    const location = useLocation();
    path = location.pathname + location.search;
    return null;
}

export async function run() {
    for (const dictionary of [ru, kg]) {
        const keys = dictionary.favorites;
        assert.ok(keys.count && keys.filtersLabel && keys.emptyCategory && keys.departure);
        assert.ok(keys.weight && keys.seats);
        for (const name of ['all', 'cargo', 'passengers', 'trips', 'parcels', 'animals', 'transport'])
            assert.ok(keys.filters[name as keyof typeof keys.filters], name);
    }

    let items = [
        favorite('cargo', 'CARGO_REQUEST', {
            requestType: 'CARGO',
            from: 'Беловодское',
            to: 'Сокулук',
            price: '2500',
            weightKg: 1000,
        }),
        favorite('ride', 'RIDE_REQUEST', { from: 'Сокулук', to: 'Ивановка', price: '400', passengers: 1 }),
        favorite('old', 'RIDE_REQUEST', {
            state: 'EXPIRED',
            price: '600',
            passengers: 2,
            departureAt: '2026-11-24T10:00:00+06:00',
        }),
    ];
    let failDelete = false;
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        const method = options?.method || 'GET';
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account')
            return Response.json({ id: 'me', name: 'Я', language: 'ru', roles: ['CLIENT'], vehicle: null });
        if (url.pathname === '/api/favorites' && method === 'GET') return Response.json(items);
        if (url.pathname.startsWith('/api/favorites/') && method === 'DELETE') {
            if (failDelete) return Response.json({ code: 'service_unavailable' }, { status: 503 });
            items = items.filter((item) => `/api/favorites/${item.id}` !== url.pathname);
            return new Response(null, { status: 204 });
        }
        return Response.json([]);
    };
    const scrolls: number[] = [];
    window.scrollTo = ((options: ScrollToOptions) => {
        scrolls.push(Number(options.top));
    }) as typeof window.scrollTo;

    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(entry: string) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        client = new QueryClient({
            defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { gcTime: 0 } },
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={[entry]}>
                                    <Probe />
                                    <Routes>
                                        <Route path="/favorites.html" element={<FavoritesPage />} />
                                        <Route
                                            path="/details.html"
                                            element={<p className="details-stub" />}
                                        />
                                    </Routes>
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    const cards = () => [...document.querySelectorAll('.favorite-card')];
    const filters = () => [...document.querySelectorAll<HTMLButtonElement>('.favorites-filter')];
    const filterTexts = () => filters().map((button) => button.textContent);
    const click = async (element: HTMLElement) => act(async () => element.click());

    try {
        await mount('/favorites.html');
        await settle(() => cards().length === 3);
        assert.equal(document.querySelector('.favorites-head__full')!.textContent, '3 объявления');
        assert.equal(document.querySelector('.favorites-head__short')!.textContent, '3');
        assert.deepEqual(filterTexts(), ['Все · 3', 'Грузы · 1', 'Пассажиры · 2']);
        assert.equal(filters()[0].getAttribute('aria-pressed'), 'true', 'All is selected by default');

        const [cargo, ride, old] = cards();
        assert.equal(cargo.querySelector('.favorite-card__type')!.textContent, 'Перевозка груза');
        assert.match(cargo.querySelector('.favorite-card__route')!.textContent!, /Беловодское.*Сокулук/);
        assert.match(cargo.textContent!, /груз до 1\s000 кг/);
        assert.equal(cargo.querySelector('.sg-status')!.textContent, 'Активно');
        assert.ok(cargo.querySelector('.favorite-card__icon--warm'), 'Cargo uses the peach icon');
        assert.ok(ride.querySelector('.favorite-card__icon--cool'), 'Passenger request uses the blue icon');
        assert.match(ride.textContent!, /1 пассажир/);
        const open = ride.querySelector<HTMLAnchorElement>('a.favorite-card__open')!;
        assert.match(open.getAttribute('href')!, /^\/details\.html\?type=ride&id=listing-ride&returnTo=/);
        assert.equal(old.querySelector('.sg-status')!.textContent, 'Срок истёк');
        assert.ok(old.classList.contains('is-muted'), 'Expired card has a muted price');
        assert.equal(old.querySelector('.favorite-card__open'), null, 'Expired card cannot be opened');
        assert.ok(old.querySelector('.favorite-button'), 'Expired card can be removed');

        await click(filters()[2]);
        assert.equal(path, '/favorites.html?filter=passengers');
        assert.equal(cards().length, 2);
        assert.equal(filters()[2].getAttribute('aria-pressed'), 'true');

        Object.defineProperty(window, 'scrollY', { configurable: true, value: 420 });
        await click(cards()[0].querySelector<HTMLAnchorElement>('a.favorite-card__open')!);
        await settle(() => path.startsWith('/details.html'));
        assert.match(path, /returnTo=%2Ffavorites\.html%3Ffilter%3Dpassengers/);
        await mount('/favorites.html?filter=passengers');
        await settle(() => cards().length === 2 && scrolls.includes(420));
        assert.equal(filters()[2].getAttribute('aria-pressed'), 'true', 'Filter is restored on return');
        assert.equal(sessionStorage.getItem('sapargo.favorites.scroll'), null, 'Saved position is used once');

        await click(filters()[1]);
        assert.equal(cards().length, 1);
        failDelete = true;
        await click(cards()[0].querySelector<HTMLButtonElement>('.favorite-button')!);
        await settle(() => !!document.querySelector('.favorite-card .sg-alert'));
        assert.equal(cards().length, 1, 'Card stays when removal fails');
        assert.deepEqual(filterTexts(), ['Все · 3', 'Грузы · 1', 'Пассажиры · 2']);

        failDelete = false;
        await click(cards()[0].querySelector<HTMLButtonElement>('.favorite-button')!);
        await settle(() => cards().length === 0);
        assert.equal(document.querySelector('.sg-state__title')!.textContent, ru.favorites.emptyCategory);
        assert.deepEqual(filterTexts(), ['Все · 2', 'Грузы · 0', 'Пассажиры · 2']);
        assert.equal(document.querySelector('.favorites-head__full')!.textContent, '2 объявления');
        await click(filters()[2]);
        assert.equal(cards().length, 2, 'Passenger requests stay available');

        items = [
            ...items,
            favorite('trip', 'TRIP', { offeredSeats: 3, hasSeparateParcelPrice: true, parcelPrice: null }),
            favorite('parcel', 'PARCEL_ORDER', { departureAt: null, date: '2099-11-27', weightKg: 5 }),
        ];
        await mount('/favorites.html');
        await settle(() => cards().length === 4);
        assert.deepEqual(filterTexts(), [
            'Все · 4',
            'Грузы · 0',
            'Пассажиры · 2',
            'Поездки · 1',
            'Посылки · 1',
        ]);
        assert.match(cards()[2].textContent!, /3 места/);
        assert.match(cards()[2].textContent!, /За пассажира.*600.*За посылку.*Договорная/);

        items = [];
        await mount('/favorites.html');
        await settle(() => document.querySelector('.sg-state__title')?.textContent === ru.favorites.empty);
        assert.equal(filters().length, 0);
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
