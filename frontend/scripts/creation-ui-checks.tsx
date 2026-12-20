import { ActionForm } from '../src/publications/actions';
import FreeTransportDetails from '../src/free-transport/Details';
import {
    blankSize,
    collectSize,
    dimensionsFrom,
    dimensionLabel,
    shiftDecimal,
} from '../src/publications/itemSize';
import { collectPublication, draftFromPublication } from '../src/publications/draft';
import assert from 'node:assert/strict';
import { act, type ReactNode } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Link, MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider, translate } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Shell } from '../src/components/Shell';
import CreatePage from '../src/pages/CreatePage';
import { addDays } from '../src/components/DateInput';
import { today } from '../src/components/ui';
import { creationPath } from '../src/navigation/creationReturn';
import { newDraft, type PublicationDraft } from '../src/publications/draft';
import type { Account, Cargo, FreeTransport, FreeTransportRequest, PublicationType } from '../src/types';

// Label text as a screen reader reads it: hidden parts are skipped.
function accessibleText(element: Element): string {
    return [...element.childNodes]
        .map((node) => {
            if (node.nodeType === 3) return node.textContent ?? '';
            const child = node as Element;
            return node.nodeType === 1 && child.getAttribute('aria-hidden') !== 'true'
                ? accessibleText(child)
                : '';
        })
        .join('')
        .replace(/\s+/g, ' ')
        .trim();
}

const from = {
    label: 'Бишкек',
    localityName: 'Бишкек',
    localityKey: 'bishkek',
    latitude: 42.87,
    longitude: 74.59,
};
const to = {
    label: 'Чолпон-Ата',
    localityName: 'Чолпон-Ата',
    localityKey: 'cholpon-ata',
    latitude: 42.65,
    longitude: 77.08,
};
const account: Account = {
    id: 'creation-driver',
    name: 'Водитель',
    email: 'test@example.invalid',
    phone: '+996777777773',
    language: 'ru',
    roles: ['CLIENT', 'DRIVER'],
    vehicle: {
        id: 'vehicle',
        type: 'CAR',
        brand: 'Mercedes',
        model: 'E-Class w212',
        color: 'WHITE',
        passengerCapacity: 4,
        bodyType: null,
        loadCapacityKg: null,
    },
};
const valid = (): PublicationDraft => ({
    ...newDraft(),
    from: { text: from.label, place: from },
    to: { text: to.label, place: to },
    date: addDays(today(), 1),
    time: '08:00',
    offeredSeats: '3',
    pricePerPassenger: '700',
    contactMethod: 'CALL',
});
let path = '',
    root: Root | undefined,
    client: QueryClient;
let currentAccount = account;
let posts: Record<string, unknown>[] = [];
let phoneUpdates = 0;
let failure: 'none' | 'network' | 'validation' = 'none';
let release: (() => void) | undefined;
let hold = false;
let failPhotos = false;
let uploadedPhotos: string[] = [];
let freeRows: FreeTransportRequest[] = [];
let freeRecipientReads = 0;
let freePost: Record<string, unknown> | undefined;

