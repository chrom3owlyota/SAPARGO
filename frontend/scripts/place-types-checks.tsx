import assert from 'node:assert/strict';
import { act, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { LanguageProvider } from '../src/i18n';
import { PlaceInput, emptyPlace, type PlaceValue } from '../src/components/PlaceInput';
import type { Place } from '../src/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 20));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const places: Place[] = [
    {
        label: 'Манас, Таласский район, Таласская область',
        latitude: 42.4859,
        longitude: 72.5271,
        localityKey: 'osm:node:1',
        localityName: 'Манас',
        name: 'Манас',
        type: 'VILLAGE',
        area: 'Таласский район, Таласская область',
    },
    {
        label: 'Манас, Сокулукский район, Чуйская область',
        latitude: 42.9988,
        longitude: 74.4378,
        localityKey: 'osm:node:2',
        localityName: 'Манас',
        name: 'Манас',
        type: 'VILLAGE',
        area: 'Сокулукский район, Чуйская область',
    },
    {
        label: 'Международный аэропорт Манас, Сокулукский район, Чуйская область',
        latitude: 43.0582,
        longitude: 74.4636,
        localityKey: 'osm:way:3',
        localityName: 'Международный аэропорт Манас',
        name: 'Международный аэропорт Манас',
        type: 'AIRPORT',
        area: 'Сокулукский район, Чуйская область',
    },
    {
        label: 'Бишкек',
        latitude: 42.8761,
        longitude: 74.6037,
        localityKey: 'kg:bishkek',
        localityName: 'Бишкек',
        name: 'Бишкек',
        type: 'CITY',
        area: '',
    },
];

let chosen: PlaceValue = emptyPlace();
function Field() {
    const [value, setValue] = useState<PlaceValue>(emptyPlace());
    return (
        <PlaceInput
            id="from"
            value={value}
            onChange={(next) => {
                chosen = next;
                setValue(next);
            }}
        />
    );
}

export async function run() {
    const requests: string[] = [];
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        requests.push(url.search);
        return Response.json({ items: places });
    };
    let root: ReturnType<typeof createRoot> | undefined;
    async function mount(language: string) {
        if (root) await act(async () => root!.unmount());
        localStorage.setItem('sapargo.language', language);
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <LanguageProvider>
                    <Field />
                </LanguageProvider>,
            ),
        );
        const input = document.querySelector<HTMLInputElement>('#from')!;
        await act(async () => {
            input.focus();
            input.dispatchEvent(new window.FocusEvent('focusin', { bubbles: true }));
            const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')!.set!;
            setter.call(input, 'Манас');
            input.dispatchEvent(new window.Event('input', { bubbles: true }));
        });
        await settle(() => document.querySelectorAll('.sg-place-choice').length === places.length);
    }
    const choices = () => [...document.querySelectorAll<HTMLButtonElement>('.sg-place-choice')];
    try {
        await mount('ru');
        const [talas, chui, airport, city] = choices();
        assert.equal(talas.querySelector('.sg-place-choice__title')?.textContent, 'Манас · Село');
        assert.equal(
            talas.querySelector('.sg-place-choice__area')?.textContent,
            'Таласский район, Таласская область',
            'Same name and type get a location hint',
        );
        assert.equal(
            chui.querySelector('.sg-place-choice__area')?.textContent,
            'Сокулукский район, Чуйская область',
        );
        assert.equal(
            airport.querySelector('.sg-place-choice__title')?.textContent,
            `Международный аэропорт Манас · ${ru.places.types.AIRPORT}`,
        );
        assert.ok(airport.querySelector('.sg-place-choice__area'), 'Objects keep their location');
        assert.equal(city.querySelector('.sg-place-choice__title')?.textContent, 'Бишкек · Город');
        assert.equal(city.querySelector('.sg-place-choice__area'), null, 'Unique city has no extra line');
        assert.ok(requests.some((query) => query.includes('suggest=true')));

        await act(async () => airport.click());
        assert.equal(chosen.place?.localityKey, 'osm:way:3', 'Airport itself becomes the route point');
        assert.equal(chosen.place?.latitude, 43.0582);
        assert.equal(chosen.text, places[2].label);

        await mount('ky');
        const titles = choices().map((item) => item.querySelector('.sg-place-choice__title')?.textContent);
        assert.deepEqual(titles, [
            `Манас · ${kg.places.types.VILLAGE}`,
            `Манас · ${kg.places.types.VILLAGE}`,
            `Международный аэропорт Манас · ${kg.places.types.AIRPORT}`,
            `Бишкек · ${kg.places.types.CITY}`,
        ]);
        for (const key of Object.keys(ru.places.types))
            assert.ok(kg.places.types[key as keyof typeof kg.places.types], `Kyrgyz label for ${key}`);
    } finally {
        if (root) await act(async () => root!.unmount());
        localStorage.removeItem('sapargo.language');
    }
}
