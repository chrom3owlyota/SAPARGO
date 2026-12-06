import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { OfferActions } from '../src/publications/OfferActions';
import { orderStatus } from '../src/publications/orderStatus';
import type { Cargo, Parcel, Ride, Trip } from '../src/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';
import en from '../src/i18n/en.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const place = (label: string) => ({ label, localityKey: label, localityName: label });
const ride = {
    id: 'ride-1',
    publicId: 'SGO7095SXBC',
    passenger: { id: 'client', name: 'Клиент 1' },
    from: place('Кант'),
    to: place('Токмок'),
    departureAt: '2026-12-01T09:05:00Z',
    passengers: 1,
    baggage: false,
    desiredPrice: '300',
    comment: null,
    contactMethod: 'CHAT',
    status: 'OPEN',
    active: true,
} as unknown as Ride;
const parcel = {
    id: 'parcel-1',
    publicId: 'SGO0000002',
    sender: { id: 'client', name: 'Клиент 1' },
    from: place('Бишкек'),
    to: place('Ош'),
    date: '2026-12-01',
    budget: '500',
    status: 'OPEN',
    active: true,
} as unknown as Parcel;
const cargo = {
    id: 'cargo-1',
    publicId: 'SGO0000003',
    client: { id: 'client', name: 'Клиент 1' },
    from: place('Бишкек'),
    to: place('Ош'),
    departureAt: '2026-12-01T09:00:00Z',
    vehicleType: 'PORTER',
    cargoType: 'Мебель',
    budget: '5000',
    status: 'OPEN',
    acceptingOffers: true,
} as unknown as Cargo;

export async function run() {
    for (const language of [ru, kg, en]) {
        assert.ok(language.status.ride.EXPIRED);
        assert.ok(language.status.parcelOrder.EXPIRED);
        assert.ok(language.status.cargo.EXPIRED);
    }
    assert.equal(orderStatus(ride), 'OPEN');
    assert.equal(orderStatus({ ...ride, active: false }), 'EXPIRED');
    assert.equal(orderStatus({ ...ride, status: 'CANCELLED', active: false }), 'CANCELLED');
    assert.equal(orderStatus({ ...parcel, active: false }), 'EXPIRED');
    assert.equal(orderStatus({ ...cargo, acceptingOffers: false }), 'EXPIRED');
    assert.equal(orderStatus({ ...cargo, status: 'DRIVER_SELECTED', acceptingOffers: false }), 'DRIVER_SELECTED');
    assert.equal(orderStatus({ driver: { id: 'd' }, status: 'PUBLISHED' } as unknown as Trip), 'PUBLISHED');

    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account')
            return Response.json({ id: 'client', name: 'Клиент 1', language: 'ru', roles: ['CLIENT'], vehicle: null });
        return Response.json({ items: [], page: 0, size: 50, totalElements: 0 });
    };

    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(type: 'ride' | 'parcel' | 'cargo', item: Ride | Parcel | Cargo) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={[`/details.html?type=${type}&id=${item.id}`]}>
                                <OfferActions type={type} item={item} />
                            </MemoryRouter>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(() => !!document.querySelector('.sg-status'));
    }
    const statuses = () => [...document.querySelectorAll('.sg-status')].map((element) => element.textContent);
    const button = (label: string) =>
        [...document.querySelectorAll('button')].find((element) => element.textContent === label);

    try {
        await mount('ride', ride);
        assert.ok(statuses().includes(ru.status.ride.OPEN), 'Active request is looking for a driver');
        assert.ok(button(ru.rideOffers.cancel), 'Active request can be cancelled');

        await mount('ride', { ...ride, active: false });
        assert.ok(statuses().includes(ru.status.ride.EXPIRED), 'Expired request shows that its time is over');
        assert.ok(!statuses().includes(ru.status.ride.OPEN), 'Expired request is not looking for a driver');
        assert.equal(button(ru.rideOffers.cancel), undefined, 'Expired request offers no cancellation');

        await mount('ride', { ...ride, status: 'DRIVER_SELECTED', active: false });
        assert.ok(statuses().includes(ru.status.ride.DRIVER_SELECTED));
        assert.ok(button(ru.rideOffers.cancel), 'Request with a selected driver can still be cancelled');

        await mount('parcel', { ...parcel, active: false });
        assert.ok(statuses().includes(ru.status.parcelOrder.EXPIRED));
        assert.equal(button(ru.details.parcelOrder.cancel), undefined);

        await mount('cargo', { ...cargo, acceptingOffers: false });
        assert.ok(statuses().includes(ru.status.cargo.EXPIRED));
        assert.equal(button(ru.details.cargo.cancelTransport), undefined);
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}