function Location() {
    const location = useLocation();
    path = location.pathname + location.search + location.hash;
    return <output data-testid="location">{path}</output>;
}
async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state at ${path}`);
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => {
        element.click();
    });
}
async function change(selector: string, value: string) {
    const element = document.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
        selector,
    );
    assert.ok(element, selector);
    const proto =
        element instanceof HTMLSelectElement
            ? HTMLSelectElement.prototype
            : element instanceof HTMLTextAreaElement
              ? HTMLTextAreaElement.prototype
              : HTMLInputElement.prototype;
    await act(async () => {
        Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(element, value);
        element.dispatchEvent(
            new Event(element instanceof HTMLSelectElement ? 'change' : 'input', { bubbles: true }),
        );
    });
}
function step() {
    return document.querySelector<HTMLElement>('.publication-creation')?.dataset.step;
}
function stored() {
    return JSON.parse(sessionStorage.getItem(`sapargo.publicationDraft.${account.id}.trip`) || '{}');
}
async function mount(
    draft: PublicationDraft | null,
    start = '/create.html?type=trip',
    user = account,
    language: 'ru' | 'ky' = 'ru',
    layout: 'mobile' | 'desktop' = 'mobile',
    element?: ReactNode,
) {
    if (root) await act(async () => root!.unmount());
    client?.clear();
    localStorage.clear();
    sessionStorage.clear();
    localStorage.setItem('sapargo.layout', layout);
    const selectedType = new URL(start, 'http://localhost').searchParams.get('type') || 'trip';
    localStorage.setItem(
        `sapargo.role.${account.id}`,
        selectedType === 'trip' || selectedType === 'free-transport' ? 'driver' : 'client',
    );
    localStorage.setItem('sapargo.language', language);
    const sourceParams = new URL(start, 'http://localhost').searchParams;
    const suffix = sourceParams.get('edit')
        ? `.edit.${sourceParams.get('edit')}`
        : sourceParams.get('repeat')
          ? `.repeat.${sourceParams.get('repeat')}`
          : '';
    if (draft)
        sessionStorage.setItem(
            `sapargo.publicationDraft.${account.id}.${selectedType}${suffix}`,
            JSON.stringify(draft),
        );
    currentAccount = { ...user, language };
    client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: Infinity } } });
    client.setQueryData(['account'], currentAccount);
    root = createRoot(document.getElementById('root')!);
    await act(async () => {
        root!.render(
            <QueryClientProvider client={client}>
                <LanguageProvider>
                    <LayoutProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={[start]}>
                                <Shell>
                                    <Location />
                                    <Routes>
                                        <Route path="/create.html" element={element || <CreatePage />} />
                                        <Route
                                            path="/"
                                            element={
                                                <>
                                                    <Link id="open-chooser" to="/create.html">
                                                        Create
                                                    </Link>
                                                    <Link id="open-direct" to="/create.html?type=trip">
                                                        Trip
                                                    </Link>
                                                </>
                                            }
                                        />
                                        <Route path="/details.html" element={<p>Created</p>} />
                                    </Routes>
                                </Shell>
                            </MemoryRouter>
                        </SessionProvider>
                    </LayoutProvider>
                </LanguageProvider>
            </QueryClientProvider>,
        );
    });
    await settle(() =>
        element
            ? !!document.querySelector('form, .details-layout')
            : start.startsWith('/create.html?type=')
              ? !!step()
              : !!document.querySelector('#open-chooser'),
    );
}
const next = () => click('.publication-creation__footer .publication-creation__publish');

export async function run() {
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/account') return Response.json(currentAccount);
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/phone-countries')
            return Response.json([
                {
                    id: 'KG',
                    nameRu: 'Кыргызстан',
                    nameKy: 'Кыргызстан',
                    callingCode: '+996',
                    nationalPattern: '[2579][0-9]{8}',
                    nationalLengths: [9],
                    example: '777123456',
                },
            ]);
        if (url.pathname === '/api/account/phone') {
            phoneUpdates++;
            currentAccount = { ...currentAccount, phone: JSON.parse(String(options?.body)).phone };
            return Response.json(currentAccount);
        }
        if (url.pathname.startsWith('/api/promotions/listings/'))
            return Response.json({ available: false, requests: [] });
        if (url.pathname.endsWith('/recipient')) {
            if (url.pathname.includes('free-transport-requests')) freeRecipientReads++;
            return Response.json({
                type: 'SENDER',
                name: 'Sender',
                phone: '+996777777773',
                handoverComment: null,
                editable: true,
            });
        }
        if (url.pathname.endsWith('/contacts'))
            return Response.json({
                client: { id: 'sender', name: 'Sender', phone: '+996777777773' },
                driver: { id: account.id, name: 'Driver', phone: '+996777777773' },
                licensePlate: '01 KG 001 AAA',
            });
        if (
            url.pathname === '/api/my/free-transport-requests' ||
            url.pathname === '/api/free-transports/free/requests'
        ) {
            if (options?.method === 'POST') {
                freePost = JSON.parse(String(options.body));
                freeRows = [
                    {
                        id: 'free-request',
                        publicId: 'SGO12345678',
                        freeTransportId: 'free',
                        client: account,
                        date: String(freePost!.date),
                        description: String(freePost!.description),
                        comment: null,
                        status: 'PENDING',
                        createdAt: new Date().toISOString(),
                        updatedAt: new Date().toISOString(),
                        size: freePost!.size as FreeTransportRequest['size'],
                    },
                ];
                return Response.json(freeRows[0]);
            }
            return Response.json({ items: freeRows, page: 0, size: 20, totalElements: freeRows.length });
        }
        if (url.pathname === '/api/maps/route')
            return Response.json({
                geometry: {
                    type: 'LineString',
                    coordinates: [
                        [74.59, 42.87],
                        [75.4, 42.95],
                        [77.08, 42.65],
                    ],
                },
                distanceMeters: 250000,
                durationSeconds: 12600,
            });
        if (url.pathname === '/api/maps/places')
            return Response.json({ items: [{ ...from, label: 'Бишкек, улица Киевская' }] });
        if (
            /^\/api\/(trips|ride-requests|parcel-orders|cargo-requests|animal-requests|free-transports)(\/[^/]+)?$/.test(
                url.pathname,
            ) &&
            ['POST', 'PUT'].includes(options?.method || '')
        ) {
            posts.push({
                ...JSON.parse(String(options!.body)),
                __path: url.pathname,
                __method: options!.method,
            });
            if (hold)
                await new Promise<void>((resolve) => {
                    release = resolve;
                });
            if (failure === 'network') throw new Error('offline');
            if (failure === 'validation')
                return Response.json(
                    { code: 'validation_failed', fieldErrors: { pricePerPassenger: 'invalid_money' } },
                    { status: 400 },
                );
            return Response.json({ id: 'created-trip' });
        }
        if (url.pathname === '/api/catalog' && url.searchParams.get('kind') === 'VEHICLE_TYPE')
            return Response.json([
                {
                    code: 'CAR',
                    nameRu: 'Легковой',
                    nameKy: 'Жеңил',
                    appliesTo: ['PASSENGER'],
                    maxPassengers: 3,
                },
                {
                    code: 'MINIVAN',
                    nameRu: 'Минивэн',
                    nameKy: 'Минивэн',
                    appliesTo: ['PASSENGER'],
                    maxPassengers: 6,
                },
                {
                    code: 'PORTER',
                    nameRu: 'Портер',
                    nameKy: 'Портер',
                    appliesTo: ['CARGO', 'ANIMALS'],
                    maxPassengers: null,
                },
                {
                    code: 'TOW_TRUCK',
                    nameRu: 'Эвакуатор',
                    nameKy: 'Эвакуатор',
                    appliesTo: ['CARGO'],
                    maxPassengers: null,
                },
            ]);
        if (url.pathname === '/api/catalog')
            return Response.json(
                url.searchParams.get('kind') === 'ANIMAL_TYPE'
                    ? [{ code: 'COW', nameRu: 'Корова', nameKy: 'Уй' }]
                    : [{ code: 'DOCUMENTS', nameRu: 'Документы', nameKy: 'Документтер' }],
            );
        if (url.pathname === '/api/ride-requests/existing-ride/telegram-contact')
            return Response.json({ telegramContact: '@saved_contact' });
        if (url.pathname === '/api/ride-requests/existing-ride')
            return Response.json({
                id: 'existing-ride',
                passenger: account,
                from,
                to,
                departureAt: `${valid().date}T08:00:00+06:00`,
                passengers: 2,
                baggage: true,
                desiredPrice: '500.00',
                contactMethod: 'TELEGRAM',
                comment: 'Старый комментарий',
                status: 'OPEN',
            });
        if (url.pathname === '/api/trips/existing-trip')
            return Response.json({
                id: 'existing-trip',
                driver: account,
                vehicle: account.vehicle,
                from,
                to,
                departureAt: `${valid().date}T08:00:00+06:00`,
                offeredSeats: 3,
                availableSeats: 3,
                pricePerPassenger: '700.00',
                parcelPrice: '150.50',
                allowsParcels: true,
                allowsBaggage: true,
                allowsSmallCargo: false,
                allowsPickupAtAddress: false,
                contactMethod: 'CALL',
                status: 'OPEN',
                comment: 'Existing trip',
            });
        if (url.pathname === '/api/parcel-orders/existing-parcel')
            return Response.json({
                id: 'existing-parcel',
                sender: account,
                from,
                to,
                date: valid().date,
                time: '12:00',
                category: 'DOCUMENTS',
                description: 'Документы',
                weightKg: '2.500',
                budget: '500.00',
                size: { lengthCm: '40.50', widthCm: '30.00', heightCm: '20.00' },
                contactMethod: 'CALL',
                active: true,
            });
        if (url.pathname.endsWith('/unread-count')) return Response.json({ count: 0 });
        if (url.pathname === '/api/photos' && url.searchParams.get('ownerId') === 'existing-parcel')
            return Response.json([
                {
                    id: 'source-photo',
                    url: '/api/photos/source-photo/content',
                    createdAt: '2026-12-01T10:00:00Z',
                },
            ]);
        if (url.pathname === '/api/photos/source-photo/content')
            return new Response(new Blob(['source'], { type: 'image/png' }), {
                headers: { 'Content-Type': 'image/png' },
            });
        if (url.pathname === '/api/photos' && options?.method === 'POST' && !failPhotos)
            uploadedPhotos = (options.body as FormData).getAll('files').map((file) => (file as File).name);
        if (url.pathname.includes('photos'))
            return options?.method === 'POST' && failPhotos
                ? Response.json({ code: 'request_failed' }, { status: 500 })
                : Response.json([]);
        return Response.json([]);
    };
    for (const bad of [
        null,
        {},
        'https://example.com',
        '//example.com',
        '/\\example.com',
        '/create.html?type=trip',
        '/login.html',
        '/password/reset',
        '/?x=\n',
    ])
        assert.equal(creationPath(bad), null);
    assert.equal(creationPath('/?view=search&page=3#results'), '/?view=search&page=3#results');
    assert.equal(creationPath('/profile.html#vehicle'), '/profile.html#vehicle');

    await mount(null);
    await next();
    assert.equal(step(), '1');
    assert.ok(document.querySelector('#trip-from-error'));
    assert.ok(document.querySelector('#trip-to-error'));
    assert.ok(document.querySelector('.sg-header--creating'));
    assert.ok(document.querySelector('.sg-bottom--creating'));
    assert.equal(document.querySelector('.search-cover .map-info'), null);
    assert.equal(posts.length, 0);

    await mount(valid());
    await click('#trip-date');
    assert.ok(document.querySelector('dialog[open]'));
    await click('dialog button[aria-label="Закрыть"]');
    assert.equal(document.activeElement?.id, 'trip-date');
    await click('#trip-time');
    await change('#trip-time-manual', '08:35');
    assert.equal(stored().time, '08:35');
    await change('#trip-time-manual', '08:00');
    await next();
    assert.equal(step(), '2');
    await click('[aria-label="Увеличить количество мест"]');
    await click('[aria-label="Увеличить количество мест"]');
    assert.equal((document.querySelector('#trip-offeredSeats') as HTMLInputElement).value, '4');
    assert.ok(
        (document.querySelector('[aria-label="Увеличить количество мест"]') as HTMLButtonElement).disabled,
    );
    const seatsFeedback = document.querySelector('.publication-creation__seats .sg-field__feedback');
    assert.ok(seatsFeedback);
    await change('#trip-offeredSeats', '0');
    await next();
    assert.equal(step(), '2');
    assert.equal(document.querySelector('#trip-offeredSeats-error')?.parentElement, seatsFeedback);
    const extra = '.publication-creation__capabilities button';
    assert.ok(document.querySelectorAll<HTMLButtonElement>(extra)[2].disabled);
    await click(`${extra}:nth-child(1)`);
    await click(`${extra}:nth-child(3)`);
    assert.equal(stored().allowsSmallCargo, true);
    await click(`${extra}:nth-child(1)`);
    assert.equal(stored().allowsSmallCargo, false);
    await click(`${extra}:nth-child(1)`);
    await next();
    assert.equal(step(), '3');
    assert.equal(document.querySelector('#trip-pricePerPassenger'), null);
    await click('.publication-creation__footer .publication-creation__back');
    await change('#trip-offeredSeats', '3');
    await change('#trip-comment', 'Остановка по пути');
    await next();
    assert.match(document.querySelector('.publication-creation__total')!.textContent!, /2\s?100/);
    await change('#trip-pricePerPassenger', 'wrong');
    await next();
    assert.equal(step(), '3');
    assert.ok(document.querySelector('#trip-parcelPrice-error'));
    await click('#trip-parcelPrice-negotiable');
    await change('#trip-pricePerPassenger', '700');
    await click('.publication-creation__contacts button:nth-child(3)');
    assert.equal(document.querySelector('.publication-creation__phone'), null);
    await next();
    assert.equal(step(), '3');
    await change('input[name="telegramContact"]', '@driver_test');
    await next();
    assert.equal(step(), '4', 'Review checkpoint 1');
    assert.match(document.querySelector('.publication-creation__summary')!.textContent!, /Остановка по пути/);
    assert.equal(posts.length, 0);
    failure = 'network';
    await next();
    await settle(() => !!document.querySelector('.sg-form-alert'));
    assert.equal(step(), '4', 'Review checkpoint 2');
    assert.equal(stored().pricePerPassenger, '700');
    failure = 'validation';
    await next();
    await settle(() => step() === '3');
    assert.ok(document.querySelector('#trip-pricePerPassenger-error'));
    failure = 'none';
    await change('#trip-pricePerPassenger', '700');
    await next();
    hold = true;
    const before: number = posts.length;
    await act(async () => {
        document
            .querySelector('form')!
            .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
        document
            .querySelector('form')!
            .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
    await settle(() => !!release);
    assert.equal(posts.length, before + 1);
    await act(async () => {
        release!();
    });
    await settle(() => path.startsWith('/details.html'));
    hold = false;
    release = undefined;
    assert.equal(posts.at(-1)!.offeredSeats, 3);
    assert.equal(posts.at(-1)!.pricePerPassenger, '700');
    assert.equal(posts.at(-1)!.telegramContact, '@driver_test');
    assert.equal(sessionStorage.getItem(`sapargo.publicationDraft.${account.id}.trip`), null);

    const search = '/?view=search&mode=trips&sort=departure&page=3';
    await mount(valid(), search);
    await click('#open-chooser');
    await settle(() => !!document.querySelector('.create-choice'));
    await click('.create-choice:first-child');
    await settle(() => !!step());
    await click('.publication-creation__toolbar .publication-creation__back');
    await settle(() => path === '/create.html');
    await click('.create-back');
    await settle(() => path === search);
    await mount(valid());
    await click('.publication-creation__toolbar .publication-creation__back');
    await settle(() => path === '/');

    const source = new URLSearchParams({
        fromLabel: from.label,
        fromName: from.localityName,
        fromKey: from.localityKey,
        fromLat: String(from.latitude),
        fromLon: String(from.longitude),
        toLabel: to.label,
        toName: to.localityName,
        toKey: to.localityKey,
        toLat: String(to.latitude),
        toLon: String(to.longitude),
        date: addDays(today(), 2),
    });
    await mount(
        null,
        '/create.html?' +
            new URLSearchParams({
                type: 'trip',
                fromSearch: source.toString(),
                returnTo: '/notifications.html',
            }),
    );
    await settle(() => path.includes('backSearch'));
    assert.match(path, /returnTo/);
    assert.equal((document.querySelector('#trip-from') as HTMLInputElement).value, from.label);
    assert.equal(stored().date, addDays(today(), 2));
    await click('.publication-creation__toolbar .publication-creation__back');
    await settle(() => path === '/notifications.html');

    await mount(valid(), '/create.html?type=trip', { ...account, phone: null });
    await next();
    await next();
    await next();
    assert.equal(step(), '3');
    await change('.phone-input__country', 'KG');
    await change('input[type="tel"]', '755123456');
    await next();
    assert.equal(step(), '4', 'Review checkpoint 3');
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(phoneUpdates, 1);
    assert.equal(currentAccount.phone, '+996755123456');

    await mount(
        { ...valid(), onePassenger: false, allowsParcels: false },
        '/create.html?type=trip',
        { ...account, vehicle: { ...account.vehicle!, type: 'PORTER', passengerCapacity: 1 } },
        'ky',
    );
    await next();
    assert.equal(document.querySelector('#trip-offeredSeats'), null);
    await next();
    assert.equal(step(), '2');
    await click('#trip-onePassenger');
    await next();
    assert.equal(step(), '3');
    await next();
    assert.equal(step(), '4', 'Review checkpoint 4');
    assert.match(document.querySelector('.publication-creation__step-title')!.textContent!, /Жөнөтүүдөн/);
    assert.equal(translate('ky', 'creationUi.newTrip').includes('creationUi'), false);
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.offeredSeats, 1);

    const routes: Record<PublicationType, string> = {
        trip: 'trips',
        ride: 'ride-requests',
        parcel: 'parcel-orders',
        cargo: 'cargo-requests',
        animals: 'animal-requests',
        'free-transport': 'free-transports',
    };
    const examples: Record<PublicationType, PublicationDraft> = {
        trip: valid(),
        ride: { ...valid(), passengers: '2', desiredPrice: '', priceNegotiable: true, baggage: true },
        parcel: {
            ...valid(),
            time: '',
            category: 'DOCUMENTS',
            description: 'Документы в конверте',
            weightKg: '2',
            budget: '300',
            dimensions: '40 × 30 × 20 см',
        },
        cargo: {
            ...valid(),
            vehicleType: 'PORTER',
            cargoType: 'Мебель',
            weightKg: '100',
            lengthM: '2',
            widthM: '1',
            heightM: '1',
            budget: '2000',
        },
        animals: { ...valid(), animalType: 'COW', animalCount: '2', vehicleType: 'PORTER', budget: '3000' },
        'free-transport': {
            ...valid(),
            mode: 'AREA',
            area: { text: from.label, place: from },
            availableFrom: `${valid().date}T09:00`,
            availableUntil: `${valid().date}T20:00`,
            priceUnit: 'NEGOTIABLE',
            price: '',
            allowsPets: true,
        },
    };
    const routeCases = [
        ...(Object.keys(routes) as PublicationType[]).map((type) => ({ type, draft: examples[type] })),
        { type: 'free-transport', draft: { ...examples['free-transport'], mode: 'ROUTE' } },
    ] as const;
    for (const layout of ['mobile', 'desktop'] as const) {
        const language = layout === 'mobile' ? 'ky' : 'ru';
        for (const { type, draft } of routeCases) {
            const area = type === 'free-transport' && draft.mode === 'AREA';
            await mount(
                {
                    ...draft,
                    from: { text: '', place: null },
                    to: { text: 'Ош', place: null },
                    area: { text: '', place: null },
                },
                `/create.html?type=${type}`,
                account,
                language,
                layout,
            );
            const route = document.querySelector('.publication-creation__route')!;
            assert.ok(route.closest(layout === 'mobile' ? '#creation-sheet' : '#creation-map'));
            const controls = (area ? ['area'] : ['from', 'to']).map((name) =>
                document.getElementById(`${type}-${name}`)!,
            );
            const slots = controls.map((control) =>
                control.closest('.sg-field')!.querySelector('.sg-field__heading .sg-field__feedback'),
            );
            slots.forEach((slot) => assert.ok(slot?.querySelector('[data-message]')));
            assert.equal(route.querySelector('[role="alert"]'), null);
            if (layout === 'mobile') await next();
            else {
                await act(async () => {
                    document
                        .getElementById(`${type}-form`)!
                        .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
                });
            }
            for (const [index, control] of controls.entries()) {
                const error = document.getElementById(`${control.id}-error`)!;
                assert.equal(error.parentElement, slots[index]);
                assert.ok(error.compareDocumentPosition(control) & window.Node.DOCUMENT_POSITION_FOLLOWING);
                assert.equal(control.getAttribute('aria-describedby'), error.id);
                assert.equal(
                    error.textContent,
                    translate(language, index === 0 ? 'fieldErrors.required' : 'fieldErrors.choose_place'),
                );
            }
        }
    }
    for (const language of ['ru', 'ky'] as const)
        for (const type of Object.keys(routes) as PublicationType[]) {
            const before: number = posts.length;
            await mount(examples[type], `/create.html?type=${type}`, account, language);
            assert.equal(
                document.querySelector('.publication-creation__toolbar > span')?.textContent,
                translate(language, `creationUi.titles.${type}`),
                `${type}: contextual title`,
            );
            if (type === 'parcel') assert.ok(document.querySelector('#parcel-time'));
            if (type === 'free-transport') {
                assert.ok(document.querySelector('#free-transport-area'));
                assert.equal(document.querySelector('#free-transport-from'), null);
            }
            if (type === 'parcel' || type === 'animals')
                await settle(() => !document.querySelector('select:disabled'));
            await next();
            assert.equal(step(), '2', `${type}: details`);
            if (type === 'ride' || type === 'cargo') {
                const [name, key] =
                    type === 'ride'
                        ? ['baggage', 'creationUi.baggageSwitch']
                        : ['needsLoaders', 'fields.needsLoaders'];
                const label = document.querySelector(`input[name="${name}"]`)?.closest('label');
                assert.ok(label, `${type}: switch is inside its label`);
                assert.ok(
                    accessibleText(label).startsWith(translate(language, key)),
                    `${type}: switch is named by the translated label text`,
                );
            }
            if (type === 'free-transport') {
                const toggle = '.publication-creation__pet-toggle';
                assert.equal(document.querySelector(toggle)?.getAttribute('aria-pressed'), 'true');
                await click(toggle);
                assert.equal(document.querySelector(toggle)?.getAttribute('aria-pressed'), 'false');
                await click(toggle);
                assert.equal(document.querySelector(toggle)?.getAttribute('aria-pressed'), 'true');
            }
            await next();
            assert.equal(step(), '3', `${type}: price/contact`);
            await next();
            assert.equal(step(), '4', `${type}: review`);
            assert.equal(posts.length, before, `${type}: no early publication`);
            await next();
            await settle(() => path.startsWith('/details.html'));
            assert.equal(posts.length, before + 1, `${type}: one publication`);
            const body = posts.at(-1)!;
            assert.equal(body.__path, `/api/${routes[type]}`);
            assert.equal(
                sessionStorage.getItem(`sapargo.publicationDraft.${account.id}.${type}`),
                null,
                `${type}: successful draft cleanup`,
            );
            if (type === 'parcel') {
                assert.equal(body.date, examples[type].date);
                assert.equal(body.time, null);
                assert.equal(body.departureAt, undefined);
            }
            if (type === 'ride') {
                assert.equal(body.priceNegotiable, true);
                assert.ok(!('desiredPrice' in body));
            }
            if (type === 'animals') assert.equal((body.recipient as { type: string }).type, 'SENDER');
            if (type === 'free-transport') {
                assert.equal(body.mode, 'AREA');
                assert.equal(body.from, null);
                assert.equal(body.priceUnit, 'NEGOTIABLE');
                assert.ok(!('price' in body));
                assert.equal(body.allowsPets, true);
            }
        }
    const bishkekOffice = { ...from, label: 'Бишкек, Чуй 120', latitude: 42.8765, longitude: 74.6031 };
    for (const { type, draft } of routeCases) {
        if (type === 'free-transport' && draft.mode === 'AREA') continue;
        const published: number = posts.length;
        await mount({ ...draft, to: { text: from.label, place: { ...from } } }, `/create.html?type=${type}`);
        for (let index = 0; index < 4 && !document.querySelector(`#${type}-to-error`); index++) await next();
        assert.equal(
            document.querySelector(`#${type}-to-error`)?.textContent,
            '«Куда» совпадает с «Откуда». Выберите другую точку назначения.',
            `${type}: same route point`,
        );
        assert.equal(posts.length, published, `${type}: same route point is not published`);
        await mount(
            { ...draft, to: { text: bishkekOffice.label, place: bishkekOffice } },
            `/create.html?type=${type}`,
        );
        for (let index = 0; index < 4 && !path.startsWith('/details.html'); index++) await next();
        await settle(() => path.startsWith('/details.html'));
        assert.equal(posts.length, published + 1, `${type}: two Bishkek addresses are accepted`);
    }

    await mount({ ...examples.ride, passengers: '5' }, '/create.html?type=ride');
    await next();
    await settle(() => !!document.querySelector('#ride-vehicleType option[value="CAR"]'));
    const passengers = () => document.querySelector<HTMLInputElement>('#ride-passengers')!;
    const more = '.publication-creation__seats button[aria-label="Увеличить количество мест"]';
    await change('#ride-vehicleType', 'MINIVAN');
    assert.equal(passengers().value, '5', 'Allowed count stays after switching to minivan');
    assert.equal(passengers().max, '6');
    await change('#ride-vehicleType', 'CAR');
    assert.equal(passengers().value, '3', 'Count is reduced to the car limit');
    assert.equal(passengers().max, '3');
    assert.ok(document.querySelector<HTMLButtonElement>(more)?.disabled, 'Counter stops at the car limit');
    await change('#ride-passengers', '4');
    await next();
    assert.equal(
        document.querySelector('#ride-passengers-error')?.textContent,
        'Укажите от 1 до 3 пассажиров.',
    );
    await change('#ride-vehicleType', 'MINIVAN');
    await change('#ride-passengers', '6');
    assert.ok(
        document.querySelector<HTMLButtonElement>(more)?.disabled,
        'Counter stops at the minivan limit',
    );
    await change('#ride-vehicleType', '');
    assert.equal(passengers().max, '8', 'Any vehicle type keeps the general limit');

    await mount(examples.animals, '/create.html?type=animals');
    await settle(() => !!document.querySelector('#animals-vehicleType option[value="PORTER"]'));
    assert.deepEqual(
        [...document.querySelectorAll<HTMLOptionElement>('#animals-vehicleType option')].map(
            (option) => option.value,
        ),
        ['', 'PORTER'],
        'Animal form lists only vehicle types for animals',
    );

    const restricted = {
        ...account,
        vehicleRestriction: { reason: 'Документы на проверке', restrictedAt: '2026-12-01T10:00:00+06:00' },
    };
    for (const type of ['trip', 'free-transport'] as const) {
        await mount(examples[type], `/create.html?type=${type}`, restricted);
        const notice = document.querySelector('.vehicle-restriction');
        assert.ok(notice, `${type}: restricted vehicle warning`);
        assert.match(notice.textContent!, /Документы на проверке/);
    }
    await mount(examples.parcel, '/create.html?type=parcel', restricted);
    assert.equal(
        document.querySelector('.vehicle-restriction'),
        null,
        'Client forms have no vehicle warning',
    );
    await mount(examples.trip, '/create.html?type=trip');
    assert.equal(document.querySelector('.vehicle-restriction'), null);
    for (const type of ['free-transport', 'parcel', 'trip'] as const) {
        await mount(examples[type], `/create.html?type=${type}`, account, 'ru', 'desktop');
        const period = document.querySelector('.publication-creation__desktop-review p')!.textContent!;
        assert.doesNotMatch(period, /\d{4}-\d{2}-\d{2}|T\d{2}:/, `${type}: review date is formatted`);
        assert.match(period, type === 'free-transport' ? /09:00 — .*20:00/ : /\S/);
    }
    // Each type has a desktop return button and only the selected contact editor.
    // Exercise monetary controls with decimal input, zero and the API upper limit.
    for (const type of Object.keys(routes) as PublicationType[]) {
        await mount(
            {
                ...examples[type],
                contactMethod: '',
                priceUnit: 'PER_TRIP',
                price: '1000',
                priceNegotiable: false,
                allowsParcels: true,
                parcelPrice: '',
            },
            `/create.html?type=${type}`,
            account,
            'ru',
            'desktop',
        );
        assert.equal(
            document
                .querySelector('.publication-creation__contacts button:first-child')
                ?.getAttribute('aria-pressed'),
            'true',
        );
        assert.ok(document.querySelector('.sg-nav [data-nav="home"]'));
        assert.ok(document.querySelector('.publication-creation__source-back'));
        const priceNames =
            type === 'trip'
                ? ['pricePerPassenger', 'parcelPrice']
                : type === 'ride'
                  ? ['desiredPrice']
                  : type === 'free-transport'
                    ? ['price']
                    : ['budget'];
        for (const name of priceNames) {
            const input = document.querySelector<HTMLInputElement>(`#${type}-${name}`)!;
            const control = input.closest('.publication-creation__price-control')!;
            const decrease = control.querySelector<HTMLButtonElement>('button:first-child')!;
            const increase = control.querySelector<HTMLButtonElement>('button:last-child')!;
            const initial = input.value;
            const limit = ['cargo', 'animals', 'free-transport'].includes(type) ? 300000 : 20000;
            const checkbox = document.querySelector<HTMLInputElement>(`#${input.id}-negotiable`)!;
            assert.ok(!checkbox.checked);
            await change(`#${input.id}`, '20');
            await act(async () => increase.click());
            assert.equal(input.value, '70', `${type}/${name}: add 50`);
            await act(async () => decrease.click());
            await act(async () => decrease.click());
            assert.equal(input.value, '1');
            assert.ok(decrease.disabled);
            await change(`#${input.id}`, String(limit - 1));
            await act(async () => increase.click());
            assert.equal(input.value, String(limit));
            assert.ok(increase.disabled);
            await act(async () => checkbox.click());
            assert.equal(input.value, '');
            assert.ok(input.disabled && decrease.disabled && increase.disabled);
            await act(async () => checkbox.click());
            assert.ok(!input.disabled && !input.value);
            const fixed = {
                ...examples[type], priceUnit: 'PER_TRIP', priceNegotiable: false,
                allowsParcels: true, parcelPrice: '200',
            };
            for (const value of ['', '0', '0,5', '1500.50', '-1', String(limit + 1), '9999999999']) {
                assert.ok(collectPublication(type, { ...fixed, [name]: value }, account).errors[name],
                    `${type}/${name} rejects ${value}`);
            }
            for (const value of ['1', String(limit)]) {
                assert.equal(collectPublication(type, { ...fixed, [name]: value }, account).errors[name], undefined);
            }
            const flag = name === 'parcelPrice' ? 'parcelPriceNegotiable' : 'priceNegotiable';
            const negotiated = collectPublication(type, { ...fixed, [flag]: true, [name]: '123' }, account);
            assert.ok(!(name in negotiated.body));
            assert.equal(negotiated.errors[name], undefined);
            if (type === 'free-transport') assert.equal(negotiated.body.priceUnit, 'NEGOTIABLE');
            else assert.equal(negotiated.body[flag], true);
            if (type === 'trip') {
                const other = name === 'parcelPrice' ? 'pricePerPassenger' : 'parcelPrice';
                assert.equal(negotiated.body[other], fixed[other]);
            }
            await change(`#${input.id}`, initial);
        }
        await click('.publication-creation__contacts button:nth-child(3)');
        assert.equal(document.querySelector('.publication-creation__phone'), null);
        assert.equal(document.querySelector('.phone-input'), null);
        await change('input[name="telegramContact"]', '@sender_test');
        await click('.publication-creation__contacts button:first-child');
        assert.ok(document.querySelector('.publication-creation__phone'));
        assert.equal(document.querySelector('input[name="telegramContact"]'), null);
        await click('.publication-creation__contacts button:nth-child(3)');
        assert.equal(
            document.querySelector<HTMLInputElement>('input[name="telegramContact"]')?.value,
            '@sender_test',
        );
        await click('.publication-creation__source-back');
        await settle(() => path === '/');
        await mount(
            examples[type],
            '/create.html?' + new URLSearchParams({ type, returnTo: search }),
            account,
            'ru',
            'desktop',
        );
        await click('.publication-creation__source-back');
        await settle(() => path === search);
    }

    await mount({ ...valid(), allowsPickupAtAddress: true, pickupArea: 'Бишкек' });
    await next();
    await settle(() => !!document.activeElement?.classList.contains('publication-creation__step-title'));
    const pickup = document.querySelector<HTMLInputElement>('#trip-pickupArea')!;
    assert.equal(pickup.getAttribute('role'), 'combobox');
    await act(async () => pickup.focus());
    await change('#trip-pickupArea', 'Киевская');
    await settle(() => !!document.querySelector('[role="option"]'));
    await click('[role="option"]');
    assert.equal(stored().pickupArea, 'Бишкек, улица Киевская');
    assert.equal(stored().from.text, 'Бишкек');
    assert.equal(stored().to.text, 'Чолпон-Ата');
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.pickupArea, 'Бишкек, улица Киевская');

    await mount({ ...examples.parcel, time: '10:00' }, '/create.html?type=parcel');
    await next();
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.time, '10:00');
    await mount(null, '/create.html?type=parcel&edit=existing-parcel');
    await settle(() => !!document.querySelector('#parcel-time'));
    assert.equal(document.querySelector('.sg-date__times button[aria-pressed="true"]')?.textContent, '12:00');
    await click('.sg-date__times button:first-child');
    const shown: Record<string, string> = {};
    const collectShown = () => {
        for (const input of document.querySelectorAll<HTMLInputElement>('.publication-creation input[id]'))
            shown[input.id] = input.value;
    };
    collectShown();
    for (let index = 0; index < 4; index++) {
        await next();
        collectShown();
    }
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__method, 'PUT');
    assert.equal(posts.at(-1)!.time, null, 'Optional time can be cleared when editing');
    assert.deepEqual(
        [
            shown['parcel-size-lengthCm'],
            shown['parcel-size-widthCm'],
            shown['parcel-size-heightCm'],
            shown['parcel-budget'],
            shown['parcel-weightKg'],
        ],
        ['40,5', '30', '20', '500', '2.5'],
        'Edit form shows numbers without trailing zeros',
    );
    assert.equal(posts.at(-1)!.budget, '500');
    assert.equal(posts.at(-1)!.weightKg, '2.5');
    assert.equal(posts.at(-1)!.size, undefined, 'Unchanged size is not resent');

    await mount(
        { ...valid(), contactMethod: 'TELEGRAM', telegramContact: '@sender_test' },
        '/create.html?type=trip',
        { ...account, phone: null },
    );
    await next();
    await next();
    await next();
    assert.equal(step(), '3');
    assert.equal(document.querySelector('.phone-input'), null);
    assert.ok(
        document.querySelector('.publication-creation__pricing a[href="/profile.html"]'),
        'Existing account phone requirement has a visible way to complete it',
    );

    await mount(null, '/create.html?type=ride&edit=existing-ride');
    await settle(() => !!document.querySelector('#ride-time'));
    await next();
    await next();
    assert.equal(
        document.querySelector<HTMLInputElement>('input[name="telegramContact"]')?.value,
        '@saved_contact',
        'Saved Telegram contact is shown when editing',
    );
    await change('#ride-desiredPrice', '600');
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__method, 'PUT');
    assert.equal(posts.at(-1)!.telegramContact, '@saved_contact', 'Unchanged Telegram contact is kept');

    // Editing sends PUT, while repeat uses the same new form and creates a fresh record.
    await mount(null, '/create.html?type=trip&edit=existing-trip');
    await settle(() => !!document.querySelector('#trip-time'));
    await next();
    await next();
    assert.equal(document.querySelector<HTMLInputElement>('#trip-pricePerPassenger')?.value, '700');
    assert.equal(document.querySelector<HTMLInputElement>('#trip-parcelPrice')?.value, '150,5');
    await next();
    assert.ok(document.querySelector('#trip-parcelPrice-error'), 'Do not round a legacy price on edit');
    await click('#trip-parcelPrice-negotiable');
    await click('#trip-pricePerPassenger-negotiable');
    await next();
    assert.ok(document.body.textContent?.includes('Договорная'));
    await next();
    await settle(() => path.startsWith('/details.html'));
    const negotiatedTrip = posts.at(-1)!;
    assert.equal(negotiatedTrip.priceNegotiable, true);
    assert.equal(negotiatedTrip.parcelPriceNegotiable, true);
    assert.ok(!('pricePerPassenger' in negotiatedTrip) && !('parcelPrice' in negotiatedTrip));
    await mount(valid(), '/create.html?type=trip&edit=existing-trip');
    await next();
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__method, 'PUT');
    assert.equal(posts.at(-1)!.__path, '/api/trips/existing-trip');
    await mount(valid(), '/create.html?type=trip&repeat=existing-trip');
    await next();
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__method, 'POST');
    assert.equal(posts.at(-1)!.__path, '/api/trips');

    await mount({ ...valid(), allowsParcels: true, parcelPrice: 'bad' });
    await next();
    await next();
    assert.equal(step(), '3', 'Parcel price is validated on the price step');
    await next();
    assert.equal(step(), '3');
    assert.ok(document.querySelector('#trip-parcelPrice-error'));
    await change('#trip-parcelPrice', '250');
    await next();
    assert.equal(step(), '4');
    assert.match(document.querySelector('.publication-creation__summary')!.textContent!, /250/);

    const beforePhoto = posts.length;
    await mount(examples.parcel, '/create.html?type=parcel');
    await settle(() => !document.querySelector('select:disabled'));
    await next();
    const originalObjectUrl = URL.createObjectURL;
    const originalRevoke = URL.revokeObjectURL;
    URL.createObjectURL = () => 'blob:creation-test';
    URL.revokeObjectURL = () => {};
    const photoInput = document.querySelector<HTMLInputElement>('input[type="file"]')!;
    const photoFeedback = photoInput.closest('.photo-picker')!.querySelector('.sg-field__feedback');
    assert.ok(photoFeedback);
    const addPhoto = (file: File) =>
        act(async () => {
            Object.defineProperty(photoInput, 'files', {
                configurable: true,
                value: [file],
            });
            photoInput.dispatchEvent(new Event('change', { bubbles: true }));
        });
    await addPhoto(new window.File(['text'], 'parcel.txt', { type: 'text/plain' }));
    assert.equal(document.querySelector('.photo-picker__error')?.parentElement, photoFeedback);
    await addPhoto(new window.File(['photo'], 'parcel.png', { type: 'image/png' }));
    assert.equal(document.querySelector('.photo-picker__error'), null);
    await next();
    await next();
    failPhotos = true;
    await next();
    await settle(() => !!document.querySelector('.integration-card .sg-form-alert'));
    assert.equal(posts.length, beforePhoto + 1);
    assert.equal(
        JSON.parse(sessionStorage.getItem(`sapargo.publicationDraft.${account.id}.parcel`)!).createdId,
        'created-trip',
    );
    await click('.integration-card a');
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.length, beforePhoto + 1, 'Photo recovery never repeats the publication POST');
    assert.equal(sessionStorage.getItem(`sapargo.publicationDraft.${account.id}.parcel`), null);
    failPhotos = false;

    uploadedPhotos = [];
    const nodeFile = globalThis.File;
    globalThis.File = window.File;
    await mount(examples.parcel, '/create.html?type=parcel&repeat=existing-parcel');
    await settle(() => !document.querySelector('select:disabled'));
    await next();
    await settle(
        () => document.querySelectorAll('.photo-picker .photo-tile:not(.photo-tile--add)').length === 1,
    );
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__path, '/api/parcel-orders');
    assert.deepEqual(uploadedPhotos, ['source-photo.png'], 'Repeat publishes the source photos');
    globalThis.File = nodeFile;
    URL.createObjectURL = originalObjectUrl;
    URL.revokeObjectURL = originalRevoke;

    for (const layout of ['mobile', 'desktop'] as const) {
        await mount(
            { ...examples.cargo, cargoType: 'Мебель' },
            '/create.html?type=cargo',
            account,
            'ru',
            layout,
        );
        for (let index = 0; index < 4 && !document.querySelector('#cargo-cargoType'); index += 1)
            await next();
        const cargoCounter = () => document.querySelector('#cargo-cargoType-counter')?.textContent;
        assert.equal(cargoCounter(), '6 / 200', `Cargo type counter shows saved length (${layout})`);
        assert.equal(
            document.querySelector('#cargo-cargoType')!.getAttribute('aria-describedby'),
            'cargo-cargoType-counter',
        );
        await change('#cargo-cargoType', 'Мебель и техника');
        assert.equal(cargoCounter(), '16 / 200', 'Cargo type counter follows typing');
        await change('#cargo-cargoType', 'x'.repeat(200));
        assert.equal(cargoCounter(), '200 / 200', 'Cargo type counter shows the limit');
        await change('#cargo-cargoType', '');
        assert.equal(cargoCounter(), '0 / 200', 'Cargo type counter follows deletion');
        assert.equal(
            document.querySelector('#cargo-comment-counter')?.textContent,
            `${examples.cargo.comment.length} / 1000`,
            'Cargo comment counter is present',
        );
    }
    await mount(valid());
    await settle(() => !!document.querySelector('.search-cover .map-canvas'));
    const canvas = document.querySelector('.search-cover .map-canvas');
    await click('.publication-creation__map-expand');
    await settle(() => !!document.querySelector('.publication-creation--map'));
    assert.equal(document.querySelector('#creation-sheet')!.hasAttribute('inert'), true);
    assert.equal(document.activeElement?.id, 'creation-map-restore');
    await click('#creation-map-restore');
    await settle(() => !document.querySelector('.publication-creation--map-active'));
    assert.equal(
        document.querySelector('.search-cover .map-canvas'),
        canvas,
        'Map remains mounted after collapse',
    );
    assert.equal(document.activeElement?.id, 'search-map-toggle');
    assert.equal(stored().pricePerPassenger, '700');
    const pointer = (name: string, dy: number, buttons = 1) => {
        const event = new MouseEvent(name, { bubbles: true, clientX: 100, clientY: 100 + dy, buttons });
        Object.defineProperty(event, 'pointerId', { value: 8 });
        return event;
    };
    for (const cancel of ['pointercancel', 'lostpointercapture', 'blur']) {
        await act(async () => {
            document.querySelector('#creation-sheet')!.dispatchEvent(pointer('pointerdown', 0));
            document.querySelector('#creation-sheet')!.dispatchEvent(pointer('pointermove', 24));
        });
        assert.equal(
            document.querySelector('.publication-creation')!.hasAttribute('data-map-dragging'),
            true,
        );
        await act(async () =>
            window.dispatchEvent(cancel === 'blur' ? new Event('blur') : pointer(cancel, 24, 0)),
        );
        await settle(() => !document.querySelector('.publication-creation--map-active'));
        assert.equal(
            document.querySelector('.publication-creation')!.hasAttribute('data-map-dragging'),
            false,
            cancel,
        );
        assert.equal(document.querySelector('#creation-sheet')!.hasAttribute('inert'), false, cancel);
    }
    await act(async () => {
        const target = document.querySelector('#search-map-toggle')!;
        target.dispatchEvent(pointer('pointerdown', 0));
        target.dispatchEvent(pointer('pointermove', 64));
        window.dispatchEvent(pointer('pointerup', 64, 0));
    });
    await settle(() => !!document.querySelector('.publication-creation--map'));
    await act(async () => window.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Escape' })));
    await settle(() => !document.querySelector('.publication-creation--map-active'));
    await next();
    assert.equal(step(), '2', 'The form remains usable after incomplete/cancelled swipes');
    await mount(null);
    await click('.publication-creation__map-expand');
    await settle(() => !!document.querySelector('.publication-creation--map .map-canvas'));
    await click('#creation-map-restore');
    await settle(() => !document.querySelector('.publication-creation--map-active'));

    await act(async () => root!.unmount());
    client.clear();
    // Decimal centimetres, legacy conversion and explicit-change preservation.
    assert.equal(shiftDecimal('2.5', 2), '250');
    assert.deepEqual(dimensionsFrom({ lengthM: '2.5', widthM: '1.2', heightM: '0.8' }), {
        lengthCm: '250',
        widthCm: '120',
        heightCm: '80',
    });
    assert.equal(dimensionLabel({ lengthCm: '40,5', widthCm: '30', heightCm: '20' }), '40,5 × 30 × 20 см');
    assert.equal(collectSize(blankSize()).size, null);
    assert.deepEqual(Object.keys(collectSize({ ...blankSize(), lengthCm: '40' }).errors), [
        'size.widthCm',
        'size.heightCm',
    ]);
    for (const invalid of ['0', '-1', '1.001'])
        assert.ok(collectSize({ lengthCm: invalid, widthCm: '30', heightCm: '20' }).errors['size.lengthCm']);
    const legacySource = {
        client: account,
        from,
        to,
        departureAt: `${valid().date}T08:00:00+06:00`,
        vehicleType: 'PORTER',
        cargoType: 'Мебель',
        weightKg: '100',
        budget: '2000',
        loaders: 0,
        contactMethod: 'CALL',
        comment: 'Комментарий',
        dimensions: 'Старое описание размеров',
        lengthM: '2.5',
        widthM: '1.2',
        heightM: '0.8',
    } as unknown as Cargo;
    const savedCargo = draftFromPublication(
        'cargo',
        {
            ...legacySource,
            size: { lengthCm: '250.00', widthCm: '120.50', heightCm: '80.00' },
            budget: '2000.00',
            weightKg: '150.000',
        } as typeof legacySource,
        true,
    );
    assert.deepEqual(
        [
            savedCargo.lengthCm,
            savedCargo.widthCm,
            savedCargo.heightCm,
            savedCargo.budget,
            savedCargo.weightKg,
        ],
        ['250', '120,5', '80', '2000', '150'],
    );
    assert.equal(
        draftFromPublication(
            'free-transport',
            {
                mode: 'ROUTE',
                priceUnit: 'PER_TRIP',
                price: '300.00',
                availableFrom: '2030-01-01T09:00:00+06:00',
                availableUntil: '2030-01-02T09:00:00+06:00',
            } as unknown as Parameters<typeof draftFromPublication>[1],
            true,
        ).price,
        '300',
    );
    const legacyDraft = { ...examples.cargo, ...draftFromPublication('cargo', legacySource, true) };
    assert.equal(legacyDraft.lengthCm, '250');
    const unchanged = collectPublication('cargo', legacyDraft, account, { editing: true });
    assert.equal(unchanged.body.size, undefined);
    assert.equal(unchanged.body.dimensions, undefined);
    const changedSize = collectPublication(
        'cargo',
        { ...legacyDraft, lengthCm: '250,5', sizeChanged: true },
        account,
        { editing: true },
    );
    assert.deepEqual(changedSize.body.size, { lengthCm: '250.5', widthCm: '120', heightCm: '80' });
    for (const language of ['ru', 'ky'] as const) {
        await mount(examples.parcel, '/create.html?type=parcel', account, language);
        await next();
        await change('#parcel-size-lengthCm', '40,5');
        await next();
        assert.equal(step(), '2', 'Missing sides prevent advancing');
        assert.ok(document.querySelector('#parcel-size-widthCm-error'));
        assert.ok(document.querySelector('#parcel-size-heightCm-error'));
        await change('#parcel-size-widthCm', '30');
        await change('#parcel-size-heightCm', '20');
        await next();
        await next();
        assert.equal(step(), '4');
        assert.match(
            document.querySelector('.publication-creation__summary')!.textContent!,
            /40,5 × 30 × 20 см/,
        );
        const before: number = posts.length;
        assert.ok(document.querySelector('.publication-creation__footer button[type="submit"]'));
        assert.equal(posts.length, before, 'Review itself never publishes');
        await next();
        await settle(() => path.startsWith('/details.html'));
        assert.equal(new URL(path, 'http://localhost').searchParams.get('returnTo'), '/');
        assert.deepEqual(posts.at(-1)!.size, { lengthCm: '40.5', widthCm: '30', heightCm: '20' });
    }

    await mount(
        { ...examples.parcel, dimensions: 'Старые размеры', lengthCm: '40', widthCm: '30', heightCm: '20' },
        '/create.html?type=parcel',
    );
    await next();
    for (const name of ['lengthCm', 'widthCm', 'heightCm']) await change(`#parcel-size-${name}`, '');
    await next();
    await next();
    assert.equal(step(), '4');
    assert.doesNotMatch(
        document.querySelector('.publication-creation__summary')!.textContent!,
        /Старые размеры/,
    );
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.size, null);
    assert.equal(posts.at(-1)!.sizeChanged, true);
    assert.equal(posts.at(-1)!.dimensions, undefined);

    // A trip parcel/small-cargo request sends structured size and a private receiver.
    let shipmentPayload: Record<string, unknown> | undefined;
    await mount(
        null,
        '/create.html?type=parcel',
        account,
        'ru',
        'mobile',
        <ActionForm
            shipment
            needsPhone
            fields={[{ name: 'description', label: 'details.parcel.descriptionLabel', type: 'textarea' }]}
            label="details.parcel.send"
            submit={async (value) => {
                shipmentPayload = value;
            }}
        />,
    );
    await change('textarea', 'Документы');
    await change('[name="size.lengthCm"]', '40,5');
    await click('form button[type="submit"], form > button:last-child');
    assert.equal(shipmentPayload, undefined);
    await change('[name="size.widthCm"]', '30');
    await change('[name="size.heightCm"]', '20');
    await click('[role="combobox"]');
    await click('[role="option"]:last-child');
    await click('form > button:last-child');
    assert.equal(shipmentPayload, undefined);
    await change('[name="recipient.name"]', 'Лейла');
    await change('[name="recipient.phone"]', '755123456');
    await click('form > button:last-child');
    assert.deepEqual(shipmentPayload!.size, { lengthCm: '40.5', widthCm: '30', heightCm: '20' });
    assert.equal((shipmentPayload!.recipient as { phone: string }).phone, '+996755123456');
    assert.equal(shipmentPayload!.description, 'Документы');

    const freeItem: FreeTransport = {
        id: 'free',
        publicId: 'SGO12345678',
        driver: { id: 'other-driver', name: 'Driver' },
        vehicle: account.vehicle!,
        mode: 'ROUTE',
        from,
        to,
        area: null,
        availableFrom: `${valid().date}T00:00:00+06:00`,
        availableUntil: `${addDays(valid().date, 1)}T23:00:00+06:00`,
        conditions: null,
        priceUnit: 'NEGOTIABLE',
        price: null,
        status: 'OPEN',
        active: true,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
    };
    freeRows = [];
    freePost = undefined;
    await mount(
        null,
        '/create.html?type=parcel',
        account,
        'ru',
        'mobile',
        <FreeTransportDetails item={freeItem} />,
    );
    await settle(() => !!document.querySelector('#free-request-date'));
    await change('#free-request-date', valid().date);
    await change('#free-request-description', 'Коробка книг');
    await change('#free-request-size-lengthCm', '40');
    await change('#free-request-size-widthCm', '30');
    await change('#free-request-size-heightCm', '20');
    await click('.free-transport-request-form button[type="submit"]');
    await settle(() => !!freePost);
    assert.deepEqual(freePost!.size, { lengthCm: '40', widthCm: '30', heightCm: '20' });
    assert.equal((freePost!.recipient as { type: string }).type, 'SENDER');
    await settle(() => !!document.querySelector('.free-transport-request'));
    assert.match(document.querySelector('.free-transport-request')!.textContent!, /40 × 30 × 20 см/);
    freeRows = [{ ...freeRows[0], client: { id: 'sender', name: 'Sender' }, status: 'PENDING' }];
    freeRecipientReads = 0;
    const ownedFree = { ...freeItem, driver: account };
    await mount(
        null,
        '/create.html?type=trip',
        account,
        'ru',
        'desktop',
        <FreeTransportDetails item={ownedFree} />,
    );
    await settle(() => !!document.querySelector('.free-transport-request'));
    assert.equal(freeRecipientReads, 0, 'Driver cannot request recipient contacts before confirmation');
    freeRows = [{ ...freeRows[0], status: 'ACCEPTED' }];
    await mount(
        null,
        '/create.html?type=trip',
        account,
        'ru',
        'desktop',
        <FreeTransportDetails item={ownedFree} />,
    );
    await settle(() => freeRecipientReads > 0);

    // BrowserRouter exercises a real POP across both chooser and form entries.
    await act(async () => root!.unmount());
    client.clear();
    sessionStorage.clear();
    localStorage.setItem('sapargo.language', 'ru');
    currentAccount = account;
    window.history.replaceState({ idx: 0, key: 'creation-source' }, '', search);
    client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: Infinity } } });
    client.setQueryData(['account'], account);
    root = createRoot(document.getElementById('root')!);
    await act(async () => {
        root!.render(
            <QueryClientProvider client={client}>
                <LanguageProvider>
                    <LayoutProvider>
                        <SessionProvider>
                            <BrowserRouter>
                                <Shell>
                                    <Location />
                                    <Routes>
                                        <Route
                                            path="/"
                                            element={
                                                <Link id="open-chooser" to="/create.html">
                                                    Create
                                                </Link>
                                            }
                                        />
                                        <Route path="/create.html" element={<CreatePage />} />
                                    </Routes>
                                </Shell>
                            </BrowserRouter>
                        </SessionProvider>
                    </LayoutProvider>
                </LanguageProvider>
            </QueryClientProvider>,
        );
    });
    await click('#open-chooser');
    await settle(() => !!document.querySelector('.create-choice'));
    await click('.create-choice:first-child');
    await settle(() => !!step());
    assert.equal(window.history.state.idx, 2);
    await click('.publication-creation__toolbar .publication-creation__back');
    await settle(() => path === '/create.html');
    assert.equal(window.history.state.idx, 1);
    await click('.create-back');
    await settle(() => path === search);
    assert.equal(window.history.state.idx, 0);
    assert.equal(document.querySelector('.sg-header--creating'), null);
    await act(async () => root!.unmount());
    root = undefined;
    client.clear();
}
