import assert from 'node:assert/strict';
import { act, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider, useLanguage, translate } from '../src/i18n';
import { PhoneInput, usePhoneNumber } from '../src/components/PhoneField';
import { acceptsPhone, phoneError, splitPhone, type PhoneCountry } from '../src/phone';
import { request } from '../src/api';

function Harness({ initial = '' }: { initial?: string }) {
    const phone = usePhoneNumber(initial);
    const { setLanguage } = useLanguage();
    const [result, setResult] = useState('');
    return (
        <>
            <PhoneInput id="test-phone" phone={phone} />
            <button
                id="save"
                onClick={async () => {
                    if (!phone.validate()) return;
                    try {
                        await request('/api/account/phone', { method: 'PATCH', body: phone.body });
                    } catch {
                        setResult('failed');
                    }
                }}
            >
                Save
            </button>
            <button id="ky" onClick={() => setLanguage('ky')}>
                KY
            </button>
            <output>{result}</output>
        </>
    );
}
async function settle(condition: () => boolean) {
    for (let i = 0; i < 50 && !condition(); i++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition());
}
async function change(selector: string, value: string, caret?: number, inputType?: string) {
    await act(async () => {
        const input = document.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
        const isSelect = input instanceof HTMLSelectElement;
        const proto = isSelect ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
        Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(input, value);
        if (!isSelect && caret !== undefined) input.setSelectionRange(caret, caret);
        input.dispatchEvent(
            isSelect
                ? new Event('change', { bubbles: true })
                : new window.InputEvent('input', { bubbles: true, inputType }),
        );
    });
}
async function paste(value: string) {
    await act(async () => {
        const event = new Event('paste', { bubbles: true, cancelable: true });
        Object.defineProperty(event, 'clipboardData', { value: { getData: () => value } });
        document.querySelector('#test-phone')!.dispatchEvent(event);
        assert.equal(event.defaultPrevented, true);
    });
}
export async function run(countries: PhoneCountry[]) {
    const expected = [
        ['AZ', '401234567'],
        ['AM', '77123456'],
        ['BY', '294911911'],
        ['KZ', '7710009998'],
        ['KG', '700123456'],
        ['RU', '9123456789'],
        ['TJ', '917123456'],
        ['TM', '66123456'],
        ['UZ', '912345678'],
        ['MD', '62112345'],
    ];
    for (const [id, number] of expected) {
        const country = countries.find((entry) => entry.id === id)!;
        assert.ok(acceptsPhone(country, number), id);
        assert.equal(acceptsPhone(country, '0'.repeat(number.length)), false, id);
        assert.equal(acceptsPhone(country, number + '1'), false, id);
        assert.equal(acceptsPhone(country, number + 'x'), false, id);
        assert.deepEqual(splitPhone(country.callingCode + number, countries), {
            country: id,
            national: number,
        });
    }
    assert.equal(phoneError({ country: 'RU', national: '7710009998' }, countries), 'invalid_phone');
    assert.equal(phoneError({ country: 'KZ', national: '9123456789' }, countries), 'invalid_phone');
    assert.deepEqual(splitPhone('+12025550123', countries), { country: '', national: '+12025550123' });
    assert.deepEqual(splitPhone('0700123456', countries), { country: '', national: '0700123456' });
    let failCatalog = false;
    let catalogCalls = 0;
    let submitted: unknown;
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/phone-countries') {
            catalogCalls++;
            return new Response(JSON.stringify(failCatalog ? { code: 'request_failed' } : countries), {
                status: failCatalog ? 503 : 200,
            });
        }
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        submitted = JSON.parse(String(options?.body));
        return new Response(
            JSON.stringify({ code: 'validation_failed', fieldErrors: { phone: 'invalid_phone' } }),
            { status: 400 },
        );
    };
    const root = createRoot(document.querySelector('#root')!);
    let client: QueryClient;
    const clients: QueryClient[] = [];
    async function mount(initial = '') {
        client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
        clients.push(client);
        await act(async () => {
            root.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <Harness key={initial} initial={initial} />
                    </LanguageProvider>
                </QueryClientProvider>,
            );
        });
    }
    const number = () => document.querySelector<HTMLInputElement>('#test-phone')!;
    const country = () => document.querySelector<HTMLSelectElement>('select')!;
    await mount();
    await settle(() => country().options.length === 11);
    assert.equal(country().value, 'KG');
    const countryRow = document.querySelector('.phone-input__country-row')!;
    const frame = document.querySelector('.phone-input__number')!;
    assert.ok(countryRow.contains(country()));
    assert.equal(countryRow.nextElementSibling, frame);
    assert.equal(countryRow.querySelector('strong')!.textContent, 'Кыргызстан');
    assert.equal(countryRow.querySelector('.phone-input__flag')!.textContent, '🇰🇬');
    assert.ok(frame.contains(number()));
    assert.ok(frame.querySelector('.phone-input__prefix'));
    assert.equal(frame.querySelector('.phone-input__prefix')!.getAttribute('contenteditable'), null);
    const flags: Record<string, string> = {
        AZ: '🇦🇿',
        AM: '🇦🇲',
        BY: '🇧🇾',
        KZ: '🇰🇿',
        KG: '🇰🇬',
        RU: '🇷🇺',
        TJ: '🇹🇯',
        TM: '🇹🇲',
        UZ: '🇺🇿',
        MD: '🇲🇩',
    };
    for (const entry of countries) {
        const option = [...country().options].find((item) => item.value === entry.id)!;
        assert.equal(option.textContent, `${flags[entry.id]} ${entry.nameRu}`);
        assert.ok(!option.textContent!.includes(entry.callingCode));
    }
    assert.equal(document.querySelector('.phone-input__prefix')!.textContent, '+996');
    assert.equal(number().inputMode, 'numeric');
    assert.equal(country().getAttribute('aria-label'), 'Страна');
    assert.equal(number().placeholder, '700 123 456');
    await act(async () => number().focus());
    await change('#test-phone', '755607343');
    assert.equal(number().value, '755 607 343');
    await change('#test-phone', '755 6207 343', 6, 'insertText');
    assert.equal(number().value, '755 620 734 3');
    assert.equal(number().selectionStart, 6);
    await change('#test-phone', '755607343');
    await change('#test-phone', '755607 343', 3, 'deleteContentBackward');
    assert.equal(number().value, '756 073 43');
    assert.equal(number().selectionStart, 2);
    await change('#test-phone', '755607343');
    await change('#test-phone', '755607 343', 3, 'deleteContentForward');
    assert.equal(number().value, '755 073 43');
    assert.equal(number().selectionStart, 3);
    await change('#test-phone', '700123456');
    await change('select', 'AM');
    assert.ok(document.querySelector('.sg-field-error'));
    await change('select', 'KG');
    assert.equal(document.querySelector('.sg-field-error'), null);
    await change('select', 'TJ');
    await change('#test-phone', '001234567');
    assert.equal(country().value, 'TJ');
    assert.equal(number().value, '001 234 567');
    assert.equal(document.querySelector('.sg-field-error'), null);
    await paste('+998 (91) 234-56-78');
    assert.equal(country().value, 'UZ');
    assert.equal(number().value, '91 234 56 78');
    assert.equal(document.querySelector('.phone-input__prefix')!.textContent, '+998');
    assert.equal(document.querySelectorAll('.phone-input__prefix input').length, 0);
    await paste('007 771 000 99 98');
    assert.equal(country().value, 'KZ');
    assert.equal(number().value, '771 000 99 98');
    await act(async () => {
        document.querySelector<HTMLButtonElement>('#save')!.click();
    });
    await settle(() => document.querySelector('output')!.textContent === 'failed');
    assert.deepEqual(submitted, { phone: '+77710009998', phoneCountry: 'KZ' });
    assert.equal(country().value, 'KZ');
    assert.equal(number().value, '771 000 99 98');
    await act(async () => {
        document.querySelector<HTMLButtonElement>('#ky')!.click();
    });
    assert.match(country().textContent!, /Казакстан/);
    assert.equal(countryRow.querySelector('strong')!.textContent, 'Казакстан');
    for (const code of [
        'invalid_phone',
        'unsupported_phone_country',
        'phone_country_required',
        'phone_country_mismatch',
        'phone_catalog_unavailable',
    ])
        for (const language of ['ru', 'ky'] as const)
            assert.notEqual(translate(language, `fieldErrors.${code}`), `fieldErrors.${code}`);
    await paste('+12025550123');
    assert.equal(country().value, '');
    assert.equal(number().value, '+12025550123');
    assert.ok(document.querySelector('.sg-field-error'));
    await mount('+996 (700) 123-456');
    await settle(() => country().value === 'KG' && number().value === '700 123 456');
    await mount('legacy value');
    await settle(() => number().value === 'legacy value' && !country().disabled);
    assert.equal(country().value, '');
    await change('select', 'KG');
    assert.equal(number().value, 'legacy value');
    await change('#test-phone', '700123456');
    assert.equal(document.querySelector('.sg-field-error'), null);
    failCatalog = true;
    await mount('');
    await settle(() => !!document.querySelector('[role="alert"]'));
    assert.equal(country().disabled, true);
    failCatalog = false;
    const calls = catalogCalls;
    await act(async () => {
        document.querySelector<HTMLButtonElement>('[role="alert"] button')!.click();
    });
    await settle(() => !country().disabled);
    assert.ok(catalogCalls > calls);
    await act(async () => {
        root.unmount();
    });
    clients.forEach((entry) => entry.clear());
}
