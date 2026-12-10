import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import ProfilePage from '../src/pages/ProfilePage';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

let roles = ['CLIENT', 'ADMIN'];
let name = 'admin';
let email = 'admin@demo.test';
let rating: number | null = null;
let fail = false;
let gate: Promise<void> | null = null;

export async function run() {
    for (const dictionary of [ru, kg]) {
        assert.ok(dictionary.profileUi.changePhoto);
        assert.ok(dictionary.profileUi.sinceFailed && dictionary.profileUi.reviewsFailed);
        for (const role of ['ADMIN', 'DRIVER', 'CLIENT'] as const)
            assert.ok(dictionary.profileUi.roleBadge[role], role);
    }
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        const path = url.pathname;
        if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (path === '/api/account')
            return Response.json({
                id: 'me',
                name,
                email,
                phone: null,
                language: 'ru',
                roles,
                vehicle: null,
            });
        if (path === '/api/users/me' && gate) await gate;
        if (path === '/api/users/me' && fail)
            return Response.json({ code: 'service_unavailable' }, { status: 503 });
        if (path === '/api/users/me')
            return Response.json({
                id: 'me',
                name,
                registeredAt: '2026-11-03T10:00:00+06:00',
                vehicle: null,
                completedTransports: 0,
                rating,
                reviewsCount: rating == null ? 0 : 12,
            });
        if (path === '/api/auth/rules') return Response.json({});
        if (path === '/api/phone-countries') return Response.json([]);
        return Response.json([]);
    };

    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(ready = () => !!document.querySelector('.profile-hero__since time')) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <SessionProvider>
                            <LayoutProvider>
                                <MemoryRouter initialEntries={['/profile.html']}>
                                    <Routes>
                                        <Route path="/profile.html" element={<ProfilePage />} />
                                    </Routes>
                                </MemoryRouter>
                            </LayoutProvider>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(ready);
    }
    const hero = () => document.querySelector('.profile-hero')!;
    const text = (selector: string) => hero().querySelector(selector)?.textContent || '';
    try {
        await mount(() => !!document.querySelector('.profile-hero__admin'));
        assert.equal(text('.profile-hero__name'), 'admin');
        assert.equal(text('.profile-hero__role'), ru.profileUi.roleBadge.ADMIN);
        assert.equal(text('.profile-hero__email'), 'admin@demo.test');
        assert.equal(hero().querySelector('.profile-hero__admin')!.getAttribute('href'), '/admin.html');
        assert.equal(
            hero().querySelector('.profile-hero__public, .profile-hero__since, .profile-hero__reviews'),
            null,
        );
        assert.equal(
            hero().querySelector('.profile-hero__photos'),
            null,
            'Photo editor is closed by default',
        );

        const camera = hero().querySelector<HTMLButtonElement>('.profile-hero__camera')!;
        assert.equal(camera.getAttribute('aria-label'), ru.profileUi.changePhoto);
        await act(async () => camera.click());
        assert.ok(hero().querySelector('.profile-hero__photos'), 'Camera opens the photo editor');
        assert.equal(camera.getAttribute('aria-expanded'), 'true');
        await act(async () => hero().querySelector<HTMLButtonElement>('.profile-hero__photo-btn')!.click());
        assert.equal(hero().querySelector('.profile-hero__photos'), null, 'Photo button closes it again');

        roles = ['CLIENT', 'DRIVER'];
        name = 'Водитель Кубанычбек уулу Нурсултан Абдыкадырович';
        email = 'very.long.email.address.for.testing@sapargo-demo-company.kg';
        rating = 4.8;
        await mount();
        assert.equal(text('.profile-hero__role'), ru.profileUi.roleBadge.DRIVER);
        assert.equal(text('.profile-hero__name'), name);
        assert.equal(text('.profile-hero__email'), email);
        assert.match(text('.profile-hero__reviews'), /4\.8/);
        assert.equal(hero().querySelectorAll('.profile-hero__reviews .sg-icon').length, 1, 'No double star');

        roles = ['CLIENT'];
        rating = null;
        await mount();
        assert.equal(text('.profile-hero__role'), ru.profileUi.roleBadge.CLIENT);
        assert.match(text('.profile-hero__since'), /03\.11\.2026/);
        assert.equal(text('.profile-hero__reviews'), ru.profileUi.noReviews);
        const reviews = hero().querySelector('.profile-hero__reviews a')!.getAttribute('href')!;
        assert.ok(reviews.startsWith('/user.html?id=me') && reviews.endsWith('#reviews'), reviews);
        assert.ok(
            hero()
                .querySelector('.profile-hero__public')!
                .getAttribute('href')!
                .startsWith('/user.html?id=me'),
        );

        let open = () => {};
        gate = new Promise((resolve) => {
            open = resolve;
        });
        await mount(() => !!document.querySelector('.profile-hero__name'));
        assert.equal(text('.profile-hero__reviews'), ru.states.loading, 'Loading is not shown as no reviews');
        open();
        gate = null;
        await settle(() => !!document.querySelector('.profile-hero__since time'));
        assert.equal(text('.profile-hero__reviews'), ru.profileUi.noReviews);

        fail = true;
        await mount(() => !!document.querySelector('.profile-hero__reviews button'));
        assert.equal(text('.profile-hero__since'), ru.profileUi.sinceFailed);
        assert.ok(!text('.profile-hero__since').includes('…'), 'No endless dots after an error');
        assert.equal(text('.profile-hero__reviews'), ru.profileUi.reviewsFailed);
        assert.ok(!hero().textContent!.includes(ru.profileUi.noReviews), 'Error is not shown as no reviews');
        fail = false;
        await act(async () =>
            hero().querySelector<HTMLButtonElement>('.profile-hero__reviews button')!.click(),
        );
        await settle(() => !!document.querySelector('.profile-hero__since time'));
        assert.match(text('.profile-hero__since'), /03\.11\.2026/);
        assert.equal(text('.profile-hero__reviews'), ru.profileUi.noReviews);
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
