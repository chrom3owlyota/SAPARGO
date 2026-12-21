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
import { NavigationEffects } from '../src/navigation/NavigationEffects';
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
                <NavigationEffects key={location.pathname} />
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

async function settle(condition: () => boolean, timeout = 1000) {
    for (let n = 0; n < timeout / 10 && !condition(); n++)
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
    await settleMapMotion();
}
async function settleMapMotion() {
    if (!document.querySelector('.search-page--map-active')) return;
    await act(async () => {
        await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()));
        const event = new Event('transitionend', { bubbles: true });
        Object.defineProperty(event, 'propertyName', { value: 'transform' });
        document.querySelector('#search-menu')?.dispatchEvent(event);
    });
}
async function change(selector: string, value: string) {
    await act(async () => {
        const element = document.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
        const select = element instanceof HTMLSelectElement;
        Object.getOwnPropertyDescriptor(
            select ? HTMLSelectElement.prototype : HTMLInputElement.prototype,
            'value',
        )!.set!.call(element, value);
        element.dispatchEvent(new Event(select ? 'change' : 'input', { bubbles: true }));
    });
}
async function swipe(selector: string, start: number, end: number, dx = 0) {
    const target = document.querySelector<HTMLElement>(selector)!;
    await act(async () => {
        for (const [type, y, x] of [
            ['pointerdown', start, 100],
            ['pointerup', end, 100 + dx],
        ] as const) {
            const event = new MouseEvent(type, { bubbles: true, clientX: x, clientY: y });
            Object.defineProperty(event, 'pointerId', { value: 1 });
            target.dispatchEvent(event);
        }
    });
    await settleMapMotion();
}
async function touchSwipe(
    selector: string,
    dy: number,
    options: { dx?: number; cancel?: boolean; multi?: boolean } = {},
) {
    const target = document.querySelector<HTMLElement>(selector)!;
    let prevented = false;
    await act(async () => {
        for (const type of ['touchstart', 'touchmove', options.cancel ? 'touchcancel' : 'touchend']) {
            const touch = {
                identifier: 1,
                clientX: 100 + (type === 'touchstart' ? 0 : (options.dx ?? 0)),
                clientY: 100 + (type === 'touchstart' ? 0 : dy),
            };
            const touches = [touch, ...(options.multi ? [{ ...touch, identifier: 2 }] : [])];
            const event = new Event(type, { bubbles: true, cancelable: true });
            Object.defineProperties(event, {
                touches: { value: type === 'touchend' || type === 'touchcancel' ? [] : touches },
                changedTouches: { value: [touch] },
            });
            target.dispatchEvent(event);
            if (type === 'touchmove') prevented = event.defaultPrevented;
        }
    });
    await settleMapMotion();
    return prevented;
}
async function touchStep(type: string, dy: number, selector = '#search-menu') {
    await act(async () => {
        const touch = { identifier: 7, clientX: 100, clientY: 100 + dy };
        const event = new Event(type, { bubbles: true, cancelable: true });
        Object.defineProperties(event, {
            touches: { value: type === 'touchend' || type === 'touchcancel' ? [] : [touch] },
            changedTouches: { value: [touch] },
        });
        document.querySelector(selector)!.dispatchEvent(event);
    });
}
function pointerEvent(type: string, dy: number) {
    const event = new MouseEvent(type, {
        bubbles: true,
        clientX: 100,
        clientY: 100 + dy,
        buttons: type === 'pointerup' ? 0 : 1,
    });
    Object.defineProperty(event, 'pointerId', { value: 8 });
    return event;
}
async function pointerStep(type: string, dy: number) {
    await act(async () => {
        document.querySelector('#search-menu')!.dispatchEvent(pointerEvent(type, dy));
    });
}
function assertMenuRecovered() {
    assert.equal(
        document.querySelector('.search-page--map-active'),
        null,
        'The overlay no longer blocks the page',
    );
    assert.equal(document.querySelector('#search-page')?.hasAttribute('data-map-dragging'), false);
    for (const selector of ['#search-menu', '#search-results', '.search-submit-bar'])
        assert.equal(document.querySelector(selector)?.hasAttribute('inert'), false, selector);
}
function backHref() {
    return document.querySelector<HTMLAnchorElement>('.search-back')?.getAttribute('href');
}

