import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation, useNavigate, useSearchParams } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import MyPage from '../src/pages/MyPage';
import DetailsPage from '../src/pages/DetailsPage';
import { NavigationEffects } from '../src/navigation/NavigationEffects';

let path = '';
let browserBack: (() => void) | undefined;
let open: ((to: string) => void) | undefined;
let available = 0;

function TestApp() {
    const location = useLocation();
    const navigate = useNavigate();
    path = location.pathname + location.search;
    browserBack = () => void navigate(-1);
    open = (to) => void navigate(to);
    return (
        <div key={location.pathname}>
            <NavigationEffects />
            <Routes>
                <Route path="/" element={<Feed />} />
                <Route path="/details.html" element={<DetailsPage />} />
            </Routes>
        </div>
    );
}
function Feed() {
    const [params] = useSearchParams();
    return params.get('view') === 'my' ? <MyPage /> : <p id="home">home</p>;
}
async function settle(condition: () => boolean, message = '') {
    for (let n = 0; n < 150 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `${message} (path ${path}, scroll ${window.scrollY})`);
}
function scrollBy(user: number) {
    window.scrollY = Math.min(available, user);
    window.dispatchEvent(new window.Event('scroll'));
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

export async function run() {
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown = { items: [], totalElements: 0, page: 0, size: 20 };
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/account')
            data = { id: 'me', name: 'Водитель', language: 'ru', roles: ['CLIENT'], vehicle: null };
        else if (url.pathname === '/api/my/activity')
            data = {
                page: 0,
                size: 20,
                totalElements: 1,
                items: [
                    {
                        id: 'publication-1',
                        publicId: 'SGO000001',
                        type: 'trip',
                        group: url.searchParams.get('scope') || 'active',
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
        else if (url.pathname === '/api/trips/trip-1') data = trip;
        else if (
            ['/api/photos', '/api/promotions/active', '/api/catalog', '/api/favorites'].includes(url.pathname)
        )
            data = [];
        else if (url.pathname === '/api/reviews/ratings') data = [];
        return Response.json(data);
    };
    const originalScroll = window.scrollTo;
    window.scrollTo = ((options: ScrollToOptions) => {
        scrollBy(typeof options === 'object' ? options.top || 0 : 0);
    }) as typeof window.scrollTo;
    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    const card = '.order-card a.feed-card__details';
    const back = '.details > a.sg-inline-action';
    async function openCard() {
        const link = document.querySelector<HTMLAnchorElement>(card);
        assert.ok(link, 'Card link');
        await act(async () => link.click());
        available = 0;
        scrollBy(0);
        await settle(() => !!document.querySelector(back), 'Card is opened');
    }
    try {
        for (const scope of ['active', 'history']) {
            const list = `/?view=my&tab=publications&scope=${scope}`;
            available = 6000;
            window.scrollY = 0;
            if (root) await act(async () => root!.unmount());
            client?.clear();
            root = createRoot(document.getElementById('root')!);
            client = new QueryClient({
                defaultOptions: { queries: { retry: false, gcTime: 0, staleTime: Infinity } },
            });
            await act(async () =>
                root!.render(
                    <QueryClientProvider client={client!}>
                        <LanguageProvider>
                            <SessionProvider>
                                <LayoutProvider>
                                    <MemoryRouter initialEntries={['/', list]}>
                                        <TestApp />
                                    </MemoryRouter>
                                </LayoutProvider>
                            </SessionProvider>
                        </LanguageProvider>
                    </QueryClientProvider>,
                ),
            );
            await settle(() => !!document.querySelector(card), 'List is loaded');

            scrollBy(2400);
            await openCard();
            available = 6000;
            await act(async () => browserBack!());
            await settle(() => path === list && window.scrollY === 2400, `Browser back restores ${scope}`);

            scrollBy(1800);
            await openCard();
            available = 6000;
            await act(async () => document.querySelector<HTMLAnchorElement>(back)!.click());
            await settle(() => path === list && window.scrollY === 1800, `Back link restores ${scope}`);

            await act(async () => open!('/'));
            await settle(() => !!document.querySelector('#home'));
            await act(async () => open!(list));
            await settle(() => path === list && window.scrollY === 0, 'A new visit starts at the top');
        }
    } finally {
        window.scrollTo = originalScroll;
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
