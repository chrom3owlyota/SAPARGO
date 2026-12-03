import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider, useLanguage } from '../src/i18n';
import { SessionProvider, useSession } from '../src/session';
import { VehicleForm } from '../src/components/VehicleForm';
import { vehicleColors } from '../src/components/ColorSelect';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

let color = 'белый с полосой';
let sent: Record<string, unknown> | null = null;

function Form({ onClose }: { onClose: () => void }) {
    const { account } = useSession();
    return account ? <VehicleForm onClose={onClose} onAdded={() => {}} /> : null;
}

function LanguageButton() {
    const { setLanguage } = useLanguage();
    return (
        <button type="button" id="to-ky" onClick={() => setLanguage('ky')}>
            ky
        </button>
    );
}

export async function run() {
    const codes = vehicleColors.map((item) => item.code);
    assert.deepEqual(codes, [
        'WHITE',
        'BLACK',
        'GRAY',
        'SILVER',
        'RED',
        'BLUE',
        'LIGHT_BLUE',
        'GREEN',
        'BEIGE',
        'BROWN',
        'YELLOW',
        'ORANGE',
        'PURPLE',
        'BURGUNDY',
        'GOLD',
    ]);
    for (const item of vehicleColors) {
        assert.match(item.hex, /^#[0-9A-F]{6}$/);
        assert.ok(ru.vehicleColor[item.code as keyof typeof ru.vehicleColor], item.code);
        assert.ok(kg.vehicleColor[item.code as keyof typeof kg.vehicleColor], item.code);
    }
    assert.ok(ru.fieldErrors.invalid_color && kg.fieldErrors.invalid_color);

    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        const account = {
            id: 'driver',
            name: 'Водитель',
            email: 'driver@mail.com',
            phone: '+996700000000',
            language: 'ru',
            roles: ['CLIENT', 'DRIVER'],
            vehicle: {
                id: 'car',
                type: 'CAR',
                brand: 'Toyota',
                model: 'Camry',
                color,
                licensePlate: '01KG123ABC',
                passengerCapacity: 4,
                loadCapacityKg: null,
                bodyType: null,
                supportsAnimalTransport: false,
            },
        };
        if (url.pathname === '/api/account/vehicle' && options?.method === 'PUT') {
            sent = JSON.parse(String(options.body));
            color = String(sent!.color);
            return Response.json({ ...account.vehicle, color });
        }
        if (url.pathname === '/api/account') return Response.json(account);
        if (url.pathname === '/api/phone-countries') return Response.json([]);
        return Response.json([]);
    };

    const root = createRoot(document.getElementById('root')!);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
    const button = () => document.querySelector<HTMLButtonElement>('#vehicle-color')!;
    const options = () => [...document.querySelectorAll<HTMLElement>('[role="option"]')];
    const key = async (name: string) =>
        act(async () => {
            button().dispatchEvent(new window.KeyboardEvent('keydown', { key: name, bubbles: true }));
        });
    try {
        let closed = false;
        await act(async () =>
            root.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <SessionProvider>
                            <LanguageButton />
                            <Form onClose={() => (closed = true)} />
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(() => !!document.querySelector('#vehicle-form') && !!button());

        assert.equal(document.querySelector('input[name="color"]'), null, 'No free text input');
        assert.equal(button().getAttribute('role'), 'combobox');
        assert.equal(button().textContent, ru.vehicle.chooseColor, 'Legacy value is not a list color');
        assert.ok(document.body.textContent!.includes('белый с полосой'), 'Legacy color is shown as a hint');

        await act(async () =>
            document.querySelector<HTMLButtonElement>('#vehicle-form .sg-btn--primary')!.click(),
        );
        assert.equal(sent, null, 'Saving without a color is blocked');
        assert.equal(button().getAttribute('aria-invalid'), 'true');

        await act(async () => button().click());
        assert.equal(button().getAttribute('aria-expanded'), 'true');
        assert.equal(options().length, 15);
        for (const option of options()) {
            assert.ok(option.firstElementChild!.classList.contains('color-select__dot'), 'Dot on the left');
            assert.ok(option.lastElementChild!.textContent, 'Name on the right');
        }
        assert.ok(!options().some((option) => /Другой|other/i.test(option.textContent!)));
        await key('Escape');
        assert.equal(options().length, 0, 'Escape closes the list');

        await key('ArrowDown');
        await key('ArrowDown');
        await key('ArrowDown');
        await key('Enter');
        assert.equal(button().textContent, ru.vehicleColor.GRAY, 'Keyboard selects a color');

        await act(async () => button().click());
        await act(async () => options()[6].click());
        assert.equal(options().length, 0);
        assert.equal(button().textContent, ru.vehicleColor.LIGHT_BLUE);
        assert.equal(
            (button().querySelector('.color-select__dot') as HTMLElement).style.background !== '',
            true,
        );

        await act(async () => document.querySelector<HTMLButtonElement>('#to-ky')!.click());
        assert.equal(button().textContent, kg.vehicleColor.LIGHT_BLUE, 'Selection survives language switch');

        const animals = document.querySelector<HTMLInputElement>('#vehicle-form input[type="checkbox"]');
        assert.ok(animals, 'Passenger car can be marked as ready for animals');
        await act(async () => animals!.click());

        await act(async () =>
            document.querySelector<HTMLButtonElement>('#vehicle-form .sg-btn--primary')!.click(),
        );
        await settle(() => closed);
        assert.equal(sent!.color, 'LIGHT_BLUE');
        assert.equal(sent!.supportsAnimalTransport, true);
    } finally {
        await act(async () => root.unmount());
        client.clear();
    }
}