const catalogVehicles = [
    ['CAR', 'PASSENGER'],
    ['MINIVAN', 'PASSENGER'],
    ['PORTER', 'CARGO'],
    ['GAZELLE', 'CARGO'],
    ['TRUCK', 'CARGO'],
].map(([code, usage]) => ({ code, nameRu: code, nameKy: code, active: true, appliesTo: [usage] }));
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
    let tripSearch: ((url: URL) => Promise<Response>) | undefined;
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        requests.push(url);
        if (url.pathname === '/api/trips' && tripSearch) return tripSearch(url);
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
        else if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test-token' };
        else if (url.pathname === '/api/account/language') data = {};
        else if (url.pathname === '/api/maps/route')
            data = {
                geometry: {
                    type: 'LineString',
                    coordinates: [
                        [74.59, 42.87],
                        [75.9, 42.49],
                    ],
                },
                distanceMeters: 250000,
                durationSeconds: 12600,
            };
        else if (url.pathname.includes('unread-count')) data = { count: 0, dialogs: 0 };
        else if (url.pathname === '/api/favorites' || url.pathname === '/api/promotions/active') data = [];
        else if (url.pathname === '/api/catalog')
            data = url.searchParams.get('kind') === 'VEHICLE_TYPE' ? catalogVehicles : [];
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
        const originalScroll = window.scrollTo;
        const originalY = window.scrollY;
        try {
            let available = 0;
            window.scrollTo = (options) => {
                if (typeof options === 'object') window.scrollY = Math.min(available, options.top || 0);
            };
            window.scrollY = 1200;
            await click('#open-search');
            // Search opens at the top; wait for that frame before leaving it again.
            await settle(() => window.scrollY === 0);
            await click('[data-mode="parcel"]');
            await mount();
            assert.equal(backHref(), '/favorites.html?sort=price', 'Reload retains the search origin');
            await click('.search-back--mobile');
            await settle(() => currentPath === '/favorites.html?sort=price');
            assert.equal(window.scrollY, 0, 'The list is still loading');
            available = 2000;
            document.querySelector('#source')!.append(document.createElement('article'));
            await settle(() => window.scrollY === 1200);
        } finally {
            window.scrollTo = originalScroll;
            window.scrollY = originalY;
        }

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
        const fromControl = document.querySelector<HTMLInputElement>('#search-from')!;
        const fromFeedback = fromControl
            .closest('.sg-field')!
            .querySelector('.sg-field__heading .sg-field__feedback');
        assert.ok(fromFeedback?.querySelector('[data-message]'));
        await change('#search-from', 'Бишкек');
        await click('#search-submit');
        const fromError = document.getElementById('search-from-error')!;
        assert.equal(fromError.parentElement, fromFeedback);
        assert.ok(fromError.compareDocumentPosition(fromControl) & window.Node.DOCUMENT_POSITION_FOLLOWING);
        await change('#search-from', '');
        assert.equal(document.getElementById('search-from-error'), null);

        await change('#search-date', '31.04.2096');
        const datePicker = document.getElementById('search-date-picker')!;
        const dateFeedback = datePicker.closest('.sg-field')!.querySelector('.sg-field__feedback');
        assert.ok(dateFeedback?.querySelector('[data-message]'));
        await click('#search-submit');
        assert.equal(document.getElementById('search-date-error')?.parentElement, dateFeedback);
        assert.equal(datePicker.getAttribute('aria-describedby'), 'search-date-error');
        await settle(() => document.activeElement === datePicker);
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

        await change('#search-maxPrice', '750');
        await change('#search-minSeats', '2');
        await click('.search-filters-toggle');
        const beforeMap = {
            path: currentPath,
            key: currentKey,
            date: document.querySelector<HTMLInputElement>('#search-date')!.value,
        };
        await settle(() => document.querySelector('.search-submit__count')?.textContent === '0');
        assert.equal(
            document.querySelector('#search-menu')!.contains(document.querySelector('#search-submit')),
            false,
            'The fixed find bar is outside the moving panel',
        );
        await touchStep('touchstart', 0);
        await touchStep('touchmove', 64);
        const movingPage = document.querySelector<HTMLElement>('#search-page')!;
        const firstProgress = Number(movingPage.style.getPropertyValue('--search-map-progress'));
        assert.ok(firstProgress > 0 && firstProgress < 1, 'The panel follows the finger before release');
        assert.equal(movingPage.hasAttribute('data-map-dragging'), true);
        assert.equal(
            movingPage.classList.contains('search-page--map'),
            false,
            'A partial pull has not committed the full map',
        );
        await touchStep('touchmove', 96);
        assert.ok(Number(movingPage.style.getPropertyValue('--search-map-progress')) > firstProgress);
        await touchStep('touchcancel', 96);
        assert.equal(movingPage.hasAttribute('data-map-dragging'), false);
        assert.equal(
            movingPage.classList.contains('search-page--map-active'),
            true,
            'A cancelled drag animates back before releasing the overlay',
        );
        await settleMapMotion();
        assert.equal(movingPage.classList.contains('search-page--map-active'), false);
        await settle(() => !!document.querySelector('.search-cover .leaflet-container'));
        const cachedMap = document.querySelector('.search-cover .leaflet-container');
        await touchStep('touchstart', 0);
        await touchStep('touchmove', 24);
        await act(async () => {
            const event = new Event('touchend', { bubbles: true });
            Object.defineProperties(event, {
                touches: { value: [] },
                changedTouches: { value: [{ identifier: 7, clientX: 100, clientY: 124 }] },
            });
            window.dispatchEvent(event);
        });
        await settle(() => !document.querySelector('.search-page--map-active'));
        assert.equal(
            document.querySelector('#search-submit')?.parentElement?.hasAttribute('inert'),
            false,
            'An outside release restores the find button without a synthetic transitionend',
        );
        assertMenuRecovered();
        await pointerStep('pointerdown', 0);
        await pointerStep('pointermove', 24);
        await pointerStep('lostpointercapture', 24);
        await settle(() => !document.querySelector('.search-page--map-active'));
        assertMenuRecovered();
        await touchStep('touchstart', 0);
        await touchStep('touchmove', 24);
        await act(async () => {
            const event = new Event('touchend', { bubbles: true });
            Object.defineProperties(event, { touches: { value: [] }, changedTouches: { value: [] } });
            document.querySelector('#search-menu')!.dispatchEvent(event);
        });
        await settle(() => !document.querySelector('.search-page--map-active'));
        assertMenuRecovered();
        for (const type of ['blur', 'resize', 'pagehide']) {
            await touchStep('touchstart', 0);
            await touchStep('touchmove', 24);
            await act(async () => {
                window.dispatchEvent(new Event(type));
            });
            assertMenuRecovered();
        }
        await touchStep('touchstart', 0);
        await touchStep('touchmove', 24);
        await act(async () => {
            Object.defineProperty(document, 'visibilityState', { configurable: true, value: 'hidden' });
            document.dispatchEvent(new Event('visibilitychange'));
        });
        assertMenuRecovered();
        await act(async () => {
            Reflect.deleteProperty(document, 'visibilityState');
            document.dispatchEvent(new Event('visibilitychange'));
        });
        // An old transitionend must not cancel the next frame of a new opening.
        await pointerStep('pointerdown', 0);
        await pointerStep('pointermove', 64);
        await act(async () => {
            window.dispatchEvent(pointerEvent('pointerup', 64));
            const stale = new Event('transitionend', { bubbles: true });
            Object.defineProperty(stale, 'propertyName', { value: 'transform' });
            document.querySelector('#search-menu')!.dispatchEvent(stale);
        });
        await settle(() => movingPage.style.getPropertyValue('--search-map-progress') === '1');
        assert.ok(document.querySelector('.search-page--map'));
        await touchStep('touchstart', 0, '#search-map-restore');
        await touchStep('touchmove', -24, '#search-map-restore');
        await act(async () => {
            window.dispatchEvent(new Event('blur'));
        });
        assert.equal(
            movingPage.style.getPropertyValue('--search-map-progress'),
            '1',
            'A cancelled close returns to an accessible full map',
        );
        assert.equal(movingPage.hasAttribute('data-map-dragging'), false);
        await click('#search-map-restore');
        assertMenuRecovered();
        // Recover even if the browser omits every release/cancellation event.
        await touchStep('touchstart', 0);
        await touchStep('touchmove', 24);
        await settle(() => !document.querySelector('.search-page--map-active'), 4000);
        assertMenuRecovered();
        await touchStep('touchend', 64);
        assertMenuRecovered();
        const menu = document.querySelector<HTMLElement>('#search-menu')!;
        Object.defineProperty(menu, 'setPointerCapture', {
            configurable: true,
            value: () => {
                throw new Error('Pointer capture unavailable');
            },
        });
        await pointerStep('pointerdown', 0);
        await pointerStep('pointermove', 24);
        await act(async () => {
            window.dispatchEvent(pointerEvent('pointerup', 24));
        });
        await settle(() => !document.querySelector('.search-page--map-active'));
        assertMenuRecovered();
        Reflect.deleteProperty(menu, 'setPointerCapture');
        // The animation fallback is armed even when rAF never invokes its callback.
        const normalFrame = globalThis.requestAnimationFrame;
        try {
            globalThis.requestAnimationFrame = () => 0;
            await act(async () => {
                document.querySelector<HTMLButtonElement>('#search-map-toggle')!.click();
            });
            await settle(() => movingPage.style.getPropertyValue('--search-map-progress') === '1');
            assert.ok(document.querySelector('.search-page--map'));
            assert.equal(document.querySelector<HTMLButtonElement>('#search-map-restore')!.hidden, false);
        } finally {
            globalThis.requestAnimationFrame = normalFrame;
        }
        await click('#search-map-restore');
        assertMenuRecovered();
        const readsBeforeMap = requests.length;
        await swipe('#search-menu', 100, 164);
        assert.ok(document.querySelector('.search-page--map'));
        assert.equal(document.querySelector('#search-menu')?.hasAttribute('inert'), true);
        assert.equal(document.querySelector('#search-results')?.hasAttribute('inert'), true);
        assert.equal(document.querySelector<HTMLButtonElement>('#search-map-restore')!.hidden, false);
        assert.equal(document.activeElement?.id, 'search-map-restore');
        await settle(() => !!document.querySelector('.search-cover .leaflet-container'));
        assert.equal(
            document.querySelector('.search-cover .map-empty'),
            null,
            'The full map works before choosing a route',
        );
        await click('#search-map-restore');
        assert.equal(
            document.querySelector('.search-cover .leaflet-container'),
            cachedMap,
            'Returning to the form retains the already loaded map',
        );
        assert.equal(
            document.querySelector('.search-page--map-active'),
            null,
            'Closing releases the overlay after the transition',
        );
        assert.equal(document.querySelector('.search-page--map'), null);
        assert.equal(document.querySelector('#search-menu')?.hasAttribute('inert'), false);
        assert.equal(document.activeElement?.id, 'search-map-toggle');
        assert.equal(document.querySelector<HTMLInputElement>('#search-maxPrice')?.value, '750');
        assert.equal(document.querySelector<HTMLInputElement>('#search-minSeats')?.value, '2');
        assert.equal(document.querySelector<HTMLInputElement>('#search-date')?.value, beforeMap.date);
        assert.equal(document.querySelector<HTMLElement>('#extra-filters')?.hidden, true);
        assert.deepEqual(
            { path: currentPath, key: currentKey },
            { path: beforeMap.path, key: beforeMap.key },
        );
        assert.equal(requests.length, readsBeforeMap, 'Map controls do not submit search drafts');
        const normalMedia = globalThis.matchMedia;
        globalThis.matchMedia = (query) => ({
            ...normalMedia(query),
            matches: query.includes('prefers-reduced-motion') || normalMedia(query).matches,
        });
        await act(async () => {
            document.querySelector<HTMLButtonElement>('#search-map-toggle')!.click();
        });
        assert.equal(
            movingPage.style.getPropertyValue('--search-map-progress'),
            '1',
            'Reduced motion opens without waiting for animation',
        );
        await act(async () => {
            document.querySelector<HTMLButtonElement>('#search-map-restore')!.click();
        });
        assert.equal(
            document.querySelector('.search-page--map-active'),
            null,
            'Reduced motion closes immediately',
        );
        globalThis.matchMedia = normalMedia;
        await act(async () => {
            document
                .querySelector('#search-map-toggle')!
                .dispatchEvent(new MouseEvent('click', { bubbles: true, detail: 1 }));
        });
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'An ordinary tap does not open the map',
        );
        await swipe('#search-menu', 100, 115);
        assert.equal(document.querySelector('.search-page--map'), null, 'A short movement is not a swipe');
        await swipe('#search-menu', 100, 164, 100);
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'A horizontal swipe does not dismiss the panel',
        );
        assert.equal(await touchSwipe('#search-menu', -64), false, 'Upward form scrolling stays native');
        assert.equal(await touchSwipe('#search-from', 64), false, 'Inputs do not dismiss the panel');
        assert.equal(
            await touchSwipe('.search-modes button', 64),
            false,
            'Mode controls keep normal touch behavior',
        );
        await touchSwipe('#search-menu', 64, { cancel: true });
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'A cancelled gesture does not open the map',
        );
        assert.equal(await touchSwipe('#search-menu', 64, { multi: true }), false);
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'Multiple fingers do not dismiss the panel',
        );
        Object.defineProperty(window, 'scrollY', { configurable: true, value: 120 });
        assert.equal(
            await touchSwipe('#search-menu', 64),
            false,
            'Downward scrolling away from the top stays native',
        );
        assert.equal(document.querySelector('.search-page--map'), null);
        Object.defineProperty(window, 'scrollY', { configurable: true, value: 0 });
        assert.equal(
            await touchSwipe('#search-menu', 64),
            true,
            'A downward panel swipe is handled without page overscroll',
        );
        assert.ok(document.querySelector('.search-page--map'));
        assert.equal(await touchSwipe('#search-map-restore', -64), true);
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'An upward strip swipe restores search',
        );
        await click('#search-map-toggle');
        assert.ok(
            document.querySelector('.search-page--map'),
            'Keyboard and assistive activation remain supported',
        );
        await click('#search-map-restore');
        await swipe('#search-menu', 100, 164);
        await act(async () => window.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Escape' })));
        assert.equal(document.querySelector('.search-page--map'), null);
        await swipe('#search-map-toggle', 100, 155);
        assert.ok(document.querySelector('.search-page--map'), 'Dragging the handle down opens the map');
        await swipe('#search-map-restore', 155, 100);
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'Dragging the island up restores search',
        );
        await swipe('#search-menu', 100, 164);
        await act(async () => {
            document.documentElement.dataset.layout = 'desktop';
        });
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'Desktop restores the regular layout',
        );
        assert.equal(document.querySelector<HTMLElement>('#extra-filters')?.hidden, false);
        await act(async () => {
            document.documentElement.dataset.layout = 'mobile';
        });

        const routeSearch = new URLSearchParams({
            view: 'search',
            mode: 'passenger',
            fromKey: 'kg:bishkek',
            fromLabel: 'Бишкек',
            fromName: 'Бишкек',
            fromLat: '42.87',
            fromLon: '74.59',
            toKey: 'kg:choplon',
            toLabel: 'Чолпон-Ата',
            toName: 'Чолпон-Ата',
            toLat: '42.49',
            toLon: '75.9',
        });
        await mount(`/?${routeSearch}`);
        await settle(
            () => document.querySelector('.search-cover .map-info')?.textContent?.includes('250') === true,
        );
        const routeCanvas = document.querySelector('.search-cover .leaflet-container');
        const routeReads = requests.filter((url) => url.pathname === '/api/maps/route').length;
        await swipe('#search-menu', 100, 164);
        assert.equal(document.querySelector('.search-cover .leaflet-container'), routeCanvas);
        await click('#search-map-restore');
        assert.equal(
            document.querySelector('.search-cover .leaflet-container'),
            routeCanvas,
            'An existing map stays mounted',
        );
        assert.equal(
            requests.filter((url) => url.pathname === '/api/maps/route').length,
            routeReads,
            'Expanding a route does not request it again',
        );
        assert.ok(document.querySelector('.search-cover .map-info')?.textContent?.includes('250'));
        assert.equal(document.querySelector<HTMLInputElement>('#search-from')?.value, 'Бишкек');
        assert.equal(document.querySelector<HTMLInputElement>('#search-to')?.value, 'Чолпон-Ата');

        await mount('/favorites.html?sort=price');
        await click('#open-search');
        await swipe('#search-menu', 100, 164);
        await click('.search-back--mobile');
        await settle(() => currentPath === '/favorites.html?sort=price');
        assert.equal(
            document.querySelector('.search-page--map'),
            null,
            'Leaving search also releases the full map',
        );

        for (const [role, mode, seats, endpoint, ruTitle, kyTitle] of [
            ['client', 'passenger', true, 'trips', 'Найти поездку', 'Сапар табуу'],
            ['client', 'parcel', false, 'trips', 'Найти перевозку посылки', 'Жөнөтмөгө ташуучу табуу'],
            [
                'client',
                'freeTransport',
                true,
                'free-transports',
                'Найти свободный транспорт',
                'Бош унаа табуу',
            ],
            [
                'client',
                'animals',
                false,
                'animal-requests',
                'Найти перевозку животных',
                'Жаныбарларга ташуучу табуу',
            ],
            ['driver', 'rides', true, 'ride-requests', 'Найти пассажиров', 'Жүргүнчүлөрдү табуу'],
            ['driver', 'parcelOrders', false, 'parcel-orders', 'Найти посылки', 'Жөнөтмөлөрдү табуу'],
            ['driver', 'cargo', false, 'cargo-requests', 'Найти грузы', 'Жүк табуу'],
            [
                'driver',
                'animals',
                false,
                'animal-requests',
                'Найти заявки на животных',
                'Жаныбарларга өтүнмө табуу',
            ],
        ] as const) {
            testRole = role;
            await mount(`/?view=search&mode=${mode}`);
            await settle(() => !!document.querySelector('.sg-account--authenticated'));
            await settle(
                () =>
                    document.querySelector(`[data-mode="${mode}"]`)?.getAttribute('aria-checked') === 'true',
            );
            assert.equal(!!document.querySelector('#search-minSeats'), seats, `${role}/${mode}: seat filter`);
            assert.ok(document.querySelector('#search-maxPrice'), `${mode}: price filter`);
            assert.ok(document.querySelector('#search-vehicle'), `${mode}: vehicle filter`);
            assert.equal(document.querySelector('.search-mobile-heading h1')?.textContent, ruTitle);
            await click('[data-language="ky"]');
            await settle(() => document.querySelector('.search-mobile-heading h1')?.textContent === kyTitle);
            assert.equal(document.querySelector('.search-mobile-heading h1')?.textContent, kyTitle);
            await click('[data-language="ru"]');
            await settle(() => document.querySelector('.search-mobile-heading h1')?.textContent === ruTitle);
            assert.equal(document.querySelector('.search-back--desktop'), null, 'No desktop back button');
            assert.ok(
                document.querySelector('.search-back--mobile.sg-round-button'),
                'Mobile back uses the messages button',
            );
            await settle(() => document.querySelector('.search-submit__count')?.textContent === '0');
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
            if (mode === 'cargo' || mode === 'animals' || mode === 'rides') {
                const sortValue = mode === 'rides' ? 'PASSENGERS_DESC' : 'PRICE_ASC';
                assert.deepEqual(
                    [...document.querySelectorAll<HTMLOptionElement>('#search-sort option')].map(
                        (option) => option.value,
                    ),
                    mode === 'rides'
                        ? ['DEPARTURE', 'PUBLISHED', 'PASSENGERS_DESC', 'PASSENGERS_ASC']
                        : ['DEPARTURE', 'PUBLISHED', 'PRICE_ASC', 'PRICE_DESC'],
                    `${mode}: sort options`,
                );
                if (mode === 'rides')
                    assert.equal(
                        document.querySelector('#search-service'),
                        null,
                        'Passenger requests have no service category filter',
                    );
                const beforeSort = requests.length;
                await change('#search-sort', sortValue);
                await settle(() =>
                    requests
                        .slice(beforeSort)
                        .some(
                            (url) =>
                                url.pathname === `/api/${endpoint}` &&
                                url.searchParams.get('sort') === sortValue,
                        ),
                );
                const sortedUrl = new URL(currentPath, 'http://localhost');
                assert.equal(
                    sortedUrl.searchParams.get('maxPrice'),
                    '500.25',
                    'Sorting retains the applied filters',
                );
                assert.equal(sortedUrl.searchParams.get('sort'), sortValue);
                if (mode === 'rides') {
                    assert.equal(
                        sortedUrl.searchParams.get('minSeats'),
                        '2',
                        'Sorting retains the seat filter',
                    );
                    assert.equal(
                        sortedUrl.searchParams.get('vehicleType'),
                        vehicle,
                        'Sorting retains the vehicle',
                    );
                    const sortedRequest = requests
                        .slice(beforeSort)
                        .find((url) => url.searchParams.get('sort') === sortValue)!;
                    assert.equal(sortedRequest.searchParams.get('maxPrice'), '500.25');
                    assert.equal(sortedRequest.searchParams.get('minSeats'), '2');
                    assert.equal(
                        sortedRequest.searchParams.get('page'),
                        '0',
                        'A new order starts from page one',
                    );
                    // Unknown orders (for example a cargo order) fall back to the default order.
                    await mount(`/?view=search&mode=rides&sort=PRICE_ASC`);
                    await settle(() => !!document.querySelector('#search-sort'));
                    assert.equal(
                        document.querySelector<HTMLSelectElement>('#search-sort')!.value,
                        'DEPARTURE',
                        'Foreign sort values are ignored',
                    );
                }
            } else {
                assert.equal(document.querySelector('#search-sort'), null, `${mode}: no sort control`);
            }
        }

        testRole = 'client';
        let resolveSearch!: (response: Response) => void;
        tripSearch = () =>
            new Promise((resolve) => {
                resolveSearch = resolve;
            });
        await mount('/?view=search&mode=passenger');
        await settle(() => !!resolveSearch);
        assert.equal(
            document.querySelector('.search-submit__count'),
            null,
            'No invented count while loading',
        );
        const foundTrip = {
            id: 'found-trip',
            publicId: 'SGOTRIP01',
            driver: { id: 'driver', name: 'Водитель' },
            from: { label: 'Бишкек', localityKey: 'kg:bishkek', localityName: 'Бишкек' },
            to: { label: 'Нарын', localityKey: 'kg:naryn', localityName: 'Нарын' },
            departureAt: '2096-02-29T12:00:00+06:00',
            pricePerPassenger: '700',
            availableSeats: 3,
        };
        await act(async () => {
            resolveSearch(Response.json({ items: [foundTrip], page: 0, size: 9, totalElements: 37 }));
        });
        await settle(() => document.querySelector('.search-submit__count')?.textContent === '37');
        assert.equal(
            document.querySelector('.search-submit__count')?.getAttribute('aria-label'),
            'Найдено объявлений: 37',
        );
        assert.equal(
            document.querySelectorAll('.feed-card').length,
            1,
            'The count is the total, not the loaded cards',
        );
        assert.equal(
            document.querySelector('.search-cover__price'),
            null,
            'No duplicate price labels on the cover',
        );
        tripSearch = async (url) =>
            Response.json({
                items: [{ ...foundTrip, id: 'another-trip' }],
                page: Number(url.searchParams.get('page')),
                size: 9,
                totalElements: 37,
            });
        await click('.feed-more button');
        await settle(() => document.querySelectorAll('.feed-card').length === 2);
        assert.equal(
            document.querySelector('.search-submit__count')?.textContent,
            '37',
            'Pagination retains the full total',
        );
        tripSearch = async () => Response.json({ items: [], page: 0, size: 9, totalElements: 0 });
        await change('#search-maxPrice', '500');
        assert.equal(
            document.querySelector('.search-submit__count')?.textContent,
            '37',
            'Draft edits retain the applied result count',
        );
        await click('#search-submit');
        await settle(() => document.querySelector('.search-submit__count')?.textContent === '0');
        tripSearch = async () => Response.json({ error: 'internal_error' }, { status: 500 });
        await change('#search-maxPrice', '400');
        await click('#search-submit');
        await settle(() => !!document.querySelector('#results .sg-state--error'));
        assert.equal(
            document.querySelector('.search-submit__count'),
            null,
            'A failed search has no false zero count',
        );
        tripSearch = undefined;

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
            to: {
                text: 'Токмок',
                place: { ...point, label: 'Токмок', localityKey: 'kg:tokmok', longitude: 75.29 },
            },
            date: addDays(today(), 2),
            time: '12:00',
            offeredSeats: '2',
            pricePerPassenger: '700',
            parcelPrice: '300',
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
        assert.equal(trip.body.parcelPrice, '300', 'Parcel and passenger prices stay separate');
        assert.equal(
            collectPublication('trip', { ...form, allowsParcels: false }, account).body.parcelPrice,
            undefined,
        );
        assert.equal(
            collectPublication('trip', { ...form, parcelPrice: '-1' }, account).errors.parcelPrice,
            'invalid_price',
        );
        for (const type of ['ride', 'parcel'] as const) {
            assert.equal(collectPublication(type, form, account).body.vehicleType, 'MINIVAN');
            assert.equal(
                collectPublication(type, { ...form, vehicleType: '' }, account).body.vehicleType,
                null,
            );
            assert.equal(
                collectPublication(type, { ...form, vehicleType: 'plane' }, account).errors.vehicleType,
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
            '300.5',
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
            'Verified recovery after outside/missing releases, capture loss/failure, stale transitions, paused frames, lifecycle changes and lost-event timeout; normal map, filters, routes and navigation still pass.',
        );
    } finally {
        await unmount();
    }
}
