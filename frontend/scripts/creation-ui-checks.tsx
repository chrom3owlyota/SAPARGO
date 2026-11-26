import assert from 'node:assert/strict';
import { act } from 'react';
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
import type { Account, PublicationType } from '../src/types';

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
                                        <Route path="/create.html" element={<CreatePage />} />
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
        start.startsWith('/create.html?type=') ? !!step() : !!document.querySelector('#open-chooser'),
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
        if (url.pathname === '/api/catalog')
            return Response.json(
                url.searchParams.get('kind') === 'ANIMAL_TYPE'
                    ? [{ code: 'COW', nameRu: 'Корова', nameKy: 'Уй' }]
                    : [{ code: 'DOCUMENTS', nameRu: 'Документы', nameKy: 'Документтер' }],
            );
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
                pricePerPassenger: '700',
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
                weightKg: '2',
                budget: '300',
                contactMethod: 'CALL',
                active: true,
            });
        if (url.pathname.endsWith('/unread-count')) return Response.json({ count: 0 });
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
    await change('#trip-offeredSeats', '0');
    await next();
    assert.equal(step(), '2');
    assert.ok(document.querySelector('#trip-offeredSeats-error'));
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
        ride: { ...valid(), passengers: '2', desiredPrice: '', baggage: true },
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
        },
    };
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
            if (type === 'ride') assert.equal(body.desiredPrice, null);
            if (type === 'animals') assert.equal((body.recipient as { type: string }).type, 'SENDER');
            if (type === 'free-transport') {
                assert.equal(body.mode, 'AREA');
                assert.equal(body.from, null);
                assert.equal(body.price, null);
            }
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
            await change(`#${input.id}`, '20,25');
            await act(async () => increase.click());
            assert.equal(input.value, '70.25', `${type}/${name}: add 50`);
            await act(async () => decrease.click());
            assert.equal(input.value, '20.25');
            await act(async () => decrease.click());
            assert.equal(input.value, '0');
            assert.ok(decrease.disabled, 'No negative prices');
            await change(`#${input.id}`, '9999999999.99');
            assert.ok(increase.disabled, 'Do not exceed API precision');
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
    await next();
    await next();
    await next();
    await next();
    await settle(() => path.startsWith('/details.html'));
    assert.equal(posts.at(-1)!.__method, 'PUT');
    assert.equal(posts.at(-1)!.time, null, 'Optional time can be cleared when editing');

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

    // Editing sends PUT, while repeat uses the same new form and creates a fresh record.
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
    assert.equal(step(), '3', 'Optional parcel price is validated on the price step');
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
    await act(async () => {
        const input = document.querySelector<HTMLInputElement>('input[type="file"]')!;
        Object.defineProperty(input, 'files', {
            configurable: true,
            value: [new window.File(['photo'], 'parcel.png', { type: 'image/png' })],
        });
        input.dispatchEvent(new Event('change', { bubbles: true }));
    });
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
    URL.createObjectURL = originalObjectUrl;
    URL.revokeObjectURL = originalRevoke;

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
    // BrowserRouter exercises a real POP across both chooser and form entries.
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
    await settle(() => path === search);
    assert.equal(window.history.state.idx, 0);
    assert.equal(document.querySelector('.sg-header--creating'), null);
    await act(async () => root!.unmount());
    root = undefined;
    client.clear();
}
