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
const posted: string[] = [];
const offerBodies: Record<string, unknown>[] = [];

export async function run() {
    assert.ok(ru.details.offers.emptyDriver);
    assert.ok(kg.details.offers.emptyDriver);
    for (const language of [ru, kg]) {
        assert.ok(language.details.offers.reject);
        assert.ok(language.details.offers.rejectConfirm);
        assert.ok(language.details.offers.rejectNote);
        assert.ok(language.details.offers.rejectedHint);
        assert.ok(language.status.offer.REJECTED);
        assert.ok(language.status.parcelOffer.REJECTED);
        assert.ok(language.notifications.types.OFFER_REJECTED);
        assert.ok(language.errors.offer_rejected);
    }
    globalThis.fetch = async (input, init) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (init?.method === 'POST' && url.pathname.endsWith('/reject')) {
            posted.push(url.pathname);
            offers = offers.map((entry) =>
                url.pathname === `/api/cargo-offers/${entry.id}/reject`
                    ? { ...entry, status: 'REJECTED' }
                    : entry,
            );
            return Response.json(offers.find((entry) => url.pathname.includes(entry.id)));
        }
        if (init?.method === 'POST' && url.pathname === '/api/cargo-requests/cargo-1/offers') {
            offerBodies.push(JSON.parse(String(init.body)));
            return Response.json({ ...offer, id: 'offer-new', price: '350' });
        }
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

        // The driver's price uses the same input with "-" and "+" buttons as publication creation.
        const price = document.querySelector<HTMLInputElement>('input[name="price"]')!;
        const control = price.closest('.publication-creation__price-control')!;
        const lower = control.querySelector<HTMLButtonElement>('button:first-child')!;
        const higher = control.querySelector<HTMLButtonElement>('button:last-child')!;
        const type = async (value: string) => {
            const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')!.set!;
            await act(async () => {
                setter.call(price, value);
                price.dispatchEvent(new Event('input', { bubbles: true }));
            });
        };
        assert.equal(price.type, 'text');
        assert.ok(lower.disabled, 'Empty price cannot go below zero');
        assert.equal(document.querySelector('form input[type="checkbox"]'), null);
        await type('300');
        await act(async () => higher.click());
        assert.equal(price.value, '350', 'Plus adds 50');
        await act(async () => lower.click());
        await act(async () => lower.click());
        assert.equal(price.value, '250', 'Minus removes 50');
        await type('0');
        assert.ok(lower.disabled);
        await type('abc');
        assert.ok(lower.disabled && higher.disabled, 'Invalid text disables the buttons');
        const submit = () => document.querySelector<HTMLButtonElement>('form > button:last-child')!;
        for (const invalid of ['abc', '0', '1500,50', '0.5', '300001']) {
            await type(invalid);
            await act(async () => submit().click());
            assert.equal(offerBodies.length, 0);
        }
        assert.ok(document.querySelector(`[id="${price.id}-error"]`), 'Invalid price is reported');
        assert.equal(offerBodies.length, 0);
        await type('350');
        await act(async () => submit().click());
        await settle(() => offerBodies.length === 1);
        assert.equal(offerBodies[0].price, '350', 'Price is sent as a plain amount');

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

        const buttons = (label: string) =>
            [...document.querySelectorAll('button')].filter((button) => button.textContent === label);
        localStorage.removeItem('sapargo.role.driver');
        account = { id: 'client', name: 'Клиент', language: 'ru', roles: ['CLIENT'], vehicle: null };
        const second = { ...offer, id: 'offer-2', driver: { id: 'driver-2', name: 'Второй' }, price: '4800' };
        offers = [offer, second];
        await mount(cargo);
        assert.equal(buttons(ru.details.offers.accept).length, 2, 'Each pending offer can be chosen');
        assert.equal(buttons(ru.details.offers.reject).length, 2, 'Each pending offer can be rejected');
        await act(async () => buttons(ru.details.offers.reject)[0].click());
        assert.ok(text().includes(ru.details.offers.rejectConfirm), 'Rejection asks for confirmation');
        assert.ok(
            text().includes(ru.details.offers.rejectNote),
            'Confirmation explains the request stays open',
        );
        await act(async () => buttons(ru.common.yes)[0].click());
        await settle(() => text().includes(ru.status.offer.REJECTED));
        assert.deepEqual(posted, ['/api/cargo-offers/offer-1/reject']);
        assert.equal(buttons(ru.details.offers.reject).length, 1, 'Rejected offer has no actions');
        assert.equal(buttons(ru.details.offers.accept).length, 1, 'Other offer can still be chosen');
        assert.ok(text().includes(ru.status.offer.PENDING));

        await mount({ ...cargo, status: 'DRIVER_SELECTED', acceptingOffers: false } as Cargo);
        assert.equal(buttons(ru.details.offers.reject).length, 0, 'Closed request cannot reject offers');

        localStorage.setItem('sapargo.role.driver', 'driver');
        account = driverAccount('PORTER');
        offers = [{ ...offer, status: 'REJECTED' }];
        await mount(cargo);
        assert.ok(text().includes(ru.status.offer.REJECTED), 'Driver sees the rejected status');
        assert.ok(text().includes(ru.details.offers.rejectedHint));
        assert.ok(!text().includes(ru.details.offers.send), 'Rejected driver cannot send a new offer');
        assert.ok(!text().includes(ru.details.offers.withdraw));
        assert.equal(buttons(ru.details.offers.reject).length, 0, 'Driver cannot reject offers');
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
