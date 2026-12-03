import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import HomePage, { isCurrentOffer } from '../src/pages/HomePage';
import type { FreeTransport } from '../src/types';
import ru from '../src/i18n/ru.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const hour = 60 * 60 * 1000;
const at = (offset: number) => new Date(Date.now() + offset).toISOString();
const place = (name: string) => ({ label: name, localityKey: name, localityName: name });
function transport(id: string, from: number, until: number, extra: Partial<FreeTransport> = {}) {
    return {
        id,
        publicId: `SGO${id}`,
        driver: { id: `driver-${id}`, name: `Водитель ${id}` },
        vehicle: {
            id: `car-${id}`,
            type: 'PORTER',
            brand: `Brand${id}`,
            model: 'Porter',
            color: 'WHITE',
            passengerCapacity: 2,
        },
        mode: 'ROUTE',
        from: place('Бишкек'),
        to: place('Ош'),
        area: null,
        availableFrom: at(from),
        availableUntil: at(until),
        conditions: null,
        priceUnit: 'PER_TRIP',
        price: '3000',
        status: 'OPEN',
        active: true,
        createdAt: at(-48 * hour),
        updatedAt: at(-48 * hour),
        ...extra,
    } as unknown as FreeTransport;
}

let freeTransports: FreeTransport[] = [];

export async function run() {
    const started = transport('STARTED', -2 * hour, 5 * hour);
    const upcoming = transport('UPCOMING', 3 * hour, 30 * hour);
    const expired = transport('EXPIRED', -30 * hour, -hour, { active: false });
    const booked = transport('BOOKED', -hour, 5 * hour, { status: 'BOOKED', active: false });
    assert.equal(isCurrentOffer(started), true, 'Started period that is still running counts');
    assert.equal(isCurrentOffer(upcoming), true, 'Future period counts');
    assert.equal(isCurrentOffer(expired), false, 'Finished period is excluded');
    assert.equal(isCurrentOffer(booked), false, 'Closed listing is excluded');

    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account')
            return Response.json({
                id: 'client',
                name: 'Клиент',
                language: 'ru',
                roles: ['CLIENT'],
                vehicle: null,
            });
        if (url.pathname.startsWith('/api/promotions') || url.pathname.startsWith('/api/favorites'))
            return Response.json([]);
        if (url.pathname === '/api/free-transports')
            return Response.json({
                items: freeTransports,
                page: 0,
                size: 20,
                totalElements: freeTransports.length,
            });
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
                                <MemoryRouter initialEntries={['/']}>
                                    <HomePage />
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    const section = () =>
        [...document.querySelectorAll('.dashboard-discover')].find(
            (item) => item.querySelector('h3')?.textContent === ru.dashboard.searchModes.freeTransport,
        );
    const text = () => section()?.textContent || '';
    try {
        freeTransports = [expired, started, upcoming];
        await mount();
        await settle(() => text().includes('BrandSTARTED'));
        assert.ok(!text().includes(ru.home.noOffers), 'Running listing replaces the empty state');
        assert.ok(!text().includes('BrandEXPIRED'));

        freeTransports = [expired, booked];
        await mount();
        await settle(() => text().includes(ru.home.noOffers));
        assert.ok(!text().includes('BrandBOOKED'), 'Closed listing is not shown');
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
