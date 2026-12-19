import assert from 'node:assert/strict';
import { act, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter, Route, Routes, useLocation, useSearchParams } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider, translate } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import { resetCsrf } from '../src/api';
import { addDays } from '../src/components/DateInput';
import { today } from '../src/components/ui';
import { iconPaths } from '../src/icon-paths';
import { nameError, passwordErrors, type AccountRules } from '../src/accountRules';
import type { PhoneCountry } from '../src/phone';
import type { Account, Trip, TripRequest, FreeTransport, FreeTransportRequest } from '../src/types';
import App from '../src/App';
import AuthPage from '../src/pages/AuthPage';
import ProfilePage from '../src/pages/ProfilePage';
import PasswordPage from '../src/pages/PasswordPage';
import CreatePage from '../src/pages/CreatePage';
import HomePage from '../src/pages/HomePage';
import SearchPage from '../src/pages/SearchPage';
import MyPage from '../src/pages/MyPage';
import { sectionBackPath, sectionLink, withSectionReturn } from '../src/navigation/sectionReturn';
import { TripActions } from '../src/publications/TripActions';
import FreeTransportDetails from '../src/free-transport/Details';

function CurrentLocation() {
    const { pathname, search, hash } = useLocation();
    return (
        <output id="app-location" hidden>
            {pathname + search + hash}
        </output>
    );
}

function MainPage() {
    const [params] = useSearchParams();
    if (params.get('view') === 'my') return <MyPage />;
    return params.get('view') === 'search' ? (
        <div data-testid="search">
            <SearchPage />
        </div>
    ) : (
        <div data-testid="home">
            <HomePage />
        </div>
    );
}

