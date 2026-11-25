import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import PublicProfilePage from '../src/pages/PublicProfilePage';
import { PersonLink } from '../src/publications/actions';
import { publicProfileLink, profileReturnPath } from '../src/navigation/profileReturn';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), 'Expected UI state did not appear');
}

export async function run() {
    const chat = '/messages.html?type=PASSENGER&id=9a53207c-100e-5684-9643-d84ca34114fb';
    for (const value of [
        null,
        {},
        'https://example.com',
        '//example.com',
        '/\\example.com',
        '/login.html?next=/details.html',
        '/user.html?id=1',
        '/messages.html?type=trip&id=1',
        '/favorites.html\n',
    ])
        assert.equal(profileReturnPath(value), null, String(value));
    assert.equal(profileReturnPath(chat), chat);
    assert.equal(profileReturnPath('/admin.html?tab=promotions'), '/admin.html?tab=promotions');
    assert.equal(
        profileReturnPath('/details.html?type=trip&id=1&returnTo=%2F%3Fview%3Dsearch'),
        '/details.html?type=trip&id=1&returnTo=%2F%3Fview%3Dsearch',
    );
    assert.equal(profileReturnPath('/index.html?view=search'), '/?view=search');
    assert.equal(publicProfileLink('u1', 'https://example.com'), '/user.html?id=u1');
    assert.equal(
        publicProfileLink('u1', chat, '#reviews'),
        `/user.html?id=u1&returnTo=${encodeURIComponent(chat)}#reviews`,
    );

    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/account')
            data = { id: 'me', name: 'Я', language: 'ru', roles: ['CLIENT'], vehicle: null };
        else if (url.pathname === '/api/users/u1')
            data = {
                id: 'u1',
                name: 'Водитель',
                registeredAt: '2026-01-01T00:00:00Z',
                vehicle: null,
                completedTransports: 0,
                rating: null,
                reviewsCount: 0,
            };
        else if (url.pathname === '/api/users/u1/reviews')
            data = { items: [], page: 0, size: 10, totalElements: 0, rating: { average: null, count: 0 } };
        else throw new Error(`Unexpected request ${url}`);
        return Response.json(data);
    };

    let root: ReturnType<typeof createRoot> | undefined;
    async function mount(entry: string) {
        if (root) await act(async () => root!.unmount());
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={[entry]}>
                                <Routes>
                                    <Route path="/user.html" element={<PublicProfilePage />} />
                                    <Route
                                        path="/details.html"
                                        element={<PersonLink person={{ id: 'u1', name: 'Водитель' }} />}
                                    />
                                </Routes>
                            </MemoryRouter>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    const back = '.public-profile__back';
    try {
        await mount('/details.html?type=trip&id=1');
        await settle(() => !!document.querySelector('a.details-person'));
        assert.equal(
            document.querySelector('a.details-person')!.getAttribute('href'),
            '/user.html?id=u1&returnTo=%2Fdetails.html%3Ftype%3Dtrip%26id%3D1',
        );

        await mount(publicProfileLink('u1', chat));
        await settle(() => !!document.querySelector(back));
        assert.equal(document.querySelector(back)!.getAttribute('href'), chat);
        assert.equal(document.querySelector(back)!.textContent, 'Назад');

        await mount('/user.html?id=u1&returnTo=%2Fdetails.html%3Ftype%3Dtrip%26id%3D1');
        await settle(() => !!document.querySelector(back));
        assert.equal(document.querySelector(back)!.getAttribute('href'), '/details.html?type=trip&id=1');

        await mount('/user.html?id=u1');
        await settle(() => !!document.querySelector(back));
        assert.equal(document.querySelector(back)!.getAttribute('href'), '/?view=search');
        assert.equal(document.querySelector(back)!.textContent, 'Поиск');

        await mount('/user.html?id=u1&returnTo=https%3A%2F%2Fexample.com');
        await settle(() => !!document.querySelector(back));
        assert.equal(document.querySelector(back)!.getAttribute('href'), '/?view=search');
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
