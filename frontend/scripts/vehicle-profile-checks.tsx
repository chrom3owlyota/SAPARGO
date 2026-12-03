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
import { formatPlate, formatPlateInput, normalizePlate, plateError } from '../src/components/licensePlate';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

let supports = false;
let plate = '01KG123ABC';
let photos: { id: string; url: string; createdAt: string }[] = [];

const rules = { regions: ['01', '02', '08', '11'], legacyRegions: ['B', 'O'] };

function checkPlateRules() {
    assert.equal(normalizePlate(' 01-123 abc '), '01123ABC');
    assert.equal(normalizePlate('01.123.кем'), '01123KEM');
    assert.equal(formatPlateInput('01123abc'), '01 123 ABC');
    assert.equal(formatPlateInput('01-123-ABC'), '01 123 ABC');
    assert.equal(formatPlateInput('0112'), '01 12');
    assert.equal(formatPlateInput('в1234ав'), 'B 1234 AB');
    assert.equal(formatPlateInput('01123AB'), '01 123 AB');
    assert.equal(formatPlate('01123ABC'), '01 123 ABC');
    assert.equal(formatPlate('DEMO001'), 'DEMO001', 'Legacy values are shown as stored');
    assert.equal(plateError('01 123 ABC', rules), null);
    assert.equal(plateError('01 123 AB', rules), null);
    assert.equal(plateError('B 1234 AB', rules), null);
    assert.equal(plateError('01123абв', rules), 'license_plate_format');
    assert.equal(plateError('99 123 ABC', rules), 'license_plate_region');
    assert.equal(plateError('Q 1234 AB', rules), 'license_plate_region');
    assert.equal(plateError('01 123 AB#', rules), 'license_plate_format');
    assert.equal(plateError('01 12 ABC', rules), 'license_plate_format');
    assert.equal(plateError('01 123 ABCD', rules), 'license_plate_format');
    assert.equal(plateError('  ', rules), 'required');
    for (const messages of [ru, kg]) {
        for (const key of ['license_plate_format', 'license_plate_region', 'license_plate_taken'] as const)
            assert.ok(messages.fieldErrors[key], key);
        assert.equal(messages.vehicle.placeholders.licensePlate, '01 123 ABC');
    }
}

async function type(input: HTMLInputElement, value: string) {
    const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(input), 'value')!.set!;
    await act(async () => {
        setter.call(input, value);
        input.dispatchEvent(new Event('input', { bubbles: true }));
    });
}

export async function run() {
    checkPlateRules();
    assert.ok(ru.profileUi.vehicleAnimalUnsupported);
    assert.ok(kg.profileUi.vehicleAnimalUnsupported);
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        const path = url.pathname;
        if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (path === '/api/account')
            return Response.json({
                id: 'driver',
                name: 'Водитель',
                email: 'driver@mail.com',
                phone: '+996700000000',
                language: 'ru',
                roles: ['CLIENT', 'DRIVER'],
                vehicle: {
                    id: 'car',
                    type: 'PORTER',
                    brand: 'Hyundai',
                    model: 'Porter',
                    color: 'белый',
                    licensePlate: plate,
                    passengerCapacity: 2,
                    loadCapacityKg: 1000,
                    supportsAnimalTransport: supports,
                },
            });
        if (path === '/api/photos')
            return Response.json(url.searchParams.get('ownerType') === 'VEHICLE' ? photos : []);
        if (path === '/api/users/driver') return Response.json({ rating: null, reviewsCount: 0 });
        if (path === '/api/auth/rules') return Response.json({});
        if (path === '/api/phone-countries') return Response.json([]);
        if (path === '/api/license-plates/rules')
            return Response.json({ regions: ['01', '02', '08', '11'], legacyRegions: ['B', 'O'] });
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
        await settle(() => !!document.querySelector('#vehicle-view'));
    }
    const view = () => document.querySelector('#vehicle-view')!;
    const text = () => view().textContent || '';
    try {
        supports = false;
        photos = [];
        await mount();
        assert.ok(view().querySelector('.profile-vehicle__art'), 'Default picture without photo');
        assert.equal(view().querySelector('.profile-vehicle__photo'), null);
        assert.ok(text().includes(ru.profileUi.vehicleAnimalUnsupported));
        assert.ok(!text().includes(ru.vehicle.supportsAnimals), 'No claim that the car is equipped');
        assert.ok(!text().includes(ru.profileUi.vehicleAnimalSuitable));
        assert.ok(view().querySelector('button'), 'Editing is still available');

        supports = true;
        photos = [{ id: 'photo-1', url: '/uploads/car.jpg', createdAt: '2026-11-26T09:00:00Z' }];
        await mount();
        await settle(() => !!view().querySelector('.profile-vehicle__photo'));
        assert.ok(
            view()
                .querySelector('.profile-vehicle__photo')!
                .getAttribute('src')!
                .startsWith('/uploads/car.jpg'),
        );
        assert.equal(view().querySelector('.profile-vehicle__art'), null);
        assert.ok(text().includes(ru.profileUi.vehicleAnimalSuitable));
        assert.ok(!text().includes(ru.profileUi.vehicleAnimalUnsupported));

        plate = '01123ABC';
        await mount();
        assert.ok(text().includes('01 123 ABC'), 'Stored plate is shown with spaces');
        await act(async () => view().querySelector<HTMLButtonElement>('button')!.click());
        await settle(() => !!document.querySelector('#vehicle-licensePlate'));
        const input = document.querySelector<HTMLInputElement>('#vehicle-licensePlate')!;
        assert.equal(input.value, '01 123 ABC');
        assert.equal(input.placeholder, '01 123 ABC');
        await type(input, '08-777-кем');
        assert.equal(input.value, '08 777 KEM', 'Pasted value is normalized and spaced');
        const submit = async () =>
            act(async () => {
                document
                    .querySelector<HTMLFormElement>('#vehicle-form')!
                    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
            });
        const error = () => document.querySelector('#vehicle-licensePlate-error')?.textContent;
        await type(input, '99 123 ABC');
        await submit();
        assert.equal(error(), ru.fieldErrors.license_plate_region);
        await type(input, '01 12 AB');
        await submit();
        assert.equal(error(), ru.fieldErrors.license_plate_format);
        await type(input, '01 123 ABC');
        await submit();
        assert.equal(error(), undefined);

        plate = 'DEMO001';
        await mount();
        await act(async () => view().querySelector<HTMLButtonElement>('button')!.click());
        await settle(() => !!document.querySelector('#vehicle-licensePlate'));
        assert.equal(document.querySelector<HTMLInputElement>('#vehicle-licensePlate')!.value, 'DEMO001');
        await submit();
        assert.equal(error(), undefined, 'An unchanged legacy plate does not block saving');
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
