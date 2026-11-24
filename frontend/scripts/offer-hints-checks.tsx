import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { OfferActions } from '../src/publications/OfferActions';
import type { Cargo, Offer } from '../src/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const place = (label: string) => ({ label, localityKey: label, localityName: label });
const vehicle = {
    id: 'car',
    type: 'PORTER',
    brand: 'Hyundai',
    model: 'Porter',
    color: 'WHITE',
    passengerCapacity: 2,
    supportsAnimalTransport: false,
};
const cargo = {
    id: 'cargo-1',
    publicId: 'SGO000001',
    client: { id: 'client', name: 'Клиент' },
    from: place('Бишкек'),
    to: place('Ош'),
    departureAt: '2099-12-01T09:00:00Z',
    vehicleType: 'PORTER',
    cargoType: 'Мебель',
    weightKg: '500',
    dimensions: null,
    budget: '5000',
    comment: null,
    loaders: 0,
    status: 'OPEN',
    acceptingOffers: true,
    active: true,
} as unknown as Cargo;
const offer: Offer = {
    id: 'offer-1',
    cargoRequestId: 'cargo-1',
    driver: { id: 'driver', name: 'Водитель' },
    vehicle: vehicle as Offer['vehicle'],
    price: '4500',
    comment: null,
    status: 'PENDING',
    createdAt: '2026-11-24T09:00:00Z',
    updatedAt: '2026-11-24T09:00:00Z',
};

let account: Record<string, unknown> = {};
let offers: Offer[] = [];

export async function run() {
    assert.ok(ru.details.offers.emptyDriver);
    assert.ok(kg.details.offers.emptyDriver);
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/account') data = account;
        else if (
            url.pathname === '/api/cargo-requests/cargo-1/offers' ||
            url.pathname === '/api/my/cargo-offers'
        )
            data = { items: offers, page: 0, size: 50, totalElements: offers.length };
        else if (url.pathname === '/api/phone-countries') data = [];
        else data = { items: [], page: 0, size: 50, totalElements: 0 };
        return Response.json(data);
    };

    let root: ReturnType<typeof createRoot> | undefined;
    async function mount(item: Cargo) {
        if (root) await act(async () => root!.unmount());
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={['/details.html?type=cargo&id=cargo-1']}>
                                <OfferActions type="cargo" item={item} />
                            </MemoryRouter>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(() =>
            [...document.querySelectorAll('.details-panel__title')].some(
                (title) =>
                    title.textContent?.startsWith('Предложения водителей') ||
                    title.textContent === ru.details.offers.driverTitle,
            ),
        );
    }
    const text = () => document.body.textContent || '';
    const owner = ru.details.offers.empty;
    const driver = ru.details.offers.emptyDriver;
    const driverAccount = (type: string) => ({
        id: 'driver',
        name: 'Водитель',
        language: 'ru',
        roles: ['CLIENT', 'DRIVER'],
        phone: '+996700000000',
        vehicle: { ...vehicle, type },
    });
    try {
        account = { id: 'client', name: 'Клиент', language: 'ru', roles: ['CLIENT'], vehicle: null };
        offers = [];
        await mount(cargo);
        assert.ok(text().includes(owner), 'Owner sees where offers will appear');
        assert.ok(!text().includes(driver));

        await mount({ ...cargo, status: 'CANCELLED', acceptingOffers: false } as Cargo);
        assert.ok(text().includes(ru.details.offers.emptyClosed), 'Owner of closed request');
        assert.ok(!text().includes(owner));

        localStorage.setItem('sapargo.role.driver', 'driver');
        account = driverAccount('PORTER');
        await mount(cargo);
        assert.ok(text().includes(driver), 'Suitable driver is invited to send a price');
        assert.ok(!text().includes(owner), 'Driver must not see the owner hint');
        assert.ok(text().includes(ru.details.offers.send));

        await mount({ ...cargo, status: 'CANCELLED', acceptingOffers: false } as Cargo);
        assert.ok(!text().includes(driver), 'Closed request has no invitation');
        assert.ok(!text().includes(owner));
        assert.ok(!text().includes(ru.details.offers.send));

        account = driverAccount('TRUCK');
        await mount(cargo);
        assert.ok(text().includes(ru.details.offers.typeMismatch), 'Unsuitable vehicle sees the reason');
        assert.ok(!text().includes(driver));
        assert.ok(!text().includes(ru.details.offers.send));

        account = driverAccount('PORTER');
        offers = [offer];
        await mount(cargo);
        assert.ok(!text().includes(driver), 'Hint disappears after sending');
        assert.ok(!text().includes(owner));
        assert.ok(text().includes(ru.status.offer.PENDING), 'Offer status is shown');
        assert.ok(text().includes(ru.details.offers.withdraw));
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}