async function settle(condition: () => boolean, message = 'Expected account UI state') {
    for (let i = 0; i < 60 && !condition(); i++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    const path = document.querySelector('#app-location')?.textContent;
    assert.ok(condition(), path ? `${message} (location: ${path})` : message);
}
function input(selector: string) {
    const element = document.querySelector<HTMLInputElement | HTMLSelectElement>(selector);
    assert.ok(element, selector);
    return element;
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => element.click());
}
async function change(selector: string, value: string) {
    await act(async () => {
        const element = input(selector);
        const proto =
            element instanceof HTMLSelectElement ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
        Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(element, value);
        element.dispatchEvent(
            new Event(element instanceof HTMLSelectElement ? 'change' : 'input', { bubbles: true }),
        );
    });
}
async function submit(selector: string) {
    await act(async () => {
        const form = document.querySelector(selector);
        assert.ok(form, selector);
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
}

export async function run(rules: AccountRules, countries: PhoneCountry[]) {
    for (const password of ['1234567', 'a'.repeat(65), 'я'.repeat(37), '😀'.repeat(19)])
        assert.equal(passwordErrors(password, password, rules).password, 'invalid_length');
    for (const password of ['12345678', 'a'.repeat(64), 'я'.repeat(36), '😀'.repeat(18)])
        assert.deepEqual(passwordErrors(password, password, rules), {});
    for (const password of [
        ' password123',
        'password123 ',
        'pass word123',
        'pass\tword123',
        'pass\nword123',
        'pass\u00a0word123',
        'pass\ufeffword123',
    ])
        assert.equal(passwordErrors(password, password, rules).password, 'password_whitespace');
    assert.equal(passwordErrors('        ', '        ', rules).password, 'required');
    assert.equal(passwordErrors('\u00a0'.repeat(8), '\u00a0'.repeat(8), rules).password, 'required');
    assert.equal(nameError('\u00a0\ufeff', rules), 'required');
    assert.equal(nameError('  ' + 'я'.repeat(100) + '  ', rules), '');
    assert.equal(nameError('a'.repeat(101), rules), 'invalid_length');

    const account: Account = {
        id: 'test-account',
        name: 'Account Name',
        email: 'owner@example.com',
        phone: '+996755123456',
        roles: ['CLIENT'],
        language: 'ru',
        vehicle: null,
    };
    const trip: Trip = {
        id: 'test-trip',
        publicId: 'SGOTRIP01',
        driver: { id: account.id, name: account.name },
        vehicle: {
            id: 'car',
            type: 'CAR',
            brand: 'Toyota',
            model: 'Camry',
            color: 'White',
            passengerCapacity: 4,
            loadCapacityKg: null,
            bodyType: null,
        },
        from: { label: 'Bishkek', localityKey: 'kg:bishkek', localityName: 'Bishkek' },
        to: { label: 'Karakol', localityKey: 'kg:karakol', localityName: 'Karakol' },
        departureAt: '2030-01-01T12:00:00+06:00',
        createdAt: '2026-11-01T00:00:00+06:00',
        updatedAt: '2026-11-01T00:00:00+06:00',
        status: 'PUBLISHED',
        offeredSeats: 4,
        availableSeats: 4,
        pricePerPassenger: '100',
        allowsParcels: true,
        allowsBaggage: true,
        allowsPickupAtAddress: false,
        pickupArea: null,
        allowsSmallCargo: false,
        comment: null,
        acceptingRequests: false,
    };
    const freeTransport: FreeTransport = {
        id: 'test-free',
        publicId: 'SGOFREE1',
        driver: trip.driver,
        vehicle: trip.vehicle,
        mode: 'ROUTE',
        from: trip.from,
        to: trip.to,
        area: null,
        availableFrom: '2030-01-01T00:00:00+06:00',
        availableUntil: '2030-01-05T00:00:00+06:00',
        conditions: 'Test conditions',
        priceUnit: 'PER_TRIP',
        price: '500',
        status: 'OPEN',
        active: true,
        createdAt: trip.createdAt,
        updatedAt: trip.updatedAt,
    };
    let emptyFreeRequests = false;
    let failFreeRequests = false;
    let failFreeAction = true;
    let freeStatus: FreeTransportRequest['status'] = 'PENDING';
    function freeRequests(): FreeTransportRequest[] {
        return emptyFreeRequests
            ? []
            : Array.from({ length: 20 }, (_, i) => ({
                  id: `free-request-${i}`,
                  publicId: `SGOFREEREQ${i}`,
                  freeTransportId: freeTransport.id,
                  client: { id: 'free-client', name: 'Client ' + 'Longname'.repeat(8) },
                  status: i === 0 ? freeStatus : 'PENDING',
                  date: '2030-01-02',
                  description: `Transport request ${i}`,
                  comment: 'Request comment',
                  createdAt: trip.createdAt,
                  updatedAt: trip.updatedAt,
              }));
    }
    // JSDOM has no native dialog implementation; keep confirmation interaction testable.
    window.HTMLDialogElement.prototype.showModal = function () {
        this.open = true;
    };
    window.HTMLDialogElement.prototype.close = function () {
        this.open = false;
    };
    let emptyRequests = false;
    let quoted = false;
    function tripRequests(parcel: boolean): TripRequest[] {
        return emptyRequests
            ? []
            : Array.from({ length: 20 }, (_, i) => ({
                  id: `${parcel ? 'parcel' : 'passenger'}-${i}`,
                  publicId: `SGOREQ${i}`,
                  tripId: trip.id,
                  passenger: { id: 'other-user', name: 'Passenger' },
                  sender: { id: 'other-user', name: 'Sender' },
                  status: parcel ? (quoted && i === 0 ? 'PRICE_OFFERED' : 'WAITING_PRICE') : 'PENDING',
                  description: `Parcel ${i}`,
                  ...(quoted && i === 0 && parcel ? { price: '500' } : {}),
                  createdAt: trip.createdAt,
                  updatedAt: trip.updatedAt,
                  canReview: false,
                  myReview: null,
              }));
    }
    let current: Account | null = null;
    let loginAccount = account;
    let failRules = false;
    let failChange = true;
    let failReset = true;
    let failLogout = false;
    const writes: { path: string; body: Record<string, string> | undefined }[] = [];
    const tripDates: (string | null)[] = [];
    globalThis.fetch = async (value, options) => {
        const url = new URL(String(value), 'http://localhost');
        const path = url.pathname;
        if (path === '/api/trips') tripDates.push(url.searchParams.get('date'));
        if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (path === '/api/auth/rules')
            return failRules
                ? Response.json({ code: 'request_failed' }, { status: 503 })
                : Response.json(rules);
        if (path === '/api/phone-countries') return Response.json(countries);
        if (path === '/api/account')
            return current
                ? Response.json(current)
                : Response.json({ code: 'authentication_required' }, { status: 401 });
        if (!options?.method || options.method === 'GET') {
            if (
                path === '/api/free-transports/test-free/requests' ||
                path === '/api/my/free-transport-requests'
            ) {
                if (failFreeRequests) return Response.json({ code: 'request_failed' }, { status: 503 });
                const items = freeRequests();
                return Response.json({ items, page: 0, size: 20, totalElements: items.length });
            }
            if (
                path === '/api/favorites' ||
                path === '/api/promotions/active' ||
                path === '/api/promotions/tariffs'
            )
                return Response.json([]);
            if (path === '/api/promotions/listings/FREE_TRANSPORT/test-free')
                return Response.json({ available: false, requests: [] });
            if (
                path === '/api/photos' &&
                new URL(String(value), 'http://localhost').searchParams.get('ownerId') === 'free-client'
            )
                return Response.json([
                    { id: 'client-photo', url: '/test-client-avatar.png', createdAt: trip.createdAt },
                ]);

            if (
                path === '/api/trips/test-trip/passenger-requests' ||
                path === '/api/trips/test-trip/parcel-requests'
            ) {
                const items = tripRequests(path.endsWith('/parcel-requests'));
                return Response.json({ items, page: 0, size: 20, totalElements: items.length });
            }
            if (path === '/api/catalog') return Response.json([]);
            if (
                [
                    '/api/my/activity',
                    '/api/directions/popular',
                    '/api/trips',
                    '/api/free-transports',
                    '/api/ride-requests',
                    '/api/parcel-orders',
                    '/api/cargo-requests',
                    '/api/animal-requests',
                    '/api/admin/users',
                    '/api/admin/listings',
                ].includes(path)
            )
                return Response.json({ items: [], page: 0, size: 20, totalElements: 0 });
            if (path === '/api/users/test-account') return Response.json({ rating: null, reviewsCount: 0 });
            if (path.startsWith('/api/photos')) return Response.json([]);
            throw new Error(`Unexpected account UI read: ${path}`);
        }
        if (path === '/api/auth/password-reset/check') return new Response(null, { status: 204 });
        writes.push({
            path,
            body: options.body
                ? path === '/api/auth/login'
                    ? Object.fromEntries(new URLSearchParams(String(options.body)))
                    : JSON.parse(String(options.body))
                : undefined,
        });
        if (path === '/api/free-transport-requests/free-request-0/accept') {
            if (failFreeAction) return Response.json({ code: 'invalid_state' }, { status: 409 });
            freeStatus = 'ACCEPTED';
            return Response.json({});
        }
        if (path === '/api/passenger-requests/passenger-0/confirm') return Response.json({});
        if (path === '/api/parcel-requests/parcel-0/quote') {
            quoted = true;
            return Response.json({});
        }
        if (path === '/api/auth/login') {
            current = { ...loginAccount };
            return new Response(null, { status: 204 });
        }
        if (path === '/api/auth/logout') {
            if (failLogout) return Response.json({ code: 'request_failed' }, { status: 503 });
            current = null;
            return new Response(null, { status: 204 });
        }
        if (path === '/api/account/password') {
            if (failChange)
                return Response.json(
                    { code: 'validation_failed', fieldErrors: { currentPassword: 'incorrect_password' } },
                    { status: 400 },
                );
            return new Response(null, { status: 204 });
        }
        if (path === '/api/auth/password-reset/confirm')
            return failReset
                ? Response.json(
                      { code: 'validation_failed', fieldErrors: { password: 'invalid_length' } },
                      { status: 400 },
                  )
                : new Response(null, { status: 204 });
        if (path === '/api/account/password-reset' || path === '/api/auth/password-reset')
            return new Response(null, { status: 204 });
        if (path === '/api/auth/register')
            return Response.json(
                { code: 'email_taken', fieldErrors: { email: 'email_taken' } },
                { status: 409 },
            );
        if (path === '/api/account/phone')
            return Response.json(
                { code: 'validation_failed', fieldErrors: { phone: 'invalid_phone' } },
                { status: 400 },
            );
        throw new Error(`Unexpected account UI write: ${path}`);
    };
    const root = createRoot(document.querySelector('#root')!);
    const clients: QueryClient[] = [];
    let renderKey = 0;
    async function renderEntry(path: string, content: ReactNode, seedAccount = true) {
        writes.length = 0;
        resetCsrf();
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } });
        clients.push(client);
        if (seedAccount) client.setQueryData(['account'], current);
        await act(async () =>
            root.render(
                <QueryClientProvider key={++renderKey} client={client}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={[path]}>{content}</MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    async function mount(path: string, signedIn = false, language: 'ru' | 'ky' = 'ru', driver = false) {
        current = signedIn
            ? {
                  ...account,
                  language,
                  ...(driver
                      ? {
                            roles: ['CLIENT', 'DRIVER'],
                            vehicle: {
                                id: 'test-car',
                                type: 'CAR' as const,
                                brand: 'Toyota',
                                model: 'Camry',
                                color: 'White',
                                passengerCapacity: 4,
                                loadCapacityKg: null,
                                bodyType: null,
                            },
                        }
                      : {}),
              }
            : null;
        localStorage.setItem('sapargo.role.test-account', driver ? 'driver' : 'client');
        localStorage.setItem('sapargo.language', language);
        await renderEntry(
            path,
            <Routes>
                <Route path="/" element={<MainPage />} />
                <Route
                    path="/create.html"
                    element={
                        <div data-testid="create">
                            <CreatePage />
                        </div>
                    }
                />
                <Route path="/trip-actions-test" element={<TripActions trip={trip} />} />
                <Route path="/free-details-test" element={<FreeTransportDetails item={freeTransport} />} />
                <Route path="/register.html" element={<AuthPage register />} />
                <Route path="/login.html" element={<AuthPage />} />
                <Route path="/profile.html" element={<ProfilePage />} />
                <Route path="/forgot-password.html" element={<PasswordPage />} />
                <Route path="/reset-password.html" element={<PasswordPage reset />} />
            </Routes>,
        );
    }
    async function mountApp(path: string, signedIn: Account | null) {
        current = signedIn;
        await renderEntry(
            path,
            <>
                <App />
                <CurrentLocation />
            </>,
            false,
        );
    }
    const appPath = () => document.querySelector('#app-location')?.textContent;

    try {
        await mount('/register.html');
        await settle(() => !!document.querySelector('#register-password-hint'));
        assert.ok(document.querySelector('#register-name-hint')!.textContent!.includes('100'));
        assert.equal(document.querySelector('#register-password-hint')!.textContent, 'От 8 до 64 символов.');
        await change('#register-name', 'x'.repeat(101));
        await change('#register-email', 'new@example.com');
        await change('#register-password', 'short');
        await change('#register-passwordConfirmation', 'short');
        await settle(() => !input('.phone-input__country').disabled);
        await change('#register-phone', '755123456');
        await submit('#register-form');
        assert.equal(writes.length, 0);
        assert.ok(document.querySelector('#register-name-error')!.textContent!.includes('100'));
        assert.ok(document.querySelector('#register-password-error')!.textContent!.includes('72'));
        for (const name of ['123', 'Айдана2', '!@?']) {
            await change('#register-name', name);
            await submit('#register-form');
            assert.equal(writes.length, 0, name);
            assert.equal(
                document.querySelector('#register-name-error')!.textContent,
                'Введите имя буквами. Между частями имени можно ставить пробелы, дефисы и апострофы.',
                name,
            );
            assert.match(input('#register-name').getAttribute('aria-describedby')!, /register-name-error/);
        }
        for (const name of ['Айдана', 'Өмүр', 'Aidan', 'Айдана-Мээрим']) {
            await change('#register-name', name);
            await submit('#register-form');
            assert.equal(document.querySelector('#register-name-error'), null, name);
        }
        await change('#register-password', 'short');
        await change('#register-passwordConfirmation', 'short');
        await change('#register-name', 'Valid Name');
        await change('#register-password', 'я'.repeat(37));
        await change('#register-passwordConfirmation', 'я'.repeat(37));
        await submit('#register-form');
        assert.equal(writes.length, 0);
        await change('#register-password', 'я'.repeat(36));
        await change('#register-passwordConfirmation', 'я'.repeat(36));
        await submit('#register-form');
        await settle(() => !!document.querySelector('#register-email-error'));
        assert.equal(input('#register-name').value, 'Valid Name');
        assert.equal(input('#register-phone').value, '755 123 456');
        assert.equal(input('.phone-input__country').value, 'KG');
        assert.equal(writes[0].body?.phone, '+996755123456');
        assert.equal(input('#register-password').value, 'я'.repeat(36));

        failRules = true;
        await mount('/register.html');
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.ok(
            document.querySelector<HTMLButtonElement>('#register-form button[type="submit"]')!.disabled,
        );
        failRules = false;
        await act(async () =>
            [...document.querySelectorAll<HTMLButtonElement>('button')]
                .find((b) => b.textContent === 'Загрузить правила снова')!
                .click(),
        );
        await settle(() => !!document.querySelector('#register-password-hint'));

        for (const language of ['ru', 'ky'] as const) {
            await mount('/profile.html#settings', true, language);
            assert.equal(document.querySelector('.profile a[href="/profile.html#settings"]'), null);
            assert.equal(
                document.querySelector('#settings summary svg path')!.getAttribute('d'),
                iconPaths.gear[0],
            );
            assert.equal(document.querySelector('#password-change-form'), null);
            assert.equal(document.querySelector('#account-password-reset-form'), null);
            assert.ok(document.querySelector<HTMLDivElement>('#password-change-panel')!.hidden);
            assert.equal(document.querySelector('#password-settings')!.tagName, 'DETAILS');
            assert.equal(document.querySelector('#password-settings')!.closest('#settings'), null);
            assert.equal(
                document.querySelector('#password-change-toggle span')!.textContent,
                translate(language, 'fields.password'),
            );
            assert.equal(
                document.querySelector('#password-change-toggle')!.getAttribute('aria-expanded'),
                'false',
            );
            await act(async () =>
                document.querySelector<HTMLButtonElement>('#password-change-toggle')!.click(),
            );
            await settle(() => !!document.querySelector('#change-password-hint'));
            const actions = [
                ...document.querySelectorAll<HTMLButtonElement>('.password-settings__actions > button'),
            ];
            assert.equal(actions.length, 2);
            assert.equal(actions[0].form?.id, 'password-change-form');
            assert.equal(actions[1].form?.id, 'account-password-reset-form');
            assert.ok(
                actions.every(
                    (button) =>
                        button.classList.contains('sg-btn--outline') &&
                        !button.classList.contains('credential-action'),
                ),
            );
            assert.equal(document.querySelector('form form'), null);
            await change('#profile-name-input', 'n'.repeat(101));
            await submit('#name-form');
            assert.ok(document.querySelector('#profile-name-input-error')!.textContent!.includes('100'));
            assert.equal(writes.length, 0);
            await change('#profile-phone-input', '75512345');
            await submit('#phone-form');
            assert.equal(writes.length, 0);
            await change('#profile-phone-input', '+998912345678');
            await submit('#phone-form');
            await settle(() => writes.some((w) => w.path === '/api/account/phone'));
            assert.equal(input('#profile-phone-input').value, '91 234 56 78');
            assert.equal(input('#phone-form .phone-input__country').value, 'UZ');
            await act(async () => actions[1].click());
            await settle(() => !!document.querySelector('#account-password-reset-form [role="status"]'));
            assert.equal(writes.at(-1)!.path, '/api/account/password-reset');
            assert.equal(writes.at(-1)!.body, undefined);
            assert.equal(document.querySelector('#account-password-reset-form input'), null);
            assert.equal(document.querySelector('#change-currentPassword-error'), null);
            assert.ok(
                document.querySelector('#account-password-reset-form')!.textContent!.includes(account.email),
            );
            const before: number = writes.length;
            await change('#change-currentPassword', 'valid-new-123');
            await change('#change-password', 'valid-new-123');
            await change('#change-passwordConfirmation', 'valid-new-123');
            await submit('#password-change-form');
            assert.equal(writes.length, before);
            assert.equal(
                document.querySelector('#change-password-error')!.textContent,
                translate(language, 'fieldErrors.password.password_unchanged'),
            );
            await change('#change-currentPassword', 'wrong-current');
            await change('#change-password', 'valid-new-123');
            await change('#change-passwordConfirmation', 'different');
            await submit('#password-change-form');
            assert.equal(writes.length, before);
            assert.equal(
                document.querySelector('#change-passwordConfirmation-error')!.textContent,
                translate(language, 'fieldErrors.password_mismatch'),
            );
            await change('#change-passwordConfirmation', 'valid-new-123');
            await submit('#password-change-form');
            await settle(() => !!document.querySelector('#change-currentPassword-error'));
            assert.equal(
                document.querySelector('#change-currentPassword-error')!.textContent,
                translate(language, 'fieldErrors.currentPassword.incorrect_password'),
            );
            assert.equal(input('#change-currentPassword').value, 'wrong-current');
            assert.equal(input('#change-password').value, 'valid-new-123');
            assert.equal(input('#change-passwordConfirmation').value, 'valid-new-123');
            assert.ok(!document.querySelector('#change-password-error'));
        }
        failChange = false;
        const visibilityButton =
            input('#change-password').parentElement!.querySelector<HTMLButtonElement>(
                '.auth-password__toggle',
            )!;
        assert.ok(visibilityButton);
        assert.ok(visibilityButton.getAttribute('aria-label'));
        await act(async () => visibilityButton.click());
        assert.equal(input('#change-password').getAttribute('type'), 'text');
        assert.equal(input('#change-currentPassword').getAttribute('type'), 'password');
        assert.equal(input('#change-passwordConfirmation').getAttribute('type'), 'password');
        assert.equal(visibilityButton.getAttribute('aria-pressed'), 'true');
        await act(async () =>
            document
                .querySelector<HTMLButtonElement>(
                    '.password-settings__actions > button[form="password-change-form"]',
                )!
                .click(),
        );
        await settle(() => !!document.querySelector('.profile-password-block > .auth-success'));
        assert.ok(document.body.textContent!.includes(translate('ky', 'password.changed')));
        assert.equal(document.querySelector('#password-change-form'), null);
        assert.equal(document.querySelector('#account-password-reset-form'), null);
        assert.equal(document.querySelector('.password-settings__actions'), null);
        assert.ok(document.querySelector<HTMLDivElement>('#password-change-panel')!.hidden);
        assert.equal(document.querySelector('#login-form'), null);
        assert.equal(
            document.querySelector('#password-change-toggle')!.getAttribute('aria-expanded'),
            'false',
        );
        await act(async () => document.querySelector<HTMLButtonElement>('#password-change-toggle')!.click());
        assert.equal(input('#change-currentPassword').value, '');
        assert.equal(input('#change-password').value, '');
        assert.equal(input('#change-passwordConfirmation').value, '');
        assert.equal(input('#change-password').getAttribute('type'), 'password');
        assert.ok((current as Account | null)?.email === account.email);

        await mount('/forgot-password.html', true);
        await change('#reset-email', 'other@example.com');
        await submit('form');
        await settle(() => writes.some((w) => w.path === '/api/auth/password-reset'));
        assert.equal(writes.at(-1)!.body?.email, 'other@example.com');

        await mount('/reset-password.html#token=valid-test-token', true);
        await settle(() => !!document.querySelector('#reset-password-hint'));
        await change('#reset-password', 'short');
        await change('#reset-passwordConfirmation', 'short');
        await submit('form');
        assert.equal(writes.length, 0);
        assert.ok(document.querySelector('#reset-password-error')!.textContent!.includes('72'));
        await change('#reset-password', 'valid-new-123');
        await change('#reset-passwordConfirmation', 'valid-new-123');
        await submit('form');
        await settle(() => writes.some((w) => w.path === '/api/auth/password-reset/confirm'));
        assert.equal(input('#reset-password').value, 'valid-new-123');
        assert.equal(input('#reset-passwordConfirmation').value, 'valid-new-123');
        assert.equal(writes.at(-1)!.body?.token, 'valid-test-token');
        failReset = false;
        failLogout = true;
        await submit('form');
        await settle(() => !!document.querySelector('.integration-card .sg-form-alert'));
        const confirmedCount = writes.filter((w) => w.path === '/api/auth/password-reset/confirm').length;
        failLogout = false;
        await act(async () => document.querySelector<HTMLButtonElement>('.integration-card button')!.click());
        await settle(() => !!document.querySelector('#login-form'));
        await settle(() => document.body.textContent!.includes(translate('ru', 'password.saved')));
        assert.ok(document.querySelector('#login-form .auth-success'));
        assert.equal(document.querySelector('#reset-password'), null);
        assert.equal(input('#login-password').value, '');
        assert.equal(current as Account | null, null);
        assert.equal(
            writes.filter((w) => w.path === '/api/auth/password-reset/confirm').length,
            confirmedCount,
        );
        for (const [path, destination] of [
            ['/login.html', 'home'],
            ['/login.html?next=%2Fprofile.html%23settings', 'home'],
            ['/login.html?next=%2Fcreate.html', 'create'],
        ]) {
            await mount(path);
            await change('#login-email', 'owner@example.com');
            await change('#login-password', 'valid-new-123');
            await submit('#login-form');
            await settle(() => !!document.querySelector(`[data-testid="${destination}"]`));
        }
        for (const driver of [false, true]) {
            await mount('/', true, 'ru', driver);
            const findTrip = document.querySelector<HTMLAnchorElement>('.dashboard-service')!;
            await act(async () => findTrip.click());
            await settle(() => !!document.querySelector('#search-page'));
            assert.equal(
                document.querySelector<HTMLAnchorElement>('.search-back')!.getAttribute('href'),
                '/',
            );
            await submit('#search-form');
            assert.ok(document.querySelector('.search-back'));
            await act(async () => document.querySelector<HTMLAnchorElement>('.search-back')!.click());
            assert.ok(document.querySelector('#home-sections'));
            assert.equal(document.querySelector('.create-chooser'), null);
        }
        await mount('/?view=search&mode=passenger', true, 'ky');
        assert.equal(
            document.querySelector('.search-back')!.textContent?.trim(),
            translate('ky', 'common.back'),
        );
        for (const [language, createLabel, transportLabel] of [
            ['ru', 'Создать заявку на поездку', 'Смотреть свободный транспорт'],
            ['ky', 'Сапарга өтүнмө түзүү', 'Бош транспортту көрүү'],
        ] as const) {
            await mount('/?view=search&mode=passenger', true, language);
            await settle(() => !!document.querySelector('.search-empty__actions a'));
            assert.equal(
                document.querySelector('.search-empty__actions a')!.textContent?.trim(),
                createLabel,
            );
            assert.equal(document.querySelector('.search-free-hint a')!.textContent?.trim(), transportLabel);
        }
        await mount('/?view=search&mode=passenger', true);
        await settle(() => !!document.querySelector('.search-empty__actions'));
        const dateBox = input('#search-date');
        const readsBeforeEdit = tripDates.length;
        for (const text of ['2', '29', '29.', '29.0']) {
            await change('#search-date', text);
            assert.equal(dateBox.value, text);
            assert.equal(dateBox.getAttribute('aria-invalid'), 'false');
        }
        await act(async () => {
            dateBox.focus();
            dateBox.blur();
        });
        assert.equal(dateBox.getAttribute('aria-invalid'), 'true');
        for (const invalid of ['29.02.2099', '31.04.2096', '2..9022096', '2096/02/29']) {
            await change('#search-date', invalid);
            assert.equal(dateBox.getAttribute('aria-invalid'), 'false');
            await submit('#search-form');
            assert.equal(dateBox.getAttribute('aria-invalid'), 'true');
        }
        assert.equal(tripDates.length, readsBeforeEdit);
        const soon = addDays(today(), 30);
        const soonText = soon.split('-').reverse().join('.');
        await change('#search-date', soonText.replace(/\./g, ''));
        assert.equal(dateBox.value, soonText);
        await submit('#search-form');
        await settle(() => tripDates.at(-1) === soon);
        await change('#search-date', '');
        await act(async () => {
            dateBox.focus();
            dateBox.blur();
        });
        assert.equal(dateBox.getAttribute('aria-invalid'), 'false');
        await submit('#search-form');
        await settle(() => !document.querySelector('.search-applied time'));

        await mount('/create.html?type=parcel', true);
        const parcelDate = document.querySelector<HTMLButtonElement>('button#parcel-date')!;
        assert.equal(parcelDate.getAttribute('aria-invalid'), 'false');
        await click('#parcel-form button.publication-creation__publish[type="submit"]');
        assert.equal(parcelDate.getAttribute('aria-invalid'), 'true');
        assert.equal(parcelDate.getAttribute('aria-describedby'), 'parcel-date-error');
        assert.ok(document.querySelector('#parcel-date-error'));
        assert.equal(
            writes.some((write) => write.path === '/api/parcel-orders'),
            false,
        );
        await click('button#parcel-date');
        await click('dialog[open] .sg-calendar__grid button[aria-current="date"]');
        assert.equal(document.querySelector('dialog[open]'), null);
        assert.equal(parcelDate.getAttribute('aria-invalid'), 'false');
        assert.equal(document.querySelector('#parcel-date-error'), null);
        assert.equal(
            parcelDate.parentElement!.querySelector('button[aria-pressed="true"]')?.textContent,
            translate('ru', 'date.today'),
        );

        const search = new URLSearchParams({
            view: 'search',
            mode: 'passenger',
            fromKey: 'kg:bishkek',
            fromLabel: 'Бишкек',
            fromLat: '42.87',
            fromLon: '74.60',
            toKey: 'kg:osh',
            toLabel: 'Ош',
            toLat: '40.53',
            toLon: '72.80',
            date: addDays(today(), 40),
            minSeats: '3',
        });
        await mount('/?' + search, true);
        await settle(() => !!document.querySelector('.search-empty__actions a'));
        await act(async () => document.querySelector<HTMLAnchorElement>('.search-empty__actions a')!.click());
        await settle(() => input('#ride-passengers').value === '3');
        assert.equal(input('#ride-from').value, 'Бишкек');
        assert.equal(input('#ride-to').value, 'Ош');
        const laterText = addDays(today(), 40).split('-').reverse().join('.');
        assert.equal(document.querySelector('button#ride-date')?.textContent?.trim(), laterText);
        const saved = JSON.parse(sessionStorage.getItem('sapargo.publicationDraft.test-account.ride')!);
        assert.equal(saved.from.place.latitude, 42.87);
        assert.equal(saved.to.place.longitude, 72.8);
        await click('.publication-creation__source-back');
        assert.equal(input('#search-from').value, 'Бишкек');
        assert.equal(input('#search-to').value, 'Ош');
        assert.equal(input('#search-date').value, laterText);
        assert.equal(input('#search-minSeats').value, '3');
        for (const language of ['ru', 'ky'] as const) {
            await mount('/', false, language);
            await settle(() => !!document.querySelector('.dashboard-how'));
            const how = document.querySelector('.dashboard-how')!;
            assert.equal(how.querySelectorAll('.dashboard-how__step').length, 4, language);
            assert.match(how.textContent!, language === 'ru' ? /Как это работает/ : /Бул кантип иштейт/);
            assert.doesNotMatch(how.textContent!, /dashboard\./, language);
            assert.deepEqual(
                [...how.querySelectorAll('.dashboard-how__actions a')].map((link) =>
                    link.getAttribute('href'),
                ),
                ['/?view=search', '/create.html?type=trip&back=home'],
            );
        }
        await mount('/', true);
        assert.equal(
            document.querySelector('.dashboard-how'),
            null,
            'Signed-in users see their orders instead',
        );
        // Exercise the actual home cards and create chooser with empty browser history.
        for (const type of ['parcel', 'cargo', 'animals']) {
            await mount('/', true);
            assert.equal(document.querySelectorAll('.dashboard-service').length, 4);
            const card = document.querySelector<HTMLAnchorElement>(
                `.dashboard-service[href*="type=${type}"]`,
            )!;
            assert.ok(card, type);
            assert.ok(card.getAttribute('href')!.includes('back=home'));
            await act(async () => card.click());
            assert.ok(document.querySelector(`#${type}-form`), type);
            await click('.publication-creation__source-back');
            assert.ok(document.querySelector('#home-sections'));
            assert.equal(document.querySelector('.create-chooser'), null);
        }
        for (const [index, type] of ['ride', 'parcel', 'cargo', 'animals'].entries()) {
            await mount('/create.html', true);
            await act(async () =>
                document.querySelectorAll<HTMLButtonElement>('.create-choice')[index].click(),
            );
            assert.ok(document.querySelector(`#${type}-form`), type);
            await click('.publication-creation__source-back');
            assert.equal(document.querySelectorAll('.create-choice').length, 4);
        }
        for (const type of ['ride', 'parcel', 'cargo', 'animals', 'trip', 'free-transport']) {
            const driver = type === 'trip' || type === 'free-transport';
            await mount(`/create.html?type=${type}&back=home`, true, 'ru', driver);
            assert.ok(document.querySelector(`#${type}-form`), type);
            await click('.publication-creation__source-back');
            assert.ok(document.querySelector('#home-sections'), type);
        }
        await mount('/', true, 'ru', true);
        const freeCard = document.querySelector<HTMLAnchorElement>('.dashboard-free-link')!;
        await act(async () => freeCard.click());
        assert.ok(document.querySelector('#free-transport-form'));
        await click('.publication-creation__source-back');
        assert.ok(document.querySelector('#home-sections'));
        for (const [index, type] of ['trip', 'free-transport'].entries()) {
            await mount('/create.html', true, 'ru', true);
            assert.equal(document.querySelectorAll('.create-choice').length, 2);
            await act(async () =>
                document.querySelectorAll<HTMLButtonElement>('.create-choice')[index].click(),
            );
            assert.ok(document.querySelector(`#${type}-form`), type);
            await click('.publication-creation__source-back');
            assert.equal(document.querySelectorAll('.create-choice').length, 2);
        }
        await mount('/create.html?type=cargo&returnTo=https://outside.test', true);
        await click('.publication-creation__source-back');
        assert.ok(document.querySelector('#home-sections'));
        for (const [mode, driver] of [
            ['passenger', false],
            ['parcel', false],
            ['freeTransport', false],
            ['animals', false],
            ['cargo', true],
        ] as const) {
            await mount(`/?view=search&mode=${mode}`, true, 'ru', driver);
            const toggle = document.querySelector<HTMLButtonElement>('.search-filters-toggle')!;
            assert.ok(toggle.classList.contains('sg-btn--outline'), mode);
            assert.equal(toggle.getAttribute('aria-expanded'), 'true');
            await act(async () => toggle.click());
            assert.equal(document.querySelector<HTMLDivElement>('#extra-filters')!.hidden, true);
            await act(async () => toggle.click());
            assert.equal(document.querySelector<HTMLDivElement>('#extra-filters')!.hidden, false);
        }
        await mount('/?view=my', true, 'ru', true);
        assert.equal(
            document.querySelector<HTMLAnchorElement>('.my-secondary-actions a')!.getAttribute('href'),
            '/complaints.html?returnTo=%2F%3Fview%3Dmy',
        );
        assert.equal(
            document.querySelector<HTMLAnchorElement>('.section-title .sg-back')!.getAttribute('href'),
            '/',
            'My orders opened directly go back home',
        );
        await mount('/?view=my&returnTo=%2F%3Fview%3Dsearch', true, 'ru', true);
        assert.equal(
            document.querySelector<HTMLAnchorElement>('.section-title .sg-back')!.getAttribute('href'),
            '/?view=search',
        );
        const here = (path: string) => {
            const url = new URL(path, 'http://localhost');
            return { pathname: url.pathname, search: url.search, hash: url.hash };
        };
        assert.equal(
            sectionLink('/complaints.html', here('/?view=my&returnTo=%2Fprofile.html')),
            '/complaints.html?returnTo=%2F%3Fview%3Dmy%26returnTo%3D%252Fprofile.html',
        );
        assert.equal(
            sectionLink('/?view=my', here('/?view=my&scope=history&returnTo=%2Fprofile.html')),
            '/?view=my&returnTo=%2Fprofile.html',
            'Links inside a section keep its origin',
        );
        assert.equal(
            sectionLink('/balance.html', here('/profile.html')),
            '/balance.html?returnTo=%2Fprofile.html',
        );
        assert.equal(sectionLink('/?view=my', here('/login.html?next=%2F')), '/?view=my');
        assert.equal(
            withSectionReturn('/balance.html?page=1', new URLSearchParams('id=1&returnTo=%2Fprofile.html')),
            '/balance.html?page=1&returnTo=%2Fprofile.html',
        );
        for (const [search, current, fallback, expected] of [
            ['returnTo=%2F%3Fview%3Dmy', '/complaints.html', '/profile.html', '/?view=my'],
            ['returnTo=https%3A%2F%2Fevil.example', '/favorites.html', '/profile.html', '/profile.html'],
            ['returnTo=%2F%2Fevil.example', '/balance.html', '/profile.html', '/profile.html'],
            ['returnTo=%2Ffavorites.html', '/favorites.html', '/profile.html', '/profile.html'],
            ['', '/?view=my', '/', '/'],
        ] as const)
            assert.equal(sectionBackPath(new URLSearchParams(search), current, fallback), expected);
        assert.ok(document.querySelector('.my-secondary-actions')!.nextElementSibling);
        const scrollIntoView = HTMLElement.prototype.scrollIntoView;
        let headingScrolls = 0;
        HTMLElement.prototype.scrollIntoView = function () {
            if (this.classList.contains('page-heading')) headingScrolls++;
        };
        try {
            await mount('/?view=my&page=1', true, 'ru', true);
            await settle(() => !!document.querySelector('.my-role-action'));
            assert.equal(headingScrolls, 0, 'Opening My must keep the restored position');
            await act(async () => document.querySelector<HTMLButtonElement>('.my-role-action')!.click());
            await settle(() => headingScrolls === 1);
            assert.equal(document.querySelector('.page-heading__eyebrow')!.textContent, 'Режим клиента');
            await act(async () => document.querySelector<HTMLButtonElement>('.my-role-action')!.click());
            await settle(() => headingScrolls === 2);
            await act(async () =>
                document.querySelectorAll<HTMLButtonElement>('.my-section-tabs button')[1].click(),
            );
            await settle(() => !!document.querySelector('.my-section-tabs button.is-active:last-child'));
            assert.equal(headingScrolls, 2, 'Changing the list without a role switch must not scroll');
        } finally {
            HTMLElement.prototype.scrollIntoView = scrollIntoView;
        }

        trip.acceptingRequests = true;
        await mount('/trip-actions-test', true, 'ru', true);
        await settle(() => document.querySelectorAll('.details-request-panel').length === 2);
        let panels = [...document.querySelectorAll<HTMLDetailsElement>('.details-request-panel')];
        for (const panel of panels) {
            assert.equal(panel.open, false);
            assert.equal(panel.querySelector('.details-request-panel__count')!.textContent, '20');
            const region = panel.querySelector<HTMLElement>('[role="region"]')!;
            assert.equal(region.tabIndex, 0);
            assert.ok(region.getAttribute('aria-label'));
            await act(async () => panel.querySelector<HTMLElement>('summary')!.click());
            assert.equal(panel.open, true);
            assert.equal(region.querySelectorAll('article.details-item').length, 20);
        }
        assert.equal(document.querySelector('#request-passenger-0 input[name="agreedPrice"]'), null);
        await change('#request-parcel-0 input', '500');
        await submit('#request-parcel-0 form.details-inline-form');
        await settle(() => !document.querySelector('#request-parcel-0 form.details-inline-form'));
        assert.ok(
            writes.some((w) => w.path === '/api/parcel-requests/parcel-0/quote' && w.body?.price === '500'),
        );
        assert.ok(document.querySelector('#request-parcel-0')!.textContent!.includes('500'));
        panels = [...document.querySelectorAll<HTMLDetailsElement>('.details-request-panel')];
        assert.ok(panels[1].open, 'Refreshing requests preserves the expanded panel');
        trip.pricePerPassenger = null;
        await mount('/trip-actions-test', true, 'ru', true);
        const agreement = '#request-passenger-0 input[name="agreedPrice"]';
        await settle(() => !!document.querySelector(agreement));
        await act(async () => document.querySelector<HTMLElement>('.details-request-panel summary')!.click());
        const confirmPath = '/api/passenger-requests/passenger-0/confirm';
        for (const invalid of ['', '0', '0,5', '1500.50', '20001']) {
            await change(agreement, invalid);
            await submit('#request-passenger-0 form.details-inline-form');
            assert.ok(document.querySelector('#request-passenger-0 .sg-field-error'));
            assert.ok(!writes.some((w) => w.path === confirmPath));
        }
        await change(agreement, '875');
        await submit('#request-passenger-0 form.details-inline-form');
        await settle(() => writes.some((w) => w.path === confirmPath && w.body?.agreedPrice === '875'));
        trip.pricePerPassenger = '100';
        trip.acceptingRequests = false;
        emptyRequests = true;
        await mount('/trip-actions-test', true, 'ky', true);
        await settle(() => document.querySelectorAll('.details-request-panel').length === 2);
        for (const panel of document.querySelectorAll<HTMLDetailsElement>('.details-request-panel')) {
            assert.equal(panel.querySelector('.details-request-panel__count')!.textContent, '0');
            await act(async () => panel.querySelector<HTMLElement>('summary')!.click());
            assert.ok(panel.querySelector('[role="region"]')!.textContent!.trim());
        }
        for (const language of ['ru', 'ky'] as const) {
            freeStatus = 'PENDING';
            await mount('/free-details-test', true, language, true);
            await settle(
                () =>
                    document.querySelector('.details-aside .details-request-panel__count')?.textContent ===
                    '20',
            );
            const panel = document.querySelector<HTMLDetailsElement>(
                '.details-aside .details-request-panel',
            )!;
            assert.equal(document.querySelector('.details-main .free-transport-request'), null);
            assert.equal(panel.open, false);
            assert.equal(
                panel.querySelector('summary > span')!.textContent,
                translate(language, 'freeTransport.requests.incoming'),
            );
            await act(async () => panel.querySelector<HTMLElement>('summary')!.click());
            assert.equal(panel.open, true);
            assert.equal(panel.querySelectorAll('.free-transport-request').length, 20);
            assert.equal(panel.querySelector<HTMLElement>('[role="region"]')!.tabIndex, 0);
            await settle(() => !!document.querySelector('#request-free-request-0 .sg-avatar img'));
            const first = document.querySelector('#request-free-request-0')!;
            const person = first.querySelector<HTMLAnchorElement>('.details-person')!;
            assert.equal(person.getAttribute('href'), '/user.html?id=free-client');
            assert.ok(person.querySelector('strong')!.textContent!.includes('Longname'));
            const image = person.querySelector<HTMLImageElement>('img')!;
            assert.ok(image.src.includes('/test-client-avatar.png'));
            await act(async () => image.dispatchEvent(new Event('error')));
            assert.equal(person.querySelector('img'), null);
            assert.equal(person.querySelector('.sg-avatar')!.textContent, 'C');
            const buttons = [
                ...first.querySelectorAll<HTMLButtonElement>('.free-transport-request-actions > button'),
            ];
            assert.deepEqual(
                buttons.map((b) => b.textContent),
                [
                    translate(language, 'freeTransport.requests.accept'),
                    translate(language, 'freeTransport.requests.reject'),
                ],
            );
        }
        const firstFree = document.querySelector('#request-free-request-0')!;
        const confirmAccept = async () => {
            await act(async () =>
                firstFree
                    .querySelector<HTMLButtonElement>('.free-transport-request-actions > button')!
                    .click(),
            );
            assert.ok(document.querySelector('dialog[open]'));
            await act(async () =>
                document.querySelector<HTMLButtonElement>('dialog .sg-btn--primary')!.click(),
            );
        };
        await confirmAccept();
        await settle(() => !!firstFree.querySelector('[role="alert"]'));
        assert.ok(document.querySelector<HTMLDetailsElement>('.details-request-panel')!.open);
        failFreeAction = false;
        await confirmAccept();
        await settle(() =>
            firstFree.textContent!.includes(translate('ky', 'status.freeTransportRequest.ACCEPTED')),
        );
        assert.ok(writes.some((w) => w.path === '/api/free-transport-requests/free-request-0/accept'));
        assert.ok(document.querySelector<HTMLDetailsElement>('.details-request-panel')!.open);
        const acceptedButtons = [
            ...firstFree.querySelectorAll<HTMLButtonElement>('.free-transport-request-actions button'),
        ].map((b) => b.textContent);
        assert.ok(acceptedButtons.includes(translate('ky', 'freeTransport.requests.cancel')));
        assert.ok(acceptedButtons.includes(translate('ky', 'freeTransport.requests.complete')));
        assert.ok(!acceptedButtons.includes(translate('ky', 'freeTransport.requests.accept')));
        freeTransport.driver = { id: 'free-driver', name: 'Another Driver' };
        freeStatus = 'PENDING';
        await mount('/free-details-test', true);
        await settle(() => !!document.querySelector('#request-free-request-0'));
        assert.equal(document.querySelector('.details-request-panel'), null);
        const clientRequest = document.querySelector('#request-free-request-0')!;
        assert.equal(
            clientRequest.querySelector<HTMLAnchorElement>('.details-person')!.getAttribute('href'),
            '/user.html?id=free-driver',
        );
        assert.deepEqual(
            [...clientRequest.querySelectorAll('.free-transport-request-actions > button')].map(
                (b) => b.textContent,
            ),
            [translate('ru', 'freeTransport.requests.cancel')],
        );
        freeTransport.driver = trip.driver;
        emptyFreeRequests = true;
        await mount('/free-details-test', true, 'ru', true);
        await settle(() => document.querySelector('.details-request-panel__count')?.textContent === '0');
        assert.ok(
            document
                .querySelector('.details-request-panel__scroll')!
                .textContent!.includes(translate('ru', 'freeTransport.requests.empty')),
        );
        failFreeRequests = true;
        await mount('/free-details-test', true, 'ru', true);
        await settle(() => !!document.querySelector('.details-request-panel__scroll button'));
        failFreeRequests = false;
        await act(async () =>
            document.querySelector<HTMLButtonElement>('.details-request-panel__scroll button')!.click(),
        );
        await settle(() => document.querySelector('.details-request-panel__count')?.textContent === '0');
        freeTransport.driver = { id: 'free-driver', name: 'Another Driver' };
        await mount('/free-details-test', true);
        await settle(() => !!document.querySelector('.free-transport-request-form'));
        assert.equal(
            document.querySelector('.details-request-panel'),
            null,
            'Client booking form remains visible',
        );
        assert.ok(document.querySelector('.details-aside .free-transport-request-form'));

        const administrator: Account = {
            ...account,
            email: 'admin@example.com',
            roles: ['CLIENT', 'DRIVER', 'ADMIN'],
            vehicle: trip.vehicle,
        };
        loginAccount = administrator;
        for (const [next, destination] of [
            ['/messages.html', '/admin.html'],
            ['/admin.html?tab=listings', '/admin.html?tab=listings'],
        ]) {
            await mountApp('/login.html?' + new URLSearchParams({ next }), null);
            await settle(() => !!document.querySelector('#login-form'));
            await change('#login-email', administrator.email);
            await change('#login-password', 'valid-new-123');
            await submit('#login-form');
            await settle(
                () => appPath() === destination && !!document.querySelector('.admin-workspace'),
                `Expected admin login destination ${destination}`,
            );
        }
        for (const path of [
            '/',
            '/?view=search',
            '/?view=my',
            '/create.html',
            '/details.html?type=trip&id=test-trip',
            '/user.html?id=test-account',
            '/notifications.html',
            '/messages.html',
            '/favorites.html',
            '/balance.html',
            '/complaints.html',
            '/map-demo.html',
            '/login.html',
            '/register.html',
            '/reset-password.html',
            '/unknown.html',
        ]) {
            await mountApp(path, administrator);
            await settle(() => appPath() === '/admin.html', path);
        }
        await mountApp('/admin-user.html?id=test-account', administrator);
        await settle(() => appPath() === '/admin.html?tab=users&id=test-account');

        await click('.sg-account__profile');
        await settle(() => appPath() === '/profile.html' && !!document.querySelector('.profile--admin'));
        assert.equal(document.querySelector('#vehicle, .profile-menu, .profile-hero__public'), null);
        assert.equal(document.querySelector('.sg-bottom, .sg-header__chat, .sg-header__bell'), null);
        assert.ok(document.querySelector('#personal-details #name-form'));
        assert.ok(document.querySelector('#personal-details #phone-form'));
        assert.ok(document.querySelector('#password-settings'));
        await click('.profile-hero__camera');
        await settle(
            () => !!document.querySelector('.profile-hero__photos input[type=file]'),
            'Expected photo editor',
        );
        await click('.profile-hero__admin');
        await settle(() => appPath() === '/admin.html');
        await click('.sg-header__menu');
        await settle(() => appPath() === '/profile.html#settings');
        assert.ok(document.querySelector('#settings[open]'));
        await click('.profile-logout');
        await settle(
            () => appPath()?.split('?')[0] === '/login.html' && !!document.querySelector('#login-form'),
            'Expected login page after admin logout',
        );
        assert.equal(current, null);

        for (const lang of ['ru', 'ky'] as const)
            for (const key of [
                'accountRules.passwordHint',
                'accountRules.nameHint',
                'fieldErrors.name.invalid_length',
                'fieldErrors.password.invalid_length',
            ]) {
                const text = translate(lang, key, { ...rules });
                assert.notEqual(text, key);
                assert.ok(!/\{\w+\}/.test(text), text);
            }
    } finally {
        await act(async () => root.unmount());
        for (const client of clients) client.clear();
    }
}
