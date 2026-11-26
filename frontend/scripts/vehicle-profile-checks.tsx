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

let supports = false;
let photos: { id: string; url: string; createdAt: string }[] = [];

export async function run() {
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
                    licensePlate: '01KG123ABC',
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
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}