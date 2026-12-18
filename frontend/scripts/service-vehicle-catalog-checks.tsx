import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import AdminPage from '../src/pages/AdminPage';
import {
    cargoVehicle,
    useCatalogLabel,
    useCatalogOptions,
    type CatalogUsage,
} from '../src/components/Catalog';
import { collectPublication, newDraft } from '../src/publications/draft';
import type { Account } from '../src/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const vehicleTypes = [
    {
        code: 'CAR',
        nameRu: 'Легковой автомобиль',
        nameKy: 'Жеңил унаа',
        active: true,
        appliesTo: ['PASSENGER'],
    },
    { code: 'TAXI', nameRu: 'Такси', nameKy: 'Такси', active: true, appliesTo: ['PASSENGER'] },
    { code: 'PORTER', nameRu: 'Porter', nameKy: 'Портер', active: true, appliesTo: ['CARGO'] },
    { code: 'CRANE', nameRu: 'Автокран', nameKy: 'Автокран', active: true, appliesTo: ['CARGO'] },
    { code: 'OLD_VAN', nameRu: 'Старый фургон', nameKy: 'Эски фургон', active: false, appliesTo: ['CARGO'] },
];
const serviceCategories = [
    { code: 'MOVING', nameRu: 'Переезд', nameKy: 'Көчүү', active: true, appliesTo: ['CARGO'] },
    { code: 'HERD', nameRu: 'Перегон скота', nameKy: 'Мал айдоо', active: true, appliesTo: ['ANIMALS'] },
];
const adminItems = [
    {
        id: 'crane',
        kind: 'VEHICLE_TYPE',
        code: 'CRANE',
        nameRu: 'Автокран',
        nameKy: 'Автокран',
        active: true,
        system: false,
        editable: true,
        sortOrder: 95,
        appliesTo: ['CARGO'],
        usageCount: 3,
        deletable: false,
        updatedAt: '2026-12-02T10:00:00+06:00',
        updatedBy: null,
    },
];
const admin = {
    id: 'admin',
    name: 'Администратор',
    email: 'admin@example.test',
    phone: null,
    language: 'ru',
    roles: ['CLIENT', 'ADMIN'],
    vehicle: null,
} as unknown as Account;
const posts: unknown[] = [];
let accountLanguage = 'ru';

function Options({
    kind,
    usage,
    keep,
}: {
    kind: 'VEHICLE_TYPE' | 'SERVICE_CATEGORY';
    usage?: CatalogUsage;
    keep?: string;
}) {
    const { options } = useCatalogOptions(kind, usage, keep);
    const label = useCatalogLabel(kind);
    return (
        <output data-kind={kind} data-usage={usage ?? 'ALL'}>
            {options.map((option) => option.value).join(',')}|{label('OLD_VAN')}
        </output>
    );
}

