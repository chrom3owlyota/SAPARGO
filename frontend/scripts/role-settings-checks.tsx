import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider, useSession } from '../src/session';
import { Shell } from '../src/components/Shell';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => element.click());
}

function CurrentRole() {
    const { role } = useSession();
    return <output data-current-role={role}>{role}</output>;
}

const vehicle = {
    id: 'car',
    type: 'CAR',
    brand: 'Toyota',
    model: 'Camry',
    color: 'WHITE',
    passengerCapacity: 4,
    supportsAnimalTransport: false,
};
let account: Record<string, unknown> = {};

export async function run() {
    for (const language of [ru, kg]) {
        assert.ok(language.shell.role);
        assert.ok(language.shell.roleHint);
        assert.ok(language.shell.client);
        assert.ok(language.shell.driver);
    }
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account') return Response.json(account);
        if (url.pathname.endsWith('unread-count')) return Response.json({ count: 0 });
        return Response.json({ items: [], page: 0, size: 20, totalElements: 0 });
    };

    let root: ReturnType<typeof createRoot> | undefined;
    async function mount() {
        if (root) await act(async () => root!.unmount());
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={['/notifications.html']}>
                                    <Shell>
                                        <CurrentRole />
                                    </Shell>
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(() => !!document.querySelector('.sg-account--authenticated'));
    }
    const current = () => document.querySelector('[data-current-role]')?.getAttribute('data-current-role');
    const choice = (value: string) => document.querySelector(`[data-role-choice="${value}"]`);
    try {
        account = {
            id: 'driver-1',
            name: 'Водитель',
            email: 'driver@example.com',
            language: 'ru',
            roles: ['CLIENT', 'DRIVER'],
            vehicle,
        };
        await mount();
        assert.equal(choice('driver'), null, 'Header has no role switch');
        assert.equal(document.querySelector('.sg-header__role'), null);
        await click('.sg-header__menu');
        assert.ok(document.body.textContent?.includes(ru.shell.role), 'Settings show the role label');
        assert.ok(document.body.textContent?.includes(ru.shell.roleHint));
        assert.equal(choice('client')?.getAttribute('aria-pressed'), 'true', 'Client is active by default');
        assert.equal(current(), 'client');

        await click('[data-role-choice="driver"]');
        assert.equal(current(), 'driver');
        assert.equal(choice('driver')?.getAttribute('aria-pressed'), 'true');
        assert.equal(choice('client')?.getAttribute('aria-pressed'), 'false');
        assert.equal(document.documentElement.dataset.role, 'driver');

        await mount();
        assert.equal(current(), 'driver', 'Driver mode survives reload');
        await click('.sg-header__menu');
        assert.equal(choice('driver')?.getAttribute('aria-pressed'), 'true');
        await click('[data-role-choice="client"]');
        assert.equal(current(), 'client', 'User can switch back to client');

        await mount();
        assert.equal(current(), 'client');

        account = { ...account, id: 'client-1', roles: ['CLIENT'], vehicle: null };
        await mount();
        await click('.sg-header__menu');
        assert.equal(choice('driver'), null, 'No switch without a vehicle');
        assert.ok(document.body.textContent?.includes(ru.shell.becomeDriver));

        account = { ...account, id: 'admin-1', roles: ['ADMIN'], vehicle };
        await mount();
        await click('.sg-header__menu');
        assert.equal(choice('driver'), null, 'Administrators keep the client view');

        localStorage.setItem('sapargo.role.driver-2', 'driver');
        account = { ...account, id: 'driver-2', roles: ['CLIENT', 'DRIVER'], vehicle: null };
        await mount();
        assert.equal(current(), 'client', 'Removing the vehicle returns to client mode');
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