export async function run() {
    for (const dictionary of [ru, kg]) {
        assert.ok(dictionary.admin.kinds.SERVICE_CATEGORY);
        for (const usage of ['PASSENGER', 'CARGO', 'ANIMALS'] as const)
            assert.ok(dictionary.catalogs.usages[usage]);
        assert.ok(dictionary.fields.serviceCategory);
        assert.ok(dictionary.errors.catalog_applicability_locked);
    }
    globalThis.fetch = async (input, init) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account') return Response.json({ ...admin, language: accountLanguage });
        if (url.pathname === '/api/catalog')
            return Response.json(
                url.searchParams.get('kind') === 'VEHICLE_TYPE' ? vehicleTypes : serviceCategories,
            );
        if (url.pathname === '/api/admin/catalog' && init?.method === 'POST') {
            posts.push(JSON.parse(String(init.body)));
            return Response.json(adminItems[0]);
        }
        if (url.pathname === '/api/admin/catalog') return Response.json(adminItems);
        if (url.pathname.endsWith('unread-count')) return Response.json({ count: 0 });
        return Response.json({ items: [], page: 0, size: 20, totalElements: 0 });
    };
    let root: ReturnType<typeof createRoot> | undefined;
    async function mount(content: React.ReactNode, path = '/') {
        if (root) await act(async () => root!.unmount());
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client}>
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
    const output = (kind: string, usage: string) =>
        document.querySelector(`[data-kind="${kind}"][data-usage="${usage}"]`)?.textContent || '';
    try {
        await mount(
            <>
                <Options kind="VEHICLE_TYPE" usage="PASSENGER" />
                <Options kind="VEHICLE_TYPE" usage="CARGO" />
                <Options kind="VEHICLE_TYPE" usage="ANIMALS" keep="OLD_VAN" />
                <Options kind="SERVICE_CATEGORY" usage="CARGO" />
            </>,
        );
        await settle(() => output('VEHICLE_TYPE', 'CARGO').startsWith('PORTER'));
        assert.equal(output('VEHICLE_TYPE', 'PASSENGER'), 'CAR,TAXI|Старый фургон');
        assert.equal(
            output('VEHICLE_TYPE', 'CARGO'),
            'PORTER,CRANE|Старый фургон',
            'Disabled type is hidden',
        );
        assert.equal(
            output('VEHICLE_TYPE', 'ANIMALS'),
            'OLD_VAN|Старый фургон',
            'Saved disabled value stays',
        );
        assert.equal(output('SERVICE_CATEGORY', 'CARGO'), 'MOVING|OLD_VAN');
        assert.equal(cargoVehicle('CRANE'), true, 'New cargo-only type is a cargo vehicle');
        assert.equal(cargoVehicle('TAXI'), false);

        const draft = {
            ...newDraft(),
            from: {
                text: 'A',
                place: { label: 'A', localityKey: 'a', localityName: 'A', latitude: 1, longitude: 1 },
            },
            to: {
                text: 'B',
                place: { label: 'B', localityKey: 'b', localityName: 'B', latitude: 2, longitude: 2 },
            },
            date: '2099-01-02',
            time: '10:00',
            vehicleType: 'CRANE',
            serviceCategory: 'MOVING',
            cargoType: 'Мебель',
            weightKg: '100',
            budget: '2000',
            lengthCm: '100',
            widthCm: '100',
            heightCm: '100',
            sizeChanged: true,
        };
        const collected = collectPublication('cargo', draft, admin);
        assert.equal(collected.body.vehicleType, 'CRANE');
        assert.equal(collected.body.serviceCategory, 'MOVING');
        assert.equal(
            collectPublication('cargo', { ...draft, serviceCategory: '' }, admin).body.serviceCategory,
            null,
        );

        accountLanguage = 'ky';
        await mount(<Options kind="VEHICLE_TYPE" usage="CARGO" />);
        await settle(() => output('VEHICLE_TYPE', 'CARGO').endsWith('Эски фургон'));
        accountLanguage = 'ru';

        await mount(<AdminPage />, '/admin.html?tab=catalog&kind=VEHICLE_TYPE&id=crane');
        await settle(() => document.body.textContent!.includes(ru.catalogs.appliesTo));
        assert.ok(
            document.body.textContent!.includes(`${ru.catalogs.appliesTo}: ${ru.catalogs.usages.CARGO}`),
        );
        const add = [...document.querySelectorAll('button')].find(
            (button) => button.textContent === ru.catalogs.add,
        );
        assert.ok(add, 'Vehicle types can be added');
        await act(async () => add!.click());
        const checkboxes = () => [...document.querySelectorAll<HTMLInputElement>('input[name="appliesTo"]')];
        assert.deepEqual(
            checkboxes().map((box) => [box.value, box.checked]),
            [
                ['PASSENGER', true],
                ['CARGO', false],
                ['ANIMALS', false],
            ],
        );
        const type = (id: string, value: string) => {
            const input = document.getElementById(id) as HTMLInputElement;
            const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')!.set!;
            setter.call(input, value);
            input.dispatchEvent(new window.Event('input', { bubbles: true }));
        };
        await act(async () => {
            type('catalog-code', 'tow_truck');
            type('catalog-nameRu', 'Эвакуатор');
            type('catalog-nameKy', 'Эвакуатор');
        });
        assert.equal(
            (document.getElementById('catalog-maxPassengers') as HTMLInputElement).value,
            '8',
            'Passenger vehicle type starts with the general passenger limit',
        );
        await act(async () => type('catalog-maxPassengers', '9'));
        await act(async () => {
            document.querySelector<HTMLFormElement>('.admin-settings-form')!.requestSubmit();
        });
        assert.ok(document.getElementById('catalog-maxPassengers-error'), 'Limit above 8 is rejected');
        assert.equal(posts.length, 0);
        await act(async () => type('catalog-maxPassengers', '4'));
        await act(async () => checkboxes()[0].click());
        assert.equal(document.getElementById('catalog-maxPassengers'), null, 'Cargo-only type has no limit');
        await act(async () => checkboxes()[1].click());
        await act(async () => {
            document.querySelector<HTMLFormElement>('.admin-settings-form')!.requestSubmit();
        });
        await settle(() => posts.length === 1);
        assert.deepEqual(posts[0], {
            kind: 'VEHICLE_TYPE',
            code: 'TOW_TRUCK',
            nameRu: 'Эвакуатор',
            nameKy: 'Эвакуатор',
            sortOrder: 0,
            active: true,
            appliesTo: ['CARGO'],
        });

        const edit = [...document.querySelectorAll('button')].find(
            (button) => button.textContent === ru.adminSettings.edit,
        );
        await act(async () => edit!.click());
        assert.ok(
            checkboxes().every((box) => box.disabled),
            'Used value keeps its applicability',
        );
        assert.ok(document.body.textContent!.includes(ru.catalogs.appliesToLocked));
    } finally {
        if (root) await act(async () => root!.unmount());
    }
